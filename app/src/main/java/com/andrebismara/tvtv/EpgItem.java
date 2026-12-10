package com.andrebismara.tvtv;

import android.content.Context;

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

    /** "Now: X (20:00-21:00)" and "Next: Y (21:00-22:00)" on two lines. */
    public static String nowNext(Context ctx, List<EpgItem> items) {
        if (items == null || items.isEmpty()) return ctx.getString(R.string.no_epg);
        StringBuilder sb = new StringBuilder();
        EpgItem now = items.get(0);
        sb.append(ctx.getString(R.string.now)).append(": ").append(now.title)
                .append(" (").append(now.timeRange()).append(")");
        if (items.size() > 1) {
            EpgItem next = items.get(1);
            sb.append("\n").append(ctx.getString(R.string.next)).append(": ").append(next.title)
                    .append(" (").append(next.timeRange()).append(")");
        }
        return sb.toString();
    }

    /** Now/next followed by the next programs, one per line. */
    public static String guide(Context ctx, List<EpgItem> items) {
        if (items == null || items.isEmpty()) return ctx.getString(R.string.no_epg);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            EpgItem e = items.get(i);
            if (i > 0) sb.append("\n");
            if (i == 0) sb.append(ctx.getString(R.string.now)).append("  ");
            else sb.append("      ");
            sb.append(e.timeRange()).append("  ").append(e.title);
        }
        return sb.toString();
    }
}
