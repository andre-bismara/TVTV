package com.andrebismara.tvtv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;

public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView playerView;
    private TextView infoText;
    private TextView epgText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideInfo = new Runnable() {
        @Override
        public void run() {
            infoText.setVisibility(TextView.GONE);
        }
    };

    private int index;
    private boolean triedTs;
    private int epgToken = 0;
    private boolean epgPanelOpen = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.playerView);
        infoText = findViewById(R.id.infoText);
        epgText = findViewById(R.id.epgText);
        index = getIntent().getIntExtra("index", 0);
    }

    @Override
    protected void onStart() {
        super.onStart();
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(IptvClient.USER_AGENT)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(15000);
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .setSeekBackIncrementMs(10000)
                .setSeekForwardIncrementMs(10000)
                .build();
        playerView.setPlayer(player);

        Channel first = current();
        boolean live = first == null || first.kind == Channel.LIVE;
        boolean episode = first != null && first.kind == Channel.EPISODE;
        // Live TV is zapped with the D-pad; movies and episodes get the full on-screen controls.
        playerView.setUseController(!live);
        playerView.setControllerShowTimeoutMs(4000);
        playerView.setShowRewindButton(true);
        playerView.setShowFastForwardButton(true);
        playerView.setShowNextButton(episode);
        playerView.setShowPreviousButton(episode);

        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                Channel c = current();
                if (c != null && !triedTs && c.kind == Channel.LIVE
                        && c.url.endsWith(".m3u8") && c.url.contains("/live/")) {
                    // Some Xtream servers only serve MPEG-TS.
                    triedTs = true;
                    String ts = c.url.substring(0, c.url.length() - ".m3u8".length()) + ".ts";
                    player.setMediaItem(MediaItem.fromUri(ts));
                    player.prepare();
                    player.setPlayWhenReady(true);
                } else {
                    showInfo("Playback error: " + error.getErrorCodeName());
                }
            }

            @Override
            public void onMediaItemTransition(MediaItem mediaItem, int reason) {
                Channel c = current();
                if (c != null && c.kind == Channel.EPISODE && player != null) {
                    index = player.getCurrentMediaItemIndex();
                    Channel now = current();
                    if (now != null) showInfo(now.name);
                }
            }
        });
        start(index);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(hideInfo);
        epgToken++;
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private Channel current() {
        List<Channel> list = Session.playlist;
        if (list == null || list.isEmpty() || index < 0 || index >= list.size()) return null;
        return list.get(index);
    }

    /** First start of the activity: episodes are queued as one playlist, everything else is single. */
    private void start(int i) {
        List<Channel> list = Session.playlist;
        if (list == null || list.isEmpty()) {
            finish();
            return;
        }
        index = ((i % list.size()) + list.size()) % list.size();
        Channel c = list.get(index);
        if (c.kind == Channel.EPISODE) {
            List<MediaItem> items = new ArrayList<>();
            for (Channel e : list) {
                items.add(MediaItem.fromUri(e.url));
            }
            player.setMediaItems(items, index, 0);
            player.prepare();
            player.setPlayWhenReady(true);
            showInfo(c.name);
        } else {
            play(index);
        }
    }

    /** Switch to another channel (live) or item (movie). */
    private void play(int i) {
        List<Channel> list = Session.playlist;
        if (list == null || list.isEmpty()) {
            finish();
            return;
        }
        index = ((i % list.size()) + list.size()) % list.size();
        triedTs = false;
        Channel c = list.get(index);
        player.setMediaItem(MediaItem.fromUri(c.url));
        player.prepare();
        player.setPlayWhenReady(true);
        showInfo((index + 1) + ". " + c.name);
        if (c.kind == Channel.LIVE) {
            loadNowNext(c);
            if (epgPanelOpen) loadEpgPanel(c);
        }
    }

    private void showInfo(String text) {
        infoText.setText(text);
        infoText.setVisibility(TextView.VISIBLE);
        handler.removeCallbacks(hideInfo);
        handler.postDelayed(hideInfo, 5000);
    }

    /** Appends now/next to the channel banner. */
    private void loadNowNext(final Channel c) {
        if (c.streamId == null || Session.m3u) return;
        final int token = ++epgToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String text = EpgItem.nowNext(IptvClient.loadEpg(
                            Session.server, Session.user, Session.pass, c.streamId, 2));
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (token == epgToken && player != null) {
                                showInfo((index + 1) + ". " + c.name + "\n" + text);
                            }
                        }
                    });
                } catch (Exception ignored) {
                    // EPG is optional.
                }
            }
        }).start();
    }

    /** Full guide panel (next programs) for the current live channel. */
    private void loadEpgPanel(final Channel c) {
        if (c.streamId == null || Session.m3u) {
            epgText.setText("Program guide is only available for Xtream Codes logins");
            return;
        }
        epgText.setText("Loading guide...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text;
                try {
                    List<EpgItem> items = IptvClient.loadEpg(
                            Session.server, Session.user, Session.pass, c.streamId, 8);
                    if (items.isEmpty()) {
                        text = "No program guide for this channel";
                    } else {
                        StringBuilder sb = new StringBuilder(c.name);
                        for (EpgItem e : items) {
                            sb.append("\n").append(e.timeRange()).append("  ").append(e.title);
                        }
                        text = sb.toString();
                    }
                } catch (Exception e) {
                    text = "Could not load the guide";
                }
                final String shown = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (epgPanelOpen) epgText.setText(shown);
                    }
                });
            }
        }).start();
    }

    private void toggleEpgPanel() {
        Channel c = current();
        if (c == null) return;
        epgPanelOpen = !epgPanelOpen;
        epgText.setVisibility(epgPanelOpen ? TextView.VISIBLE : TextView.GONE);
        if (epgPanelOpen) loadEpgPanel(c);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        Channel c = current();
        boolean live = c == null || c.kind == Channel.LIVE;
        if (player == null || !live) {
            // Movies and episodes: the on-screen controller (seek bar, play/pause, +-10 s,
            // next/previous episode) handles the remote.
            if (player != null && c != null && c.kind == Channel.MOVIE) {
                if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
                    play(index + 1);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                    play(index - 1);
                    return true;
                }
            }
            return super.onKeyDown(keyCode, event);
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                play(index + 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                play(index - 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO:
                toggleEpgPanel();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.play();
                }
                if (c != null) {
                    showInfo(c.name);
                    loadNowNext(c);
                }
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
