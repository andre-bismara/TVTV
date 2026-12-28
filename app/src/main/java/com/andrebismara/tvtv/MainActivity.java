package com.andrebismara.tvtv;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends BaseActivity implements Session.Listener {
    private static final int LIVE = 0;
    private static final int MOVIES = 1;
    private static final int SERIES = 2;
    private static final int FAVORITES = 3;
    private static final int CONTINUE = 4;

    private final List<String> categoryNames = new ArrayList<>();
    /** What the category list shows: the name plus the item count in parentheses. */
    private final List<String> categoryLabels = new ArrayList<>();
    private final List<Channel> visible = new ArrayList<>();
    private ItemAdapter<String> categoryAdapter;
    private ItemAdapter<Channel> channelAdapter;
    private TvList categoryList;
    private TvList channelList;
    private TextView statusText;
    private Button sortButton;

    private Button[] tabs;
    private Drawable.ConstantState[] tabBackgrounds;
    private ColorStateList[] tabTextColors;

    private final Handler epgHandler = new Handler(Looper.getMainLooper());
    private int epgToken = 0;

    private int section = LIVE;
    private String allLabel;
    private String selectedGroup;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Session.signedIn()) {
            // Process was restarted: run the normal start-up (saved login + cache) again.
            Intent i = new Intent(this, SplashActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        allLabel = getString(R.string.all);
        selectedGroup = allLabel;

        categoryList = findViewById(R.id.categoryList);
        channelList = findViewById(R.id.channelList);
        statusText = findViewById(R.id.statusText);
        sortButton = findViewById(R.id.sortButton);
        EditText searchField = findViewById(R.id.searchField);

        categoryAdapter = new ItemAdapter<>(this, categoryLabels);
        categoryList.setAdapter(categoryAdapter);
        channelAdapter = new ItemAdapter<>(this, visible);
        channelList.setAdapter(channelAdapter);

        int[] ids = {R.id.liveButton, R.id.moviesButton, R.id.seriesButton, R.id.favButton, R.id.continueButton};
        tabs = new Button[ids.length];
        tabBackgrounds = new Drawable.ConstantState[ids.length];
        tabTextColors = new ColorStateList[ids.length];
        for (int i = 0; i < ids.length; i++) {
            tabs[i] = findViewById(ids[i]);
            tabBackgrounds[i] = tabs[i].getBackground().getConstantState();
            tabTextColors[i] = tabs[i].getTextColors();
            tabs[i].setOnClickListener(sectionClick(i));
        }
        findViewById(R.id.epgButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, EpgActivity.class));
            }
        });
        findViewById(R.id.searchButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SearchActivity.class));
            }
        });
        findViewById(R.id.settingsButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        sortButton.setText(Session.sortLabel(this));
        sortButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.nextSort(MainActivity.this);
                sortButton.setText(Session.sortLabel(MainActivity.this));
                refresh();
            }
        });

        categoryList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                selectedGroup = categoryNames.get(position);
                refresh();
                categoryAdapter.setMarked(position);
            }
        });
        channelList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.open(MainActivity.this, visible, position, section == CONTINUE);
            }
        });
        // Touch: long press on the title. Remote: hold OK (see dispatchKeyEvent) or the Menu button.
        channelList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                toggleFavorite(position);
                return true;
            }
        });
        channelList.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < visible.size()) {
                    previewEpg(visible.get(position));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
        });

        selectSection(LIVE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (channelAdapter == null) return;
        Updater.check(this, false);
        Session.listener = this;
        Session.deliverPending();
        // Favorites / progress may have changed while another screen was open.
        if (section == FAVORITES || section == CONTINUE) {
            rebuildCategories();
            refresh();
        } else {
            channelAdapter.notifyDataSetChanged();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (Session.listener == this) Session.listener = null;
    }

    // ------------------------------------------------------ background events

    @Override
    public void onListsUpdated() {
        if (channelAdapter == null || isFinishing()) return;
        rebuildCategories();
        refresh();
    }

    @Override
    public void onAuthFailed(String message) {
        // The saved login stopped working: only now do we show the login screen.
        Session.clear();
        Cache.clear(getApplicationContext());
        getSharedPreferences("tvtv", MODE_PRIVATE).edit().putBoolean("signed_in", false).apply();
        Intent i = new Intent(this, LoginActivity.class);
        i.putExtra("error", message != null ? message : getString(R.string.auth_failed));
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        finish();
    }

    // --------------------------------------------------------------- tabs

    private View.OnClickListener sectionClick(final int s) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSection(s);
            }
        };
    }

    /** The selected tab uses the accent color of the current theme, so it differs per color scheme. */
    /** Movies and series are shown as a grid of posters; everything else stays a text list. */
    private void applyListMode() {
        boolean grid = section == MOVIES || section == SERIES;
        int span = 1;
        if (grid) {
            boolean land = getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            span = Device.isTv(this) ? 4 : (land ? 4 : 3);
        }
        channelAdapter.setPoster(grid, span);
        channelList.setGridSpan(span);
        channelList.setAdapter(channelAdapter);
    }

    private void highlightTabs() {
        float density = getResources().getDisplayMetrics().density;
        int accent = ThemeHelper.color(this, android.R.attr.colorAccent);
        int ring = ThemeHelper.color(this, android.R.attr.textColorPrimary);
        int onAccent = ThemeHelper.contrastOn(accent);
        for (int i = 0; i < tabs.length; i++) {
            Button b = tabs[i];
            if (i == section) {
                GradientDrawable normal = new GradientDrawable();
                normal.setColor(accent);
                normal.setCornerRadius(4 * density);
                normal.setStroke(Math.round(3 * density), ring);
                GradientDrawable focused = new GradientDrawable();
                focused.setColor(accent);
                focused.setCornerRadius(4 * density);
                focused.setStroke(Math.round(3 * density), ring);
                StateListDrawable sl = new StateListDrawable();
                sl.addState(new int[]{android.R.attr.state_focused}, focused);
                sl.addState(new int[]{}, normal);
                b.setBackground(sl);
                b.setTextColor(onAccent);
                b.setTypeface(null, Typeface.BOLD);
            } else {
                b.setBackground(tabBackgrounds[i].newDrawable(getResources()));
                b.setTextColor(tabTextColors[i]);
                b.setTypeface(null, Typeface.NORMAL);
            }
        }
    }

    private List<Channel> source() {
        switch (section) {
            case MOVIES:
                return Session.movies;
            case SERIES:
                return Session.series;
            case FAVORITES:
                return Library.favorites();
            case CONTINUE:
                return Library.historyChannels();
            default:
                return Session.live;
        }
    }

    private void selectSection(final int s) {
        section = s;
        android.util.Log.d("TVTV", "section " + s);
        applyListMode();
        selectedGroup = allLabel;
        highlightTabs();
        if (source() != null) {
            statusText.setText("");
            rebuildCategories();
            refresh();
            return;
        }
        // Xtream: movies and series are fetched on first use, then kept in the cache.
        statusText.setText(R.string.loading);
        visible.clear();
        channelAdapter.notifyDataSetChanged();
        categoryNames.clear();
        categoryLabels.clear();
        categoryAdapter.notifyDataSetChanged();
        final android.content.Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Channel> list = s == MOVIES
                            ? IptvClient.loadMovies(Session.server, Session.user, Session.pass)
                            : IptvClient.loadSeries(Session.server, Session.user, Session.pass);
                    Cache.save(app, s == MOVIES ? "movies" : "series", list);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (s == MOVIES) {
                                Session.movies = list;
                            } else {
                                Session.series = list;
                            }
                            if (section == s && !isFinishing()) {
                                selectSection(s);
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (section == s) {
                                statusText.setText(getString(R.string.error_fmt, e.getMessage()));
                            }
                        }
                    });
                }
            }
        }).start();
    }

    // ---------------------------------------------------------- favorites, EPG

    private void toggleFavorite(int position) {
        if (position < 0 || position >= visible.size()) return;
        Nav.toggleFavorite(this, visible.get(position));
        if (section == FAVORITES) {
            refresh();
        } else {
            channelAdapter.notifyDataSetChanged();
        }
    }

    /** Shows now/next for the highlighted live channel (Xtream only), after a short pause. */
    private void previewEpg(final Channel c) {
        epgHandler.removeCallbacksAndMessages(null);
        if (c.kind != Channel.LIVE || c.streamId == null || Session.m3u) return;
        final int token = ++epgToken;
        epgHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String msg;
                        try {
                            msg = c.name + "\n" + EpgItem.nowNext(MainActivity.this, IptvClient.loadEpg(
                                    Session.server, Session.user, Session.pass, c.streamId, 2));
                        } catch (Exception e) {
                            return;
                        }
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (token == epgToken && !isFinishing()) {
                                    statusText.setText(msg);
                                }
                            }
                        });
                    }
                }).start();
            }
        }, 400);
    }

    // ------------------------------------------------------------- lists

    private void rebuildCategories() {
        categoryNames.clear();
        categoryLabels.clear();
        categoryNames.add(allLabel);
        List<Channel> src = source();
        categoryLabels.add(allLabel + " (" + (src == null ? 0 : src.size()) + ")");
        if (src != null) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Channel c : src) {
                Integer n = counts.get(c.group);
                counts.put(c.group, n == null ? 1 : n + 1);
            }
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                categoryNames.add(e.getKey());
                categoryLabels.add(e.getKey() + " (" + e.getValue() + ")");
            }
        }
        categoryAdapter.notifyDataSetChanged();
        categoryAdapter.setMarked(Math.max(0, categoryNames.indexOf(selectedGroup)));
    }

    private void refresh() {
        visible.clear();
        List<Channel> src = source();
        if (src != null) {
            for (Channel c : src) {
                if (!allLabel.equals(selectedGroup) && !selectedGroup.equals(c.group)) continue;
                if (!query.isEmpty() && !c.name.toLowerCase(Locale.ROOT).contains(query)) continue;
                visible.add(c);
            }
        }
        Session.applySort(visible);
        channelAdapter.notifyDataSetChanged();
        if (visible.isEmpty() && (section == FAVORITES || section == CONTINUE)) {
            statusText.setText(R.string.empty_list);
        } else {
            statusText.setText(getString(R.string.items_count, visible.size()));
        }
    }

    // --------------------------------------------------------------- input

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (OkHold.handle(event, channelList, new OkHold.Callback() {
            @Override
            public void onHold(int position) {
                toggleFavorite(position);
            }
        })) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU && channelList != null && channelList.hasFocus()) {
            toggleFavorite(channelList.getSelectedItemPosition());
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
