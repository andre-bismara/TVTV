package com.andrebismara.tvtv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small poster loader: downloads lazily, scales down, keeps a memory and a disk cache. */
public final class Posters {
    private Posters() {}

    private static final int MAX_W = 260;
    private static final int MAX_H = 390;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override
        protected int sizeOf(String k, Bitmap b) {
            return b.getByteCount();
        }
    };
    private static File dir;

    private static File dir(Context c) {
        if (dir == null) {
            dir = new File(c.getApplicationContext().getCacheDir(), "posters");
            dir.mkdirs();
        }
        return dir;
    }

    /** Shows the poster for url in the view (clears it first); safe to call while rows are recycled. */
    public static void load(final ImageView view, final String url) {
        view.setTag(url);
        view.setImageDrawable(null);
        if (url == null || url.isEmpty()) return;
        Bitmap hit = MEM.get(url);
        if (hit != null) {
            view.setImageBitmap(hit);
            return;
        }
        final Context app = view.getContext().getApplicationContext();
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                if (!url.equals(view.getTag())) return; // row was recycled before we started
                final Bitmap b = fetch(app, url);
                android.util.Log.d("TVTV", "poster " + (b == null ? "FAILED " : "ok ") + url);
                if (b == null) return;
                MEM.put(url, b);
                UI.post(new Runnable() {
                    @Override
                    public void run() {
                        if (url.equals(view.getTag())) view.setImageBitmap(b);
                    }
                });
            }
        });
    }

    private static Bitmap fetch(Context app, String url) {
        try {
            File f = new File(dir(app), Integer.toHexString(url.hashCode()) + ".img");
            byte[] data;
            if (f.exists()) {
                data = readAll(new java.io.FileInputStream(f));
            } else {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                c.setRequestProperty("User-Agent", IptvClient.USER_AGENT);
                if (c.getResponseCode() != 200) return null;
                data = readAll(c.getInputStream());
                c.disconnect();
                if (data == null) return null;
            }
            if (data == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= MAX_W && o.outHeight / (sample * 2) >= MAX_H) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (b != null && !f.exists()) {
                FileOutputStream out = new FileOutputStream(f);
                try {
                    b.compress(Bitmap.CompressFormat.JPEG, 80, out);
                } finally {
                    out.close();
                }
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 4 * 1024 * 1024) return null;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
