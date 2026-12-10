package com.andrebismara.tvtv;

public class Channel {
    public static final int LIVE = 0;
    public static final int MOVIE = 1;
    /** A series entry; needs a second request to list its episodes. */
    public static final int SERIES = 2;
    public static final int EPISODE = 3;

    public final String name;
    public final String group;
    public final String url;
    public final int kind;
    public final String seriesId;

    public Channel(String name, String group, String url, int kind, String seriesId) {
        this.name = name;
        this.group = group;
        this.url = url;
        this.kind = kind;
        this.seriesId = seriesId;
    }

    @Override
    public String toString() {
        return name;
    }
}
