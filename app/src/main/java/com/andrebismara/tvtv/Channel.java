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
    /** Xtream stream id of a live channel (used for the EPG); null otherwise. */
    public final String streamId;
    /** Extra text shown after the name in lists (e.g. progress or type); never stored. */
    public String suffix;
    /** Poster / cover image URL (movies and series); may be null. */
    public String icon;
    /** Season number of an episode (0 when unknown). */
    public int season;
    /** When the item was added on the server (unix seconds); 0 when unknown. */
    public long added;

    public Channel(String name, String group, String url, int kind, String seriesId) {
        this(name, group, url, kind, seriesId, null);
    }

    public Channel(String name, String group, String url, int kind, String seriesId, String streamId) {
        this.name = name;
        this.group = group;
        this.url = url;
        this.kind = kind;
        this.seriesId = seriesId;
        this.streamId = streamId;
    }

    public Channel withSuffix(String s) {
        Channel c = new Channel(name, group, url, kind, seriesId, streamId);
        c.suffix = s;
        c.icon = icon;
        c.season = season;
        c.added = added;
        return c;
    }

    @Override
    public String toString() {
        return (Library.isFavorite(this) ? "★ " : "") + name + (suffix == null ? "" : suffix);
    }
}
