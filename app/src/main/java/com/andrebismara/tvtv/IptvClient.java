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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads channel lists from an Xtream Codes server or an M3U playlist. */
public final class IptvClient {
    public static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; AFTMM Build/PS7233) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0 Safari/537.36";

    private IptvClient() {}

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
        c.setReadTimeout(60000);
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

    public static List<Channel> loadXtream(String server, String user, String pass) throws Exception {
        String base = normalizeBase(server);
        String api = base + "/player_api.php?username=" + enc(user) + "&password=" + enc(pass);

        JSONObject info = new JSONObject(http(api));
        JSONObject userInfo = info.optJSONObject("user_info");
        if (userInfo == null || !"1".equals(userInfo.optString("auth"))) {
            throw new IOException("Invalid username or password");
        }
        String status = userInfo.optString("status", "Active");
        if (status.length() > 0 && !"Active".equalsIgnoreCase(status)) {
            throw new IOException("Account status: " + status);
        }

        Map<String, String> categories = new HashMap<>();
        JSONArray cats = new JSONArray(http(api + "&action=get_live_categories"));
        for (int i = 0; i < cats.length(); i++) {
            JSONObject o = cats.getJSONObject(i);
            categories.put(o.optString("category_id"), o.optString("category_name"));
        }

        List<Channel> out = new ArrayList<>();
        JSONArray streams = new JSONArray(http(api + "&action=get_live_streams"));
        for (int i = 0; i < streams.length(); i++) {
            JSONObject o = streams.getJSONObject(i);
            String id = o.optString("stream_id");
            if (id.isEmpty()) continue;
            String group = categories.get(o.optString("category_id"));
            if (group == null || group.isEmpty()) group = "Other";
            String url = base + "/live/" + enc(user) + "/" + enc(pass) + "/" + id + ".m3u8";
            out.add(new Channel(o.optString("name", id), group, url));
        }
        if (out.isEmpty()) {
            throw new IOException("No live channels found");
        }
        return out;
    }

    private static final Pattern GROUP = Pattern.compile("group-title=\"([^\"]*)\"");

    public static List<Channel> loadM3u(String playlistUrl) throws Exception {
        String text = http(playlistUrl.trim());
        List<Channel> out = new ArrayList<>();
        String name = null;
        String group = "Other";
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF")) {
                Matcher m = GROUP.matcher(line);
                group = m.find() && !m.group(1).isEmpty() ? m.group(1) : "Other";
                int comma = line.lastIndexOf(',');
                name = comma >= 0 ? line.substring(comma + 1).trim() : "Channel";
            } else if (line.length() > 0 && !line.startsWith("#")) {
                out.add(new Channel(name != null && !name.isEmpty() ? name : line, group, line));
                name = null;
                group = "Other";
            }
        }
        if (out.isEmpty()) {
            throw new IOException("Playlist has no channels");
        }
        return out;
    }
}
