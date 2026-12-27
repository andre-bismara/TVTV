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

    /** 1 = A to Z, 2 = Z to A, 3 = newest, 4 = oldest. Shared by the lists and the search screen. */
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

    /** Every time the app opens the order starts as A to Z (1); the choice lasts until it is closed. */
    private static boolean sortInit = false;

    public static void loadSort(Context c) {
        if (sortInit) return;
        sortInit = true;
        sortMode = 1;
    }

    /** Cycles A-Z -> Z-A -> newest -> oldest. */
    public static void nextSort(Context c) {
        sortMode = sortMode >= 4 ? 1 : sortMode + 1;
    }

    public static String sortLabel(Context c) {
        int r = sortMode == 2 ? R.string.sort_za : sortMode == 3 ? R.string.sort_newest
                : sortMode == 4 ? R.string.sort_oldest : R.string.sort_az;
        return c.getString(R.string.sort_fmt, c.getString(r));
    }

    public static void applySort(List<Channel> list) {
        final int mode = sortMode;
        Collections.sort(list, new Comparator<Channel>() {
            @Override
            public int compare(Channel a, Channel b) {
                if (mode >= 3) {
                    int d = Long.compare(a.added, b.added);
                    if (d != 0) return mode == 3 ? -d : d;
                    return 0;
                }
                int r = a.name.toLowerCase(Locale.ROOT).compareTo(b.name.toLowerCase(Locale.ROOT));
                return mode == 2 ? -r : r;
            }
        });
    }
}
