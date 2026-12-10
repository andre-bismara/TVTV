package com.andrebismara.tvtv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.List;

/**
 * Start-up loading: uses the saved login and the on-disk cache, and only goes to the network when
 * there is no cache. Once a week it refreshes the lists in the background.
 */
public final class Loader {
    private Loader() {}

    public interface Callback {
        void onReady();

        /** message is null when there is simply no saved login yet. */
        void onFail(String message);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static void start(Context context, final Callback cb) {
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                SharedPreferences p = app.getSharedPreferences("tvtv", Context.MODE_PRIVATE);
                if (!p.getBoolean("signed_in", false) || p.getString("server", "").isEmpty()) {
                    fail(cb, null);
                    return;
                }
                Session.m3u = p.getBoolean("m3u", false);
                Session.server = p.getString("server", "");
                Session.user = p.getString("user", "");
                Session.pass = p.getString("pass", "");

                List<Channel> live = Cache.isForAccount(app) ? Cache.load(app, "live") : null;
                if (live != null) {
                    Session.live = live;
                    Session.movies = Cache.load(app, "movies");
                    Session.series = Cache.load(app, "series");
                    ready(cb);
                    backgroundChecks(app);
                    return;
                }
                try {
                    fetchAll(app, false);
                } catch (Exception e) {
                    fail(cb, e.getMessage());
                    return;
                }
                ready(cb);
            }
        }).start();
    }

    /** Downloads the lists (first run, new login, or an update) and stores them in the cache. */
    static void fetchAll(Context app, boolean keepVod) throws Exception {
        if (Session.m3u) {
            IptvClient.M3uResult r = IptvClient.loadM3u(Session.server);
            Session.live = r.live;
            Session.movies = r.movies;
            Session.series = r.series;
            Cache.save(app, "live", r.live);
            Cache.save(app, "movies", r.movies);
            Cache.save(app, "series", r.series);
        } else {
            IptvClient.xtreamAuth(Session.server, Session.user, Session.pass);
            List<Channel> live = IptvClient.loadLive(Session.server, Session.user, Session.pass);
            List<Channel> movies = null;
            List<Channel> series = null;
            if (keepVod && Session.movies != null) {
                movies = IptvClient.loadMovies(Session.server, Session.user, Session.pass);
            }
            if (keepVod && Session.series != null) {
                series = IptvClient.loadSeries(Session.server, Session.user, Session.pass);
            }
            Session.live = live;
            Session.movies = movies;
            Session.series = series;
            Cache.save(app, "live", live);
            if (movies != null) Cache.save(app, "movies", movies); else Cache.delete(app, "movies");
            if (series != null) Cache.save(app, "series", series); else Cache.delete(app, "series");
        }
        Cache.markAccount(app);
        Cache.touch(app);
    }

    /** Used by the manual "update lists" button. Must run on a background thread. */
    public static boolean refreshNow(Context context) {
        try {
            fetchAll(context.getApplicationContext(), true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void backgroundChecks(Context app) {
        if (!Session.m3u) {
            try {
                IptvClient.xtreamAuth(Session.server, Session.user, Session.pass);
            } catch (IptvClient.AuthException e) {
                Session.postAuthFailed(e.getMessage());
                return;
            } catch (Exception ignored) {
                // offline or server busy: keep using the cache
            }
        }
        if (System.currentTimeMillis() - Cache.lastCheck(app) > Cache.WEEK_MS) {
            try {
                fetchAll(app, true);
                Session.postUpdated();
            } catch (IptvClient.AuthException e) {
                Session.postAuthFailed(e.getMessage());
            } catch (Exception ignored) {
                // try again next time the app opens
            }
        }
    }

    private static void ready(final Callback cb) {
        UI.post(new Runnable() {
            @Override
            public void run() {
                cb.onReady();
            }
        });
    }

    private static void fail(final Callback cb, final String message) {
        UI.post(new Runnable() {
            @Override
            public void run() {
                cb.onFail(message);
            }
        });
    }
}
