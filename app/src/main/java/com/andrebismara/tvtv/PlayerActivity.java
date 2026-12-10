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

import java.util.List;

public class PlayerActivity extends Activity {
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
                if (c != null && !triedTs && c.url.endsWith(".m3u8") && c.url.contains("/live/")) {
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
        if (list == null || list.isEmpty()) return null;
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

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (player == null) return super.onKeyDown(keyCode, event);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
                play(index + 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                play(index - 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.play();
                }
                Channel c = current();
                if (c != null) showInfo(c.name);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
