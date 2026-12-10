package com.andrebismara.tvtv;

import java.util.ArrayList;
import java.util.List;

/** In-memory state shared between activities. */
public final class Session {
    private Session() {}

    public static List<Channel> channels = null;
    public static List<Channel> playlist = new ArrayList<>();
}
