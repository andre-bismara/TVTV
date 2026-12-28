package com.andrebismara.tvtv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Looks once a day for a newer APK and installs it over this one. The releases repository holds
 * only the APK and update.json; Android itself refuses a file signed with another key.
 */
final class Updater {
    private static final String BASE =
            "https://github.com/andre-bismara/TVTV-releases/releases/latest/download";
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static boolean busy = false;

    private Updater() {}

    /** Automatic check (manual = false) is silent unless there is something to install. */
    static void check(final Activity a, final boolean manual) {
        final SharedPreferences p = a.getSharedPreferences("tvtv", Context.MODE_PRIVATE);
        long since = System.currentTimeMillis() - p.getLong("update_checked", 0);
        if (busy || (!manual && since >= 0 && since < DAY)) return;
        busy = true;
        final String base = p.getString("update_url", BASE);
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                JSONObject found = null;
                boolean ok = false;
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    copy(open(base + "/update.json"), out);
                    JSONObject j = new JSONObject(out.toString("UTF-8"));
                    int mine = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
                    if (j.getInt("versionCode") > mine) found = j;
                    ok = true;
                } catch (Exception ignored) {
                    // offline or nothing published yet: try again next time
                }
                final boolean reached = ok;
                final JSONObject update = found;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (reached) p.edit().putLong("update_checked", System.currentTimeMillis()).apply();
                        if (a.isFinishing()) return;
                        if (update != null) ask(a, base, update);
                        else if (manual) toast(a, reached ? R.string.update_none : R.string.update_failed);
                    }
                });
            }
        }).start();
    }

    private static void ask(final Activity a, final String base, final JSONObject update) {
        new AlertDialog.Builder(a)
                .setTitle(R.string.update_title)
                .setMessage(a.getString(R.string.update_message, update.optString("versionName")))
                .setPositiveButton(R.string.update_now, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        download(a, base, update.optString("sha256"));
                    }
                })
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private static void download(final Activity a, final String base, final String sha256) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            toast(a, R.string.update_allow);
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) {
                // some TV boxes have no such screen; the message says what to do
            }
            // Offer it again as soon as the app is opened after allowing.
            a.getSharedPreferences("tvtv", Context.MODE_PRIVATE).edit().remove("update_checked").apply();
            return;
        }
        final AlertDialog progress = new AlertDialog.Builder(a)
                .setMessage(R.string.update_downloading).setCancelable(false).show();
        final Context app = a.getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                File apk = new File(app.getCacheDir(), "update.apk");
                try {
                    copy(open(base + "/TVTV.apk"), new FileOutputStream(apk));
                    if (!sha256.equalsIgnoreCase(sha256(apk))) throw new IOException("checksum");
                    install(app, apk);
                    ok = true;
                } catch (Exception e) {
                    android.util.Log.w("TVTV", "update failed", e);
                }
                final boolean done = ok;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!a.isFinishing()) progress.dismiss();
                        if (!done) toast(app, R.string.update_failed);
                    }
                });
            }
        }).start();
    }

    private static void install(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        int id = installer.createSession(new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL));
        PackageInstaller.Session session = installer.openSession(id);
        try {
            OutputStream out = session.openWrite("tvtv", 0, apk.length());
            InputStream in = new FileInputStream(apk);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            session.fsync(out);
            in.close();
            out.close();
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
            PendingIntent status = PendingIntent.getBroadcast(c, id,
                    new Intent(c, InstallReceiver.class), flags);
            session.commit(status.getIntentSender());
        } finally {
            session.close();
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        return c.getInputStream();
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
            out.close();
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = new FileInputStream(f);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        in.close();
        StringBuilder s = new StringBuilder();
        for (byte b : md.digest()) s.append(String.format(Locale.ROOT, "%02x", b));
        return s.toString();
    }

    private static void toast(Context c, int text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}
