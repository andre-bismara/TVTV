package com.andrebismara.tvtv;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** In-memory state shared between activities. */
public final class Session {
    private Session() {}

    public static boolean m3u;
    public static String server;
    public static String user;
    public static String pass;

    /** Null means "not loaded yet". */
    public static List<Channel> live = null;
    public static List<Channel> movies = null;
    public static List<Channel> series = null;

    public static List<Channel> playlist = new ArrayList<>();

    /** 0 = server order, 1 = A to Z, 2 = Z to A. Shared by the lists and the search screen. */
    public static int sortMode = 1;

    public static void clear() {
        live = null;
        movies = null;
        series = null;
    }

    public static boolean signedIn() {
        return live != null || movies != null || series != null;
    }

    // ------------------------------------------- background events for the home screen

    public interface Listener {
        void onListsUpdated();

        void onAuthFailed(String message);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    public static Listener listener;
    private static boolean pendingUpdated;
    private static boolean pendingAuthFailed;
    private static String pendingAuthMessage;

    public static void postUpdated() {
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) listener.onListsUpdated();
                else pendingUpdated = true;
            }
        });
    }

    public static void postAuthFailed(final String message) {
        UI.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) {
                    listener.onAuthFailed(message);
                } else {
                    pendingAuthFailed = true;
                    pendingAuthMessage = message;
                }
            }
        });
    }

    /** Delivers events that arrived while the home screen was not in front. */
    public static void deliverPending() {
        if (listener == null) return;
        if (pendingAuthFailed) {
            pendingAuthFailed = false;
            listener.onAuthFailed(pendingAuthMessage);
            return;
        }
        if (pendingUpdated) {
            pendingUpdated = false;
            listener.onListsUpdated();
        }
    }

    // --------------------------------------------------------------------- sorting

    public static void loadSort(Context c) {
        sortMode = c.getApplicationContext().getSharedPreferences("tvtv", Context.MODE_PRIVATE).getInt("sort", 1);
    }

    /** Cycles default -> A-Z -> Z-A and remembers it. */
    public static void nextSort(Context c) {
        sortMode = (sortMode + 1) % 3;
        c.getApplicationContext().getSharedPreferences("tvtv", Context.MODE_PRIVATE)
                .edit().putInt("sort", sortMode).apply();
    }

    public static String sortLabel(Context c) {
        int r = sortMode == 1 ? R.string.sort_az : sortMode == 2 ? R.string.sort_za : R.string.sort_default;
        return c.getString(R.string.sort_fmt, c.getString(r));
    }

    public static void applySort(List<Channel> list) {
        if (sortMode == 0) return;
        final boolean desc = sortMode == 2;
        Collections.sort(list, new Comparator<Channel>() {
            @Override
            public int compare(Channel a, Channel b) {
                int r = a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT));
                return desc ? -r : r;
            }
        });
    }
}
