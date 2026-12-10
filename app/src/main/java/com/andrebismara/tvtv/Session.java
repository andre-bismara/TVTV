package com.andrebismara.tvtv;

import java.util.ArrayList;
import java.util.List;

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

    public static void clear() {
        live = null;
        movies = null;
        series = null;
    }
}
