package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Shared "open this list item" behaviour for the lists and the search screen. */
public final class Nav {
    private Nav() {}

    public static void open(Activity a, List<Channel> visible, int position, boolean resumeEpisode) {
        Channel c = visible.get(position);
        if (c.kind == Channel.SERIES) {
            Intent i = new Intent(a, EpisodesActivity.class);
            i.putExtra("seriesId", c.seriesId);
            i.putExtra("seriesName", c.name);
            i.putExtra("icon", c.icon);
            a.startActivity(i);
            return;
        }
        if (c.kind == Channel.EPISODE && resumeEpisode && c.seriesId != null && !Session.m3u) {
            Intent i = new Intent(a, EpisodesActivity.class);
            i.putExtra("seriesId", c.seriesId);
            i.putExtra("seriesName", c.group);
            i.putExtra("resumeUrl", c.url);
            a.startActivity(i);
            return;
        }
        List<Channel> playlist = new ArrayList<>();
        int index = 0;
        if (c.kind == Channel.LIVE || c.kind == Channel.MOVIE) {
            // Zapping happens among items of the same kind.
            for (int j = 0; j < visible.size(); j++) {
                Channel x = visible.get(j);
                if (x.kind == c.kind) {
                    if (j == position) index = playlist.size();
                    playlist.add(x);
                }
            }
        } else {
            playlist.add(c);
        }
        Session.playlist = playlist;
        Intent i = new Intent(a, PlayerActivity.class);
        i.putExtra("index", index);
        a.startActivity(i);
    }

    public static void toggleFavorite(Activity a, Channel c) {
        boolean added = Library.toggleFavorite(c);
        Toast.makeText(a, added ? R.string.fav_added : R.string.fav_removed, Toast.LENGTH_SHORT).show();
    }
}
