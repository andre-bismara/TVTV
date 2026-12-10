package com.andrebismara.tvtv;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Lists the episodes of one series. */
public class EpisodesActivity extends BaseActivity {
    private final List<Channel> episodes = new ArrayList<>();
    private ArrayAdapter<Channel> adapter;
    private TextView statusText;
    private ListView listView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        final String seriesId = getIntent().getStringExtra("seriesId");
        final String seriesName = getIntent().getStringExtra("seriesName");
        final String resumeUrl = getIntent().getStringExtra("resumeUrl");

        ((TextView) findViewById(R.id.titleText)).setText(seriesName);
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
                            episodes.addAll(list);
                            adapter.notifyDataSetChanged();
                            statusText.setText(getString(R.string.items_count, list.size()));
                            listView.requestFocus();
                            if (resumeUrl != null) {
                                for (int i = 0; i < episodes.size(); i++) {
                                    if (resumeUrl.equals(episodes.get(i).url)) {
                                        listView.setSelection(i);
                                        playAt(i);
                                        break;
                                    }
                                }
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

    private void playAt(int position) {
        Session.playlist = new ArrayList<>(episodes);
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("index", position);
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
