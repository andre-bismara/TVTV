package com.andrebismara.tvtv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads live TV, movies and series from an Xtream Codes server or an M3U playlist. */
public final class IptvClient {
    public static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; AFTMM Build/PS7233) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0 Safari/537.36";

    private IptvClient() {}

    /** Credentials rejected by the server (as opposed to a network problem). */
    public static class AuthException extends IOException {
        public AuthException(String message) {
            super(message);
        }
    }

    public static String normalizeBase(String server) {
        String s = server.trim();
        if (!s.startsWith("http://") && !s.startsWith("https://")) {
            s = "http://" + s;
        }
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        // Users sometimes paste the full panel URL; keep only scheme://host[:port]
        int schemeEnd = s.indexOf("://") + 3;
        int slash = s.indexOf('/', schemeEnd);
        if (slash > 0) {
            s = s.substring(0, slash);
        }
        return s;
    }

    private static String enc(String v) throws IOException {
        return URLEncoder.encode(v, "UTF-8");
    }

    static String http(String urlString) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(urlString).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(90000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", USER_AGENT);
        int code = c.getResponseCode();
        if (code != 200) {
            throw new IOException("HTTP " + code);
        }
        InputStream in = c.getInputStream();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 65536);
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[65536];
            int n;
            while ((n = r.read(buf)) > 0) {
                sb.append(buf, 0, n);
            }
            return sb.toString();
        } finally {
            in.close();
            c.disconnect();
        }
    }

    private static String api(String server, String user, String pass) throws IOException {
        return normalizeBase(server) + "/player_api.php?username=" + enc(user) + "&password=" + enc(pass);
    }

    // ---------------------------------------------------------------- Xtream

    /** Throws if the credentials are rejected or the account is not active. */
    public static void xtreamAuth(String server, String user, String pass) throws Exception {
        JSONObject info = new JSONObject(http(api(server, user, pass)));
        JSONObject userInfo = info.optJSONObject("user_info");
        if (userInfo == null || !"1".equals(userInfo.optString("auth"))) {
            throw new AuthException("Invalid username or password");
        }
        String status = userInfo.optString("status", "Active");
        if (status.length() > 0 && !"Active".equalsIgnoreCase(status)) {
            throw new AuthException("Account status: " + status);
        }
    }

    private static Map<String, String> categories(String api, String action) throws Exception {
        Map<String, String> map = new HashMap<>();
        JSONArray cats = new JSONArray(http(api + "&action=" + action));
        for (int i = 0; i < cats.length(); i++) {
            JSONObject o = cats.getJSONObject(i);
            map.put(o.optString("category_id"), o.optString("category_name"));
        }
        return map;
    }

    private static String groupOf(Map<String, String> cats, JSONObject o) {
        String g = cats.get(o.optString("category_id"));
        return g == null || g.isEmpty() ? "Other" : g;
    }

    public static List<Channel> loadLive(String server, String user, String pass) throws Exception {
        String base = normalizeBase(server);
        String api = api(server, user, pass);
        Map<String, String> cats = categories(api, "get_live_categories");
        List<Channel> out = new ArrayList<>();
        JSONArray streams = new JSONArray(http(api + "&action=get_live_streams"));
        for (int i = 0; i < streams.length(); i++) {
            JSONObject o = streams.getJSONObject(i);
            String id = o.optString("stream_id");
            if (id.isEmpty()) continue;
            String url = base + "/live/" + enc(user) + "/" + enc(pass) + "/" + id + ".m3u8";
            out.add(new Channel(o.optString("name", id), groupOf(cats, o), url, Channel.LIVE, null, id));
        }
        return out;
    }

    private static final Map<String, Object[]> EPG_CACHE = new HashMap<>();
    private static final long EPG_TTL_MS = 5 * 60 * 1000L;

    /** Current and upcoming programs of a live channel (Xtream short EPG), cached for a few minutes. */
    @SuppressWarnings("unchecked")
    public static List<EpgItem> loadEpg(String server, String user, String pass,
                                        String streamId, int limit) throws Exception {
        String cacheKey = streamId + "/" + limit;
        synchronized (EPG_CACHE) {
            Object[] hit = EPG_CACHE.get(cacheKey);
            if (hit != null && System.currentTimeMillis() - (Long) hit[0] < EPG_TTL_MS) {
                return (List<EpgItem>) hit[1];
            }
        }
        List<EpgItem> fresh = fetchEpg(server, user, pass, streamId, limit);
        synchronized (EPG_CACHE) {
            EPG_CACHE.put(cacheKey, new Object[]{System.currentTimeMillis(), fresh});
        }
        return fresh;
    }

    private static List<EpgItem> fetchEpg(String server, String user, String pass,
                                          String streamId, int limit) throws Exception {
        String url = api(server, user, pass) + "&action=get_short_epg&stream_id=" + enc(streamId)
                + "&limit=" + limit;
        JSONObject o = new JSONObject(http(url));
        JSONArray a = o.optJSONArray("epg_listings");
        List<EpgItem> out = new ArrayList<>();
        if (a == null) return out;
        long now = System.currentTimeMillis();
        for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) continue;
            long start = e.optLong("start_timestamp") * 1000L;
            long end = e.optLong("stop_timestamp") * 1000L;
            if (start == 0 || end == 0 || end < now) continue;
            String title = decodeText(e.optString("title"));
            if (title.isEmpty()) title = "(no title)";
            out.add(new EpgItem(title, start, end));
        }
        return out;
    }

    /** EPG titles are usually Base64; fall back to the raw text when they are not. */
    private static String decodeText(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            byte[] raw = android.util.Base64.decode(s, android.util.Base64.DEFAULT);
            String d = new String(raw, "UTF-8");
            if (d.isEmpty()) return s;
            for (int i = 0; i < d.length(); i++) {
                char ch = d.charAt(i);
                if (ch == '�' || (ch < 0x20 && ch != '\n' && ch != '\t')) return s;
            }
            return d;
        } catch (Exception ex) {
            return s;
        }
    }

    private static String iconOf(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.startsWith("http") ? s : null;
    }

    public static List<Channel> loadMovies(String server, String user, String pass) throws Exception {
        String base = normalizeBase(server);
        String api = api(server, user, pass);
        Map<String, String> cats = categories(api, "get_vod_categories");
        List<Channel> out = new ArrayList<>();
        JSONArray streams = new JSONArray(http(api + "&action=get_vod_streams"));
        for (int i = 0; i < streams.length(); i++) {
            JSONObject o = streams.getJSONObject(i);
            String id = o.optString("stream_id");
            if (id.isEmpty()) continue;
            String ext = o.optString("container_extension", "mp4");
            if (ext.isEmpty() || "null".equals(ext)) ext = "mp4";
            String url = base + "/movie/" + enc(user) + "/" + enc(pass) + "/" + id + "." + ext;
            Channel mv = new Channel(o.optString("name", id), groupOf(cats, o), url, Channel.MOVIE, null);
            mv.icon = iconOf(o.optString("stream_icon"));
            mv.added = o.optLong("added", 0);
            out.add(mv);
        }
        return out;
    }

    public static List<Channel> loadSeries(String server, String user, String pass) throws Exception {
        String api = api(server, user, pass);
        Map<String, String> cats = categories(api, "get_series_categories");
        List<Channel> out = new ArrayList<>();
        JSONArray list = new JSONArray(http(api + "&action=get_series"));
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            String id = o.optString("series_id");
            if (id.isEmpty()) continue;
            Channel sr = new Channel(o.optString("name", id), groupOf(cats, o), null, Channel.SERIES, id);
            sr.icon = iconOf(o.optString("cover"));
            sr.added = o.optLong("last_modified", 0);
            out.add(sr);
        }
        return out;
    }

    public static List<Channel> loadEpisodes(String server, String user, String pass,
                                             String seriesId, String seriesName) throws Exception {
        String base = normalizeBase(server);
        String api = api(server, user, pass);
        JSONObject info = new JSONObject(http(api + "&action=get_series_info&series_id=" + enc(seriesId)));
        Object eps = info.opt("episodes");

        List<JSONArray> seasons = new ArrayList<>();
        if (eps instanceof JSONObject) {
            JSONObject obj = (JSONObject) eps;
            List<String> keys = new ArrayList<>();
            Iterator<String> it = obj.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys, new Comparator<String>() {
                @Override
                public int compare(String a, String b) {
                    return parseInt(a) - parseInt(b);
                }
            });
            for (String k : keys) {
                JSONArray a = obj.optJSONArray(k);
                if (a != null) seasons.add(a);
            }
        } else if (eps instanceof JSONArray) {
            JSONArray arr = (JSONArray) eps;
            for (int i = 0; i < arr.length(); i++) {
                JSONArray a = arr.optJSONArray(i);
                if (a != null) seasons.add(a);
            }
        }

        List<Channel> out = new ArrayList<>();
        for (JSONArray season : seasons) {
            for (int i = 0; i < season.length(); i++) {
                JSONObject e = season.getJSONObject(i);
                String id = e.optString("id");
                if (id.isEmpty()) continue;
                String ext = e.optString("container_extension", "mp4");
                if (ext.isEmpty() || "null".equals(ext)) ext = "mp4";
                int s = parseInt(e.optString("season"));
                int n = parseInt(e.optString("episode_num"));
                String title = e.optString("title", "");
                String label = String.format(Locale.US, "S%02dE%02d", s, n)
                        + (title.isEmpty() ? "" : " - " + title);
                String url = base + "/series/" + enc(user) + "/" + enc(pass) + "/" + id + "." + ext;
                Channel ep = new Channel(label, seriesName, url, Channel.EPISODE, seriesId);
                ep.season = s;
                out.add(ep);
            }
        }
        return out;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------- M3U

    public static final class M3uResult {
        public final List<Channel> live = new ArrayList<>();
        public final List<Channel> movies = new ArrayList<>();
        public final List<Channel> series = new ArrayList<>();
    }

    private static final Pattern LOGO = Pattern.compile("tvg-logo=\"([^\"]*)\"");
    private static final Pattern GROUP = Pattern.compile("group-title=\"([^\"]*)\"");

    public static M3uResult loadM3u(String playlistUrl) throws Exception {
        String text = http(playlistUrl.trim());
        M3uResult r = new M3uResult();
        String name = null;
        String group = "Other";
        String logo = null;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF")) {
                Matcher lm = LOGO.matcher(line);
                logo = lm.find() ? iconOf(lm.group(1)) : null;
                Matcher m = GROUP.matcher(line);
                group = m.find() && !m.group(1).isEmpty() ? m.group(1) : "Other";
                int comma = line.lastIndexOf(',');
                name = comma >= 0 ? line.substring(comma + 1).trim() : "Channel";
            } else if (line.length() > 0 && !line.startsWith("#")) {
                String title = name != null && !name.isEmpty() ? name : line;
                String lower = line.toLowerCase(Locale.ROOT);
                String path = lower.contains("?") ? lower.substring(0, lower.indexOf('?')) : lower;
                if (lower.contains("/series/")) {
                    r.series.add(new Channel(title, group, line, Channel.EPISODE, null));
                } else if (lower.contains("/movie/") || path.endsWith(".mp4") || path.endsWith(".mkv")
                        || path.endsWith(".avi") || path.endsWith(".mov")) {
                    {
                        Channel mv = new Channel(title, group, line, Channel.MOVIE, null);
                        mv.icon = logo;
                        r.movies.add(mv);
                    }
                } else {
                    r.live.add(new Channel(title, group, line, Channel.LIVE, null));
                }
                name = null;
                group = "Other";
            }
        }
        if (r.live.isEmpty() && r.movies.isEmpty() && r.series.isEmpty()) {
            throw new IOException("Playlist has no entries");
        }
        return r;
    }
}
