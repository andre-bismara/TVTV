package com.andrebismara.tvtv;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** One program of the electronic program guide. */
public class EpgItem {
    public final String title;
    public final long startMs;
    public final long endMs;

    public EpgItem(String title, long startMs, long endMs) {
        this.title = title;
        this.startMs = startMs;
        this.endMs = endMs;
    }

    public String timeRange() {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.getDefault());
        return f.format(new Date(startMs)) + "-" + f.format(new Date(endMs));
    }

    /** "Now: X (20:00-21:00)  |  Next: Y (21:00-22:00)" */
    public static String nowNext(List<EpgItem> items) {
        if (items == null || items.isEmpty()) return "No program guide for this channel";
        StringBuilder sb = new StringBuilder();
        EpgItem now = items.get(0);
        sb.append("Now: ").append(now.title).append(" (").append(now.timeRange()).append(")");
        if (items.size() > 1) {
            EpgItem next = items.get(1);
            sb.append("\nNext: ").append(next.title).append(" (").append(next.timeRange()).append(")");
        }
        return sb.toString();
    }
}
