package com.andrebismara.tvtv;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Lists the episodes of one series. */
public class EpisodesActivity extends BaseActivity {
    /** Every episode of the series (all seasons), in order; used as the player playlist. */
    private final List<Channel> all = new ArrayList<>();
    /** Episodes of the selected season (what the list shows). */
    private final List<Channel> episodes = new ArrayList<>();
    private final List<Integer> seasonNumbers = new ArrayList<>();
    private final List<Button> seasonButtons = new ArrayList<>();
    private int selectedSeason = -1;
    private ItemAdapter<Channel> adapter;
    private TextView statusText;
    private TvList listView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        final String seriesId = getIntent().getStringExtra("seriesId");
        final String seriesName = getIntent().getStringExtra("seriesName");
        final String resumeUrl = getIntent().getStringExtra("resumeUrl");

        ((TextView) findViewById(R.id.titleText)).setText(seriesName);
        String icon = getIntent().getStringExtra("icon");
        if (icon != null) {
            ImageView poster = findViewById(R.id.posterImage);
            poster.setVisibility(View.VISIBLE);
            Posters.load(poster, icon);
        }
        statusText = findViewById(R.id.statusText);
        listView = findViewById(R.id.listView);
        adapter = new ItemAdapter<>(this, episodes);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                playAt(position);
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.toggleFavorite(EpisodesActivity.this, episodes.get(position));
                adapter.notifyDataSetChanged();
                return true;
            }
        });

        statusText.setText(R.string.loading_episodes);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Channel> list = IptvClient.loadEpisodes(
                            Session.server, Session.user, Session.pass, seriesId, seriesName);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            if (list.isEmpty()) {
                                statusText.setText(R.string.no_episodes);
                                return;
                            }
                            all.addAll(list);
                            buildSeasons();
                            statusText.setText(getString(R.string.items_count, list.size()));
                            int resumeIdx = -1;
                            if (resumeUrl != null) {
                                for (int i = 0; i < all.size(); i++) {
                                    if (resumeUrl.equals(all.get(i).url)) {
                                        resumeIdx = i;
                                        break;
                                    }
                                }
                            }
                            int firstSeason = 0;
                            if (resumeIdx >= 0) {
                                int idx = seasonNumbers.indexOf(all.get(resumeIdx).season);
                                if (idx >= 0) firstSeason = idx;
                            }
                            showSeason(firstSeason);
                            listView.requestFocus();
                            if (resumeIdx >= 0) {
                                int pos = episodes.indexOf(all.get(resumeIdx));
                                if (pos >= 0) listView.setSelection(pos);
                                playAt(pos >= 0 ? pos : 0);
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText(getString(R.string.error_fmt, e.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private void buildSeasons() {
        seasonNumbers.clear();
        for (Channel c : all) {
            if (!seasonNumbers.contains(c.season)) seasonNumbers.add(c.season);
        }
        java.util.Collections.sort(seasonNumbers);
        LinearLayout bar = findViewById(R.id.seasonBar);
        bar.removeAllViews();
        seasonButtons.clear();
        if (seasonNumbers.size() <= 1) return;
        findViewById(R.id.seasonScroll).setVisibility(View.VISIBLE);
        for (int i = 0; i < seasonNumbers.size(); i++) {
            final int idx = i;
            int n = seasonNumbers.get(i);
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setText(n > 0 ? getString(R.string.season_n, n) : getString(R.string.season_unknown));
            b.setTextSize(Device.isTv(this) ? 18 : 16);
            b.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Math.round(10 * getResources().getDisplayMetrics().density));
            bar.addView(b, lp);
            seasonButtons.add(b);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSeason(idx);
                    listView.requestFocus();
                }
            });
            b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean has) {
                    if (has && idx != selectedSeason) {
                        // Not directly: focus can change while the list is laying out.
                        listView.post(new Runnable() {
                            @Override
                            public void run() {
                                if (idx != selectedSeason) showSeason(idx);
                            }
                        });
                    }
                }
            });
        }
    }

    private void showSeason(int idx) {
        selectedSeason = idx;
        int season = seasonNumbers.get(idx);
        episodes.clear();
        for (Channel c : all) {
            if (c.season == season) episodes.add(c);
        }
        adapter.notifyDataSetChanged();
        listView.scrollToPosition(0);
        float density = getResources().getDisplayMetrics().density;
        int accent = ThemeHelper.color(this, android.R.attr.colorAccent);
        int ring = ThemeHelper.color(this, android.R.attr.textColorPrimary);
        int normalBg = ThemeHelper.color(this, android.R.attr.colorButtonNormal) | 0xFF000000;
        for (int i = 0; i < seasonButtons.size(); i++) {
            Button b = seasonButtons.get(i);
            boolean sel = i == idx;
            int focusFill = ThemeHelper.color(this, R.attr.selFocused) | 0xFF000000;
            GradientDrawable on = new GradientDrawable();
            on.setColor(sel ? accent : normalBg);
            on.setCornerRadius(4 * density);
            if (sel) on.setStroke(Math.round(3 * density), ring);
            GradientDrawable foc = new GradientDrawable();
            foc.setColor(focusFill);
            foc.setCornerRadius(4 * density);
            foc.setStroke(Math.round(3 * density), ring);
            StateListDrawable sl = new StateListDrawable();
            sl.addState(new int[]{android.R.attr.state_focused}, foc);
            sl.addState(new int[]{}, on);
            b.setBackground(sl);
            int normalText = ThemeHelper.color(this, android.R.attr.textColorPrimary);
            int focusText = ThemeHelper.contrastOn(focusFill);
            b.setTextColor(new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_focused}, {}},
                    new int[]{focusText, sel ? ThemeHelper.contrastOn(accent) : normalText}));
            b.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void playAt(int position) {
        // The playlist is the whole series so playback continues into the next season.
        Session.playlist = new ArrayList<>(all);
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("index", Math.max(0, all.indexOf(episodes.get(position))));
        startActivity(i);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (OkHold.handle(event, listView, new OkHold.Callback() {
            @Override
            public void onHold(int position) {
                if (position < episodes.size()) {
                    Nav.toggleFavorite(EpisodesActivity.this, episodes.get(position));
                    adapter.notifyDataSetChanged();
                }
            }
        })) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            int p = listView.getSelectedItemPosition();
            if (p >= 0 && p < episodes.size()) {
                Nav.toggleFavorite(this, episodes.get(p));
                adapter.notifyDataSetChanged();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }
}
