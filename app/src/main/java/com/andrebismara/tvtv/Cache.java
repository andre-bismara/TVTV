package com.andrebismara.tvtv;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** On-disk copy of the live / movie / series lists so the app does not reload them on every start. */
public final class Cache {
    private Cache() {}

    public static final long WEEK_MS = 7L * 24 * 60 * 60 * 1000;
    private static final String[] NAMES = {"live", "movies", "series"};

    private static SharedPreferences meta(Context c) {
        return c.getApplicationContext().getSharedPreferences("tvtv_cache", Context.MODE_PRIVATE);
    }

    private static File file(Context c, String name) {
        return new File(c.getApplicationContext().getFilesDir(), "cache_" + name + ".gz");
    }

    private static String accountId(Context c) {
        SharedPreferences p = c.getApplicationContext().getSharedPreferences("tvtv", Context.MODE_PRIVATE);
        return (p.getBoolean("m3u", false) ? "m3u|" : "xtream|") + p.getString("server", "") + "|"
                + p.getString("user", "");
    }

    /** The cached lists belong to the account that is currently saved. */
    public static boolean isForAccount(Context c) {
        return accountId(c).equals(meta(c).getString("account", ""));
    }

    public static void markAccount(Context c) {
        meta(c).edit().putString("account", accountId(c)).apply();
    }

    public static long lastCheck(Context c) {
        return meta(c).getLong("last_check", 0);
    }

    public static void touch(Context c) {
        meta(c).edit().putLong("last_check", System.currentTimeMillis()).apply();
    }

    public static void clear(Context c) {
        for (String n : NAMES) {
            file(c, n).delete();
        }
        meta(c).edit().clear().apply();
    }

    public static void delete(Context c, String name) {
        file(c, name).delete();
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    public static void save(Context c, String name, List<Channel> list) {
        File tmp = new File(file(c, name).getPath() + ".tmp");
        try {
            BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(new FileOutputStream(tmp)), "UTF-8"), 65536);
            try {
                for (Channel ch : list) {
                    w.write(Integer.toString(ch.kind));
                    w.write('\t');
                    w.write(clean(ch.name));
                    w.write('\t');
                    w.write(clean(ch.group));
                    w.write('\t');
                    w.write(clean(ch.url));
                    w.write('\t');
                    w.write(clean(ch.seriesId));
                    w.write('\t');
                    w.write(clean(ch.streamId));
                    w.write('\t');
                    w.write(clean(ch.icon));
                    w.write('\t');
                    w.write(Long.toString(ch.added));
                    w.write('\n');
                }
            } finally {
                w.close();
            }
            File dest = file(c, name);
            dest.delete();
            if (!tmp.renameTo(dest)) {
                tmp.delete();
            }
        } catch (Exception e) {
            tmp.delete();
        }
    }

    /** Returns null when there is no (readable) cache for this list. */
    public static List<Channel> load(Context c, String name) {
        File f = file(c, name);
        if (!f.exists()) return null;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(new FileInputStream(f)), "UTF-8"), 65536);
            try {
                List<Channel> out = new ArrayList<>();
                String line;
                while ((line = r.readLine()) != null) {
                    String[] p = line.split("\t", -1);
                    if (p.length < 6) continue;
                    // Caches written before posters existed have no icon column: reload them.
                    if (p.length < 8 && !name.equals("live")) {
                        f.delete();
                        return null;
                    }
                    int kind;
                    try {
                        kind = Integer.parseInt(p[0]);
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    Channel ch = new Channel(p[1], p[2], p[3].isEmpty() ? null : p[3], kind,
                            p[4].isEmpty() ? null : p[4], p[5].isEmpty() ? null : p[5]);
                    if (p.length > 6 && !p[6].isEmpty()) ch.icon = p[6];
                    if (p.length > 7) {
                        try {
                            ch.added = Long.parseLong(p[7]);
                        } catch (NumberFormatException ignored) {
                            // unknown date
                        }
                    }
                    out.add(ch);
                }
                return out;
            } finally {
                r.close();
            }
        } catch (Exception e) {
            f.delete();
            return null;
        }
    }
}
