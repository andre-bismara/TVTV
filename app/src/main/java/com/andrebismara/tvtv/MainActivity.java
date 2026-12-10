package com.andrebismara.tvtv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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

public class MainActivity extends Activity {
    private static final String ALL = "All";
    private static final int LIVE = 0;
    private static final int MOVIES = 1;
    private static final int SERIES = 2;

    private final List<String> categoryNames = new ArrayList<>();
    private final List<Channel> visible = new ArrayList<>();
    private ArrayAdapter<String> categoryAdapter;
    private ArrayAdapter<Channel> channelAdapter;
    private ListView categoryList;
    private ListView channelList;
    private TextView statusText;

    private final android.os.Handler epgHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private int epgToken = 0;

    private int section = LIVE;
    private String selectedGroup = ALL;
    private String query = "";
    /** When not null, the channel list shows the episodes of one series. */
    private List<Channel> episodes = null;
    private String episodesTitle = "";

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

        categoryList = findViewById(R.id.categoryList);
        channelList = findViewById(R.id.channelList);
        statusText = findViewById(R.id.statusText);
        EditText searchField = findViewById(R.id.searchField);

        categoryAdapter = new ArrayAdapter<>(this, R.layout.list_item, categoryNames);
        categoryList.setAdapter(categoryAdapter);
        channelAdapter = new ArrayAdapter<>(this, R.layout.list_item, visible);
        channelList.setAdapter(channelAdapter);

        findViewById(R.id.liveButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSection(LIVE);
            }
        });
        findViewById(R.id.moviesButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSection(MOVIES);
            }
        });
        findViewById(R.id.seriesButton).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectSection(SERIES);
            }
        });
        ((Button) findViewById(R.id.logoutButton)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.clear();
                Intent i = new Intent(MainActivity.this, LoginActivity.class);
                i.putExtra("noauto", true);
                startActivity(i);
                finish();
            }
        });

        categoryList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                selectedGroup = categoryNames.get(position);
                episodes = null;
                refresh();
                channelList.requestFocus();
            }
        });
        channelList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Channel c = visible.get(position);
                if (c.kind == Channel.SERIES) {
                    openSeries(c);
                } else {
                    Session.playlist = new ArrayList<>(visible);
                    Intent i = new Intent(MainActivity.this, PlayerActivity.class);
                    i.putExtra("index", position);
                    startActivity(i);
                }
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

    private List<Channel> source() {
        switch (section) {
            case MOVIES:
                return Session.movies;
            case SERIES:
                return Session.series;
            default:
                return Session.live;
        }
    }

    private void selectSection(final int s) {
        section = s;
        selectedGroup = ALL;
        episodes = null;
        if (source() != null) {
            statusText.setText("");
            rebuildCategories();
            refresh();
            channelList.requestFocus();
            return;
        }
        // Xtream: movies and series are fetched on first use.
        statusText.setText("Loading...");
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
                                statusText.setText("Error: " + e.getMessage());
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void openSeries(final Channel series) {
        statusText.setText("Loading episodes...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Channel> list = IptvClient.loadEpisodes(
                            Session.server, Session.user, Session.pass, series.seriesId, series.name);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (list.isEmpty()) {
                                statusText.setText("No episodes found");
                                return;
                            }
                            episodes = list;
                            episodesTitle = series.name;
                            refresh();
                            channelList.requestFocus();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText("Error: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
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
                        String text;
                        try {
                            text = EpgItem.nowNext(IptvClient.loadEpg(
                                    Session.server, Session.user, Session.pass, c.streamId, 2));
                        } catch (Exception e) {
                            return;
                        }
                        final String msg = c.name + "\n" + text;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (token == epgToken && episodes == null && section == LIVE) {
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
        categoryNames.add(ALL);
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
        List<Channel> src = episodes != null ? episodes : source();
        if (src != null) {
            for (Channel c : src) {
                if (episodes == null && !ALL.equals(selectedGroup) && !selectedGroup.equals(c.group)) continue;
                if (!query.isEmpty() && !c.name.toLowerCase(Locale.ROOT).contains(query)) continue;
                visible.add(c);
            }
        }
        channelAdapter.notifyDataSetChanged();
        if (episodes != null) {
            statusText.setText(episodesTitle + "  (Back returns to the series list)");
        } else {
            statusText.setText(visible.size() + " items");
        }
    }

    @Override
    public void onBackPressed() {
        if (episodes != null) {
            episodes = null;
            refresh();
        } else {
            super.onBackPressed();
        }
    }
}
