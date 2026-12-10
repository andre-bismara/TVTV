package com.andrebismara.tvtv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.List;
import java.util.Locale;

public class PlayerActivity extends Activity {
    private static final long SEEK_MS = 10000;

    private ExoPlayer player;
    private PlayerView playerView;
    private TextView infoText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideInfo = new Runnable() {
        @Override
        public void run() {
            infoText.setVisibility(TextView.GONE);
        }
    };

    private int index;
    private boolean triedTs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.playerView);
        infoText = findViewById(R.id.infoText);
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
                .build();
        playerView.setPlayer(player);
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
            public void onPlaybackStateChanged(int state) {
                Channel c = current();
                if (state == Player.STATE_ENDED && c != null && c.kind == Channel.EPISODE
                        && index + 1 < Session.playlist.size()) {
                    play(index + 1);
                }
            }
        });
        play(index);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(hideInfo);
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
    }

    private void showInfo(String text) {
        infoText.setText(text);
        infoText.setVisibility(TextView.VISIBLE);
        handler.removeCallbacks(hideInfo);
        handler.postDelayed(hideInfo, 3500);
    }

    private static String fmt(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        }
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    private void showPosition() {
        Channel c = current();
        String name = c != null ? c.name : "";
        long dur = player.getDuration();
        String total = dur == C.TIME_UNSET ? "--:--" : fmt(dur);
        showInfo(name + "\n" + fmt(player.getCurrentPosition()) + " / " + total);
    }

    private void seekBy(long deltaMs) {
        long target = player.getCurrentPosition() + deltaMs;
        long dur = player.getDuration();
        if (dur != C.TIME_UNSET) {
            target = Math.min(target, dur);
        }
        player.seekTo(Math.max(0, target));
        showPosition();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (player == null) return super.onKeyDown(keyCode, event);
        Channel c = current();
        boolean live = c == null || c.kind == Channel.LIVE;
        switch (keyCode) {
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                play(index + 1);
                return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                play(index - 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (live) {
                    play(index + 1);
                } else {
                    showPosition();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (live) {
                    play(index - 1);
                } else {
                    showPosition();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (live) return true;
                seekBy(-SEEK_MS);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (live) return true;
                seekBy(SEEK_MS);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.play();
                }
                if (live) {
                    if (c != null) showInfo(c.name);
                } else {
                    showPosition();
                }
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
