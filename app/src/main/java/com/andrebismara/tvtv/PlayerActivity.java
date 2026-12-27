package com.andrebismara.tvtv;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlayerActivity extends BaseActivity {
    private static final long BAR_TIMEOUT_MS = 8000;
    private static final long SAVE_EVERY_MS = 10000;

    private ExoPlayer player;
    private PlayerView playerView;
    private TextView infoText;
    private View liveBar;
    private TextView liveTitle;
    private TextView liveEpg;
    private Button btnPlay;
    private Button btnFav;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideInfo = new Runnable() {
        @Override
        public void run() {
            infoText.setVisibility(TextView.GONE);
        }
    };
    private final Runnable hideBar = new Runnable() {
        @Override
        public void run() {
            infoMode = false;
            liveBar.setVisibility(View.GONE);
        }
    };
    private final Runnable saveTick = new Runnable() {
        @Override
        public void run() {
            saveProgress();
            handler.postDelayed(this, SAVE_EVERY_MS);
        }
    };

    private int index;
    private boolean triedAlt;
    private String playingUrl;
    private int epgToken = 0;
    private boolean finishedPlaying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);
        playerView = findViewById(R.id.playerView);
        infoText = findViewById(R.id.infoText);
        liveBar = findViewById(R.id.liveBar);
        liveTitle = findViewById(R.id.liveTitle);
        liveEpg = findViewById(R.id.liveEpg);
        btnPlay = findViewById(R.id.btnPlay);
        btnFav = findViewById(R.id.btnFav);
        index = getIntent().getIntExtra("index", 0);

        findViewById(R.id.btnPrev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (player != null) play(index - 1);
                showBar();
            }
        });
        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePause();
                scheduleHideBar();
            }
        });
        findViewById(R.id.btnNext).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (player != null) play(index + 1);
                showBar();
            }
        });
        btnFav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFavorite();
                scheduleHideBar();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(IptvClient.USER_AGENT)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(30000)
                .setReadTimeoutMs(30000);
        int bufMs = getSharedPreferences("tvtv", MODE_PRIVATE).getInt("buffer_s", 30) * 1000;
        androidx.media3.exoplayer.DefaultLoadControl load = new androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(bufMs, bufMs, 1500, 4000)
                .setTargetBufferBytes(80 * 1024 * 1024)
                .build();
        player = new ExoPlayer.Builder(this, new androidx.media3.exoplayer.DefaultRenderersFactory(this)
                .setEnableDecoderFallback(true))
                .setLoadControl(load)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .setSeekBackIncrementMs(10000)
                .setSeekForwardIncrementMs(10000)
                .build();
        playerView.setPlayer(player);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);

        Channel first = current();
        boolean live = first == null || first.kind == Channel.LIVE;
        boolean episode = first != null && first.kind == Channel.EPISODE;
        // Live TV gets our own bar (channel, guide, buttons); movies and episodes get the
        // media3 controller bar (seek bar, play/pause, -10 s / +10 s, next / previous episode).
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
                if (c != null && !triedAlt && c.kind == Channel.LIVE && playingUrl != null
                        && c.url.contains("/live/")) {
                    // Xtream servers may only serve one of HLS / MPEG-TS: try the other one.
                    triedAlt = true;
                    String alt = swapExt(playingUrl);
                    if (!alt.equals(playingUrl)) {
                        playingUrl = alt;
                        player.setMediaItem(MediaItem.fromUri(alt));
                        player.prepare();
                        player.setPlayWhenReady(true);
                        return;
                    }
                }
                if (c != null && !triedAlt && c.kind != Channel.LIVE && playingUrl != null) {
                    // Some servers refuse unknown player names for movies: retry once as VLC.
                    triedAlt = true;
                    DefaultHttpDataSource.Factory vlc = new DefaultHttpDataSource.Factory()
                            .setUserAgent("VLC/3.0.18 LibVLC/3.0.18")
                            .setAllowCrossProtocolRedirects(true)
                            .setConnectTimeoutMs(30000)
                            .setReadTimeoutMs(30000);
                    long pos = player.getCurrentPosition();
                    player.setMediaSource(new androidx.media3.exoplayer.source.ProgressiveMediaSource
                            .Factory(vlc).createMediaSource(MediaItem.fromUri(playingUrl)), pos);
                    player.prepare();
                    player.setPlayWhenReady(true);
                    return;
                }
                String detail = error.getErrorCodeName();
                Throwable cause = error.getCause();
                if (cause != null && cause.getMessage() != null) detail += " (" + cause.getMessage() + ")";
                infoText.setText(getString(R.string.playback_error, detail));
                infoText.setVisibility(TextView.VISIBLE);
                handler.removeCallbacks(hideInfo);
            }

            @Override
            public void onMediaItemTransition(MediaItem mediaItem, int reason) {
                Channel c = current();
                if (c != null && c.kind == Channel.EPISODE && player != null) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        Library.remove(c.url); // previous episode finished
                    }
                    index = player.getCurrentMediaItemIndex();
                    Channel now = current();
                    if (now != null) showInfo(now.name);
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) {
                    Channel c = current();
                    if (c != null && c.kind != Channel.LIVE) {
                        finishedPlaying = true;
                        Library.remove(c.url);
                        if (c.kind == Channel.MOVIE) Library.removeFavorite(c);
                    }
                }
            }
        });
        finishedPlaying = false;
        start(index);
        handler.postDelayed(saveTick, SAVE_EVERY_MS);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(hideInfo);
        handler.removeCallbacks(hideBar);
        handler.removeCallbacks(saveTick);
        epgToken++;
        if (player != null) {
            saveProgress();
            player.release();
            player = null;
        }
    }

    private Channel current() {
        List<Channel> list = Session.playlist;
        if (list == null || list.isEmpty() || index < 0 || index >= list.size()) return null;
        return list.get(index);
    }

    // ------------------------------------------------------------- playback

    /** Xtream live URL, honoring the HLS / MPEG-TS choice from Settings. */
    private String liveUrl(Channel c) {
        boolean ts = getSharedPreferences("tvtv", MODE_PRIVATE).getBoolean("live_ts", true);
        if (c.kind == Channel.LIVE && c.url.contains("/live/")) {
            if (ts && c.url.endsWith(".m3u8")) {
                return c.url.substring(0, c.url.length() - 5) + ".ts";
            }
            if (!ts && c.url.endsWith(".ts")) {
                return c.url.substring(0, c.url.length() - 3) + ".m3u8";
            }
        }
        return c.url;
    }

    private static String swapExt(String url) {
        if (url.endsWith(".m3u8")) return url.substring(0, url.length() - 5) + ".ts";
        if (url.endsWith(".ts")) return url.substring(0, url.length() - 3) + ".m3u8";
        return url;
    }

    private static String fmt(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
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
            long pos = Library.getPosition(c.url);
            player.setMediaItems(items, index, pos);
            player.prepare();
            player.setPlayWhenReady(true);
            showInfo(pos > 0 ? c.name + "\n" + getString(R.string.resuming_fmt, fmt(pos)) : c.name);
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
        if (player != null) saveProgress();
        index = ((i % list.size()) + list.size()) % list.size();
        triedAlt = false;
        finishedPlaying = false;
        Channel c = list.get(index);
        playingUrl = liveUrl(c);
        long pos = c.kind == Channel.MOVIE ? Library.getPosition(c.url) : 0;
        if (pos > 0) {
            player.setMediaItem(MediaItem.fromUri(playingUrl), pos);
        } else {
            player.setMediaItem(MediaItem.fromUri(playingUrl));
        }
        player.prepare();
        player.setPlayWhenReady(true);
        String title = (index + 1) + ". " + c.name;
        if (pos > 0) title += "\n" + getString(R.string.resuming_fmt, fmt(pos));
        showInfo(title);
        if (c.kind == Channel.LIVE) {
            loadEpg(c);
            updateBar();
        }
    }

    private void saveProgress() {
        Channel c = current();
        if (player == null || c == null || finishedPlaying) return;
        if (c.kind != Channel.MOVIE && c.kind != Channel.EPISODE) return;
        long dur = player.getDuration();
        if (dur <= 0 || dur == androidx.media3.common.C.TIME_UNSET) return;
        Library.saveProgress(c, player.getCurrentPosition(), dur);
    }

    private void togglePause() {
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
        Channel c = current();
        if (c != null) showInfo(c.name);
    }

    private void toggleFavorite() {
        Channel c = current();
        if (c == null) return;
        boolean added = Library.toggleFavorite(c);
        Toast.makeText(this, added ? R.string.fav_added : R.string.fav_removed, Toast.LENGTH_SHORT).show();
        updateBar();
    }

    // -------------------------------------------------------------- overlays

    private void showInfo(String text) {
        infoText.setText(text);
        infoText.setVisibility(TextView.VISIBLE);
        handler.removeCallbacks(hideInfo);
        handler.postDelayed(hideInfo, 4500);
    }

    private boolean infoMode;

    /** Shows the guide briefly after a channel change, without taking the D-pad. */
    private void showBriefBar() {
        Channel c = current();
        if (c == null) return;
        updateBar();
        infoMode = true;
        liveBar.setVisibility(View.VISIBLE);
        loadEpg(c);
        handler.removeCallbacks(hideBar);
        handler.postDelayed(hideBar, 4000);
    }

    private boolean barVisible() {
        return liveBar.getVisibility() == View.VISIBLE && !infoMode;
    }

    private void updateBar() {
        Channel c = current();
        if (c == null) return;
        liveTitle.setText((index + 1) + ". " + c.name);
        btnFav.setText((Library.isFavorite(c) ? "★ " : "☆ ") + getString(R.string.fav_button));
    }

    private void showBar() {
        Channel c = current();
        if (c == null) return;
        updateBar();
        infoMode = false;
        liveBar.setVisibility(View.VISIBLE);
        if (!liveBar.hasFocus()) btnPlay.requestFocus();
        loadEpg(c);
        scheduleHideBar();
    }

    private void scheduleHideBar() {
        handler.removeCallbacks(hideBar);
        handler.postDelayed(hideBar, BAR_TIMEOUT_MS);
    }

    private void hideBarNow() {
        handler.removeCallbacks(hideBar);
        liveBar.setVisibility(View.GONE);
    }

    /** Fills the bar's guide: now, next and the following programs (Xtream only). */
    private void loadEpg(final Channel c) {
        if (c.streamId == null || Session.m3u) {
            liveEpg.setText(Session.m3u ? R.string.epg_xtream_only : R.string.no_epg);
            return;
        }
        liveEpg.setText(R.string.epg_loading);
        final int token = ++epgToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text;
                String shortText = null;
                try {
                    List<EpgItem> items = IptvClient.loadEpg(
                            Session.server, Session.user, Session.pass, c.streamId, 6);
                    text = EpgItem.guide(PlayerActivity.this, items);
                    shortText = EpgItem.nowNext(PlayerActivity.this, items);
                } catch (Exception e) {
                    text = getString(R.string.no_epg);
                }
                final String full = text;
                final String brief = shortText;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (token != epgToken || player == null) return;
                        liveEpg.setText(full);
                        if (brief != null && !barVisible()) {
                            showInfo((index + 1) + ". " + c.name + "\n" + brief);
                        }
                    }
                });
            }
        }).start();
    }

    // ----------------------------------------------------------------- input

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        Channel c = current();
        boolean live = c == null || c.kind == Channel.LIVE;
        if (event.getAction() == KeyEvent.ACTION_DOWN && live && barVisible()) {
            scheduleHideBar();
        }
        if (!live && player != null && event.getKeyCode() != KeyEvent.KEYCODE_BACK
                && event.getKeyCode() != KeyEvent.KEYCODE_MENU) {
            // Movies and episodes: the remote drives the on-screen controller (any D-pad key
            // shows it; Down also shows it, then the seek bar and buttons take focus).
            if (playerView.dispatchKeyEvent(event)) return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        Channel c = current();
        boolean live = c == null || c.kind == Channel.LIVE;
        if (live && event.getAction() == MotionEvent.ACTION_UP) {
            if (barVisible()) {
                hideBarNow();
            } else {
                showBar();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (barVisible()) {
            hideBarNow();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (player == null) return super.onKeyDown(keyCode, event);
        Channel c = current();
        boolean live = c == null || c.kind == Channel.LIVE;

        if (keyCode == KeyEvent.KEYCODE_MENU && live) {
            showBar();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            toggleFavorite();
            return true;
        }
        if (!live) {
            if (c != null && c.kind == Channel.MOVIE) {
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
        if (barVisible()) {
            // The bar owns the D-pad (focus moves between its buttons).
            return super.onKeyDown(keyCode, event);
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                play(index + 1);
                showBriefBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                play(index - 1);
                showBriefBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                play(index + 1);
                showBriefBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                play(index - 1);
                showBriefBar();
                return true;
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_INFO:
                showBar();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                togglePause();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }
}
