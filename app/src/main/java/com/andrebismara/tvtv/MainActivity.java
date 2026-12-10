package com.andrebismara.tvtv;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends BaseActivity {
    private static final int LIVE = 0;
    private static final int MOVIES = 1;
    private static final int SERIES = 2;
    private static final int FAVORITES = 3;
    private static final int CONTINUE = 4;

    private final List<String> categoryNames = new ArrayList<>();
    private final List<Channel> visible = new ArrayList<>();
    private ArrayAdapter<String> categoryAdapter;
    private ArrayAdapter<Channel> channelAdapter;
    private ListView categoryList;
    private ListView channelList;
    private TextView statusText;
    private Button sortButton;

    private final Handler epgHandler = new Handler(Looper.getMainLooper());
    private int epgToken = 0;

    private int section = LIVE;
    private String allLabel;
    private String selectedGroup;
    private String query = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Session.live == null && Session.movies == null && Session.series == null) {
            // Process was restarted; go back through login (auto-login).
            startActivity(new Intent(this, LoginActivity.class));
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

        categoryAdapter = new ArrayAdapter<>(this, R.layout.list_item, categoryNames);
        categoryList.setAdapter(categoryAdapter);
        channelAdapter = new ArrayAdapter<>(this, R.layout.list_item, visible);
        channelList.setAdapter(channelAdapter);

        findViewById(R.id.liveButton).setOnClickListener(sectionClick(LIVE));
        findViewById(R.id.moviesButton).setOnClickListener(sectionClick(MOVIES));
        findViewById(R.id.seriesButton).setOnClickListener(sectionClick(SERIES));
        findViewById(R.id.favButton).setOnClickListener(sectionClick(FAVORITES));
        findViewById(R.id.continueButton).setOnClickListener(sectionClick(CONTINUE));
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
                channelList.requestFocus();
            }
        });
        channelList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.open(MainActivity.this, visible, position, section == CONTINUE);
            }
        });
        // Touch: long press. Fire TV remote: Menu button (see onKeyDown).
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
        // Favorites / progress may have changed while another screen was open.
        if (section == FAVORITES || section == CONTINUE) {
            rebuildCategories();
            refresh();
        } else {
            channelAdapter.notifyDataSetChanged();
        }
    }

    private View.OnClickListener sectionClick(final int s) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSection(s);
            }
        };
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
        selectedGroup = allLabel;
        if (source() != null) {
            statusText.setText("");
            rebuildCategories();
            refresh();
            channelList.requestFocus();
            return;
        }
        // Xtream: movies and series are fetched on first use.
        statusText.setText(R.string.loading);
        visible.clear();
        channelAdapter.notifyDataSetChanged();
        categoryNames.clear();
        categoryAdapter.notifyDataSetChanged();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Channel> list = s == MOVIES
                            ? IptvClient.loadMovies(Session.server, Session.user, Session.pass)
                            : IptvClient.loadSeries(Session.server, Session.user, Session.pass);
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

    private void rebuildCategories() {
        categoryNames.clear();
        categoryNames.add(allLabel);
        List<Channel> src = source();
        if (src != null) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Channel c : src) {
                Integer n = counts.get(c.group);
                counts.put(c.group, n == null ? 1 : n + 1);
            }
            categoryNames.addAll(counts.keySet());
        }
        categoryAdapter.notifyDataSetChanged();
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
        // Continue watching keeps "most recent first" unless the user picks a sort order.
        Session.applySort(visible);
        channelAdapter.notifyDataSetChanged();
        if (visible.isEmpty() && (section == FAVORITES || section == CONTINUE)) {
            statusText.setText(R.string.empty_list);
        } else {
            statusText.setText(getString(R.string.items_count, visible.size()));
        }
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
