package com.andrebismara.tvtv;

import android.os.Bundle;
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
import java.util.List;
import java.util.Locale;

/** Searches live TV, movies and series at once. */
public class SearchActivity extends BaseActivity {
    private static final int MAX_RESULTS = 400;

    private final List<Channel> results = new ArrayList<>();
    private ArrayAdapter<Channel> adapter;
    private EditText searchField;
    private TextView statusText;
    private ListView listView;
    private Button sortButton;
    private volatile boolean loadingVod = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);
        searchField = findViewById(R.id.searchField);
        statusText = findViewById(R.id.statusText);
        listView = findViewById(R.id.listView);
        sortButton = findViewById(R.id.sortButton);

        adapter = new ItemAdapter<>(this, results);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.open(SearchActivity.this, results, position, false);
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.toggleFavorite(SearchActivity.this, results.get(position));
                adapter.notifyDataSetChanged();
                return true;
            }
        });
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                runSearch();
            }
        });
        sortButton.setText(Session.sortLabel(this));
        sortButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.nextSort(SearchActivity.this);
                sortButton.setText(Session.sortLabel(SearchActivity.this));
                runSearch();
            }
        });

        loadVodIfNeeded();
        runSearch();
    }

    /** Xtream movies and series are fetched lazily; make sure they are there before searching. */
    private void loadVodIfNeeded() {
        if (Session.m3u || (Session.movies != null && Session.series != null)) return;
        loadingVod = true;
        statusText.setText(R.string.search_loading);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Session.movies == null) {
                        Session.movies = IptvClient.loadMovies(Session.server, Session.user, Session.pass);
                        Cache.save(getApplicationContext(), "movies", Session.movies);
                    }
                } catch (Exception ignored) {
                    // keep going; live results still work
                }
                try {
                    if (Session.series == null) {
                        Session.series = IptvClient.loadSeries(Session.server, Session.user, Session.pass);
                        Cache.save(getApplicationContext(), "series", Session.series);
                    }
                } catch (Exception ignored) {
                    // keep going
                }
                loadingVod = false;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) runSearch();
                    }
                });
            }
        }).start();
    }

    private void addMatches(List<Channel> src, String q, String tag) {
        if (src == null) return;
        for (Channel c : src) {
            if (results.size() >= MAX_RESULTS) return;
            if (c.name.toLowerCase(Locale.ROOT).contains(q)) {
                results.add(c.withSuffix("  [" + tag + "]"));
            }
        }
    }

    private void runSearch() {
        String q = searchField.getText().toString().trim().toLowerCase(Locale.ROOT);
        results.clear();
        if (q.length() < 2) {
            adapter.notifyDataSetChanged();
            statusText.setText(loadingVod ? getString(R.string.search_loading) : getString(R.string.search_min));
            return;
        }
        addMatches(Session.live, q, getString(R.string.tag_live));
        addMatches(Session.movies, q, getString(R.string.tag_movie));
        addMatches(Session.series, q, getString(R.string.tag_series));
        Session.applySort(results);
        adapter.notifyDataSetChanged();
        String count = getString(R.string.items_count, results.size());
        statusText.setText(loadingVod ? count + "  -  " + getString(R.string.search_loading) : count);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (OkHold.handle(event, listView, new OkHold.Callback() {
            @Override
            public void onHold(int position) {
                if (position < results.size()) {
                    Nav.toggleFavorite(SearchActivity.this, results.get(position));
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
        if (keyCode == KeyEvent.KEYCODE_MENU && listView.hasFocus()) {
            int p = listView.getSelectedItemPosition();
            if (p >= 0 && p < results.size()) {
                Nav.toggleFavorite(this, results.get(p));
                adapter.notifyDataSetChanged();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }
}
