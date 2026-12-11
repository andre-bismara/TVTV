package com.andrebismara.tvtv;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.AdapterView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Program guide: live channels with the upcoming programs of the highlighted one. */
public class EpgActivity extends BaseActivity {
    private final List<Channel> channels = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int token = 0;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list);
        ((TextView) findViewById(R.id.titleText)).setText(R.string.epg);
        statusText = findViewById(R.id.statusText);
        statusText.setMaxLines(8);
        if (Session.live != null) channels.addAll(Session.live);
        TvList list = findViewById(R.id.listView);
        list.setAdapter(new ItemAdapter<>(this, channels));
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Nav.open(EpgActivity.this, channels, position, false);
            }
        });
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < channels.size()) show(channels.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        if (channels.isEmpty()) statusText.setText(R.string.no_epg);
        else list.requestFocus();
    }

    private void show(final Channel c) {
        handler.removeCallbacksAndMessages(null);
        final int my = ++token;
        if (c.streamId == null || Session.m3u) {
            statusText.setText(c.name + "\n" + getString(R.string.no_epg));
            return;
        }
        statusText.setText(c.name);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        String m;
                        try {
                            m = c.name + "\n" + EpgItem.guide(EpgActivity.this, IptvClient.loadEpg(
                                    Session.server, Session.user, Session.pass, c.streamId, 6));
                        } catch (Exception e) {
                            m = c.name + "\n" + getString(R.string.no_epg);
                        }
                        final String msg = m;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (my == token && !isFinishing()) statusText.setText(msg);
                            }
                        });
                    }
                }).start();
            }
        }, 300);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
