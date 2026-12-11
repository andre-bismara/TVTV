package com.andrebismara.tvtv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Favorites and "continue watching", stored on the device. */
public final class Library {
    private Library() {}

    private static final int MAX_HISTORY = 50;

    private static class Entry {
        Channel channel;
        long pos;
        long dur;
    }

    private static SharedPreferences prefs;
    private static final List<Channel> favs = new ArrayList<>();
    private static final Set<String> favKeys = new HashSet<>();
    private static final List<Entry> history = new ArrayList<>();

    public static synchronized void init(Context ctx) {
        if (prefs != null) return;
        prefs = ctx.getApplicationContext().getSharedPreferences("tvtv_lib", Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(prefs.getString("favs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Channel c = fromJson(a.getJSONObject(i));
                favs.add(c);
                favKeys.add(key(c));
            }
        } catch (Exception ignored) {
            // start empty
        }
        try {
            JSONArray a = new JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.channel = fromJson(o);
                e.pos = o.optLong("p");
                e.dur = o.optLong("d");
                history.add(e);
            }
        } catch (Exception ignored) {
            // start empty
        }
    }

    // ------------------------------------------------------------------ keys

    private static String key(Channel c) {
        if (c.kind == Channel.SERIES) return "s:" + c.seriesId;
        return c.url != null ? c.url : c.name;
    }

    /** Favoriting an episode favorites its series (when known). */
    private static Channel target(Channel c) {
        if (c.kind == Channel.EPISODE && c.seriesId != null) {
            return new Channel(c.group, c.group, null, Channel.SERIES, c.seriesId);
        }
        return c;
    }

    private static JSONObject toJson(Channel c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("n", c.name);
        o.put("g", c.group);
        o.put("u", c.url == null ? JSONObject.NULL : c.url);
        o.put("k", c.kind);
        o.put("s", c.seriesId == null ? JSONObject.NULL : c.seriesId);
        o.put("i", c.streamId == null ? JSONObject.NULL : c.streamId);
        return o;
    }

    private static Channel fromJson(JSONObject o) {
        return new Channel(
                o.optString("n"),
                o.optString("g"),
                o.isNull("u") ? null : o.optString("u"),
                o.optInt("k"),
                o.isNull("s") ? null : o.optString("s"),
                o.isNull("i") ? null : o.optString("i"));
    }

    // -------------------------------------------------------------- favorites

    public static synchronized boolean isFavorite(Channel c) {
        if (favKeys.isEmpty()) return false;
        return favKeys.contains(key(target(c)));
    }

    /** Returns true when the item was added, false when it was removed. */
    public static synchronized boolean toggleFavorite(Channel c) {
        Channel t = target(c);
        String k = key(t);
        boolean added;
        if (favKeys.contains(k)) {
            favKeys.remove(k);
            for (int i = favs.size() - 1; i >= 0; i--) {
                if (key(favs.get(i)).equals(k)) favs.remove(i);
            }
            added = false;
        } else {
            favKeys.add(k);
            favs.add(0, t);
            added = true;
        }
        saveFavs();
        return added;
    }

    /** Removes a favorite (used when a favorited movie is watched to the end). */
    public static synchronized void removeFavorite(Channel c) {
        Channel t = target(c);
        String k = key(t);
        if (!favKeys.contains(k)) return;
        favKeys.remove(k);
        for (int i = favs.size() - 1; i >= 0; i--) {
            if (key(favs.get(i)).equals(k)) favs.remove(i);
        }
        saveFavs();
    }

    public static synchronized List<Channel> favorites() {
        return new ArrayList<>(favs);
    }

    public static synchronized void clearFavorites() {
        favs.clear();
        favKeys.clear();
        saveFavs();
    }

    private static void saveFavs() {
        if (prefs == null) return;
        try {
            JSONArray a = new JSONArray();
            for (Channel c : favs) a.put(toJson(c));
            prefs.edit().putString("favs", a.toString()).apply();
        } catch (Exception ignored) {
            // best effort
        }
    }

    // ---------------------------------------------------------------- history

    public static synchronized long getPosition(String url) {
        for (Entry e : history) {
            if (url.equals(e.channel.url)) return e.pos;
        }
        return 0;
    }

    /** Remembers where a movie or episode stopped. Finished items are removed. */
    public static synchronized void saveProgress(Channel c, long pos, long dur) {
        if (c.url == null || (c.kind != Channel.MOVIE && c.kind != Channel.EPISODE)) return;
        if (dur > 0 && (pos >= dur - 60000L || pos >= dur * 95L / 100L)) {
            remove(c.url);
            return;
        }
        if (pos < 5000L) return;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (c.url.equals(history.get(i).channel.url)) history.remove(i);
        }
        Entry e = new Entry();
        e.channel = new Channel(c.name, c.group, c.url, c.kind, c.seriesId, null);
        e.pos = pos;
        e.dur = dur;
        history.add(0, e);
        while (history.size() > MAX_HISTORY) history.remove(history.size() - 1);
        saveHistory();
    }

    public static synchronized void remove(String url) {
        boolean changed = false;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (url.equals(history.get(i).channel.url)) {
                history.remove(i);
                changed = true;
            }
        }
        if (changed) saveHistory();
    }

    /** Items to show in "Continue", with the watched percentage appended. */
    public static synchronized List<Channel> historyChannels() {
        List<Channel> out = new ArrayList<>();
        for (Entry e : history) {
            String s = null;
            if (e.dur > 0) {
                s = "  ·  " + Math.min(99, (int) (e.pos * 100L / e.dur)) + "%";
            }
            out.add(e.channel.withSuffix(s));
        }
        return out;
    }

    public static synchronized void clearHistory() {
        history.clear();
        saveHistory();
    }

    private static void saveHistory() {
        if (prefs == null) return;
        try {
            JSONArray a = new JSONArray();
            for (Entry e : history) {
                JSONObject o = toJson(e.channel);
                o.put("p", e.pos);
                o.put("d", e.dur);
                a.put(o);
            }
            prefs.edit().putString("history", a.toString()).apply();
        } catch (Exception ignored) {
            // best effort
        }
    }
}
