"""Video screen built on libVLC, with the live bar (guide) and the movie / episode controls."""
import os
import sys
import threading
import time

import vlc
from PySide6.QtCore import QEvent, Qt, QTimer
from PySide6.QtWidgets import QFrame, QHBoxLayout, QLabel, QPushButton, QSlider, QVBoxLayout, QWidget

from . import core
from .core import EPISODE, LIVE, MOVIE

SAVE_EVERY = 10


def clock(ms):
    s = max(0, ms) // 1000
    h, m, s = s // 3600, s % 3600 // 60, s % 60
    return "%d:%02d:%02d" % (h, m, s) if h else "%d:%02d" % (m, s)


def guide_text(tr, items, limit=6):
    if not items:
        return tr("no_epg")
    lines = []
    for i, (title, start, end) in enumerate(items[:limit]):
        when = "%s-%s" % (time.strftime("%H:%M", time.localtime(start)), time.strftime("%H:%M", time.localtime(end)))
        lines.append(("%s  " % tr("now") if i == 0 else "      ") + when + "  " + title)
    return "\n".join(lines)


class Player(QWidget):
    def __init__(self, app):
        super().__init__()
        self.app = app
        self.playlist, self.index = [], 0
        self.playing_url = None
        self.tried_alt = self.finished = False
        self.resume_ms = 0
        self.last_save = 0
        self.epg_token = 0
        self.setFocusPolicy(Qt.StrongFocus)

        args = ["--no-video-title-show", "--quiet", "--http-reconnect", "--no-snapshot-preview"]
        args += os.environ.get("TVTV_VLC_ARGS", "").split()
        self.vlc = vlc.Instance(args)
        self.media = self.vlc.media_player_new()

        root = QVBoxLayout(self)
        root.setContentsMargins(0, 0, 0, 0)
        root.setSpacing(0)
        self.info = QLabel(wordWrap=True)
        self.info.setStyleSheet("padding: 6px 12px; font-size: 17px;")
        root.addWidget(self.info)
        self.video = QFrame()
        self.video.setStyleSheet("background: black;")
        self.video.setAttribute(Qt.WA_NativeWindow)
        self.video.setAttribute(Qt.WA_DontCreateNativeAncestors)
        self.video.installEventFilter(self)
        root.addWidget(self.video, 1)

        self.live_bar = QWidget()
        bar = QVBoxLayout(self.live_bar)
        self.live_title = QLabel()
        self.live_title.setStyleSheet("font-size: 19px; font-weight: bold;")
        self.live_epg = QLabel()
        bar.addWidget(self.live_title)
        bar.addWidget(self.live_epg)
        row = QHBoxLayout()
        self.btn_prev = self._button(row, lambda: self.zap(-1))
        self.btn_play = self._button(row, self.toggle_pause)
        self.btn_next = self._button(row, lambda: self.zap(1))
        self.btn_fav = self._button(row, self.toggle_favorite)
        self.btn_full = self._button(row, app.toggle_fullscreen)
        self.btn_back = self._button(row, self.leave)
        row.addStretch()
        self.seek = QSlider(Qt.Horizontal)
        self.seek.setRange(0, 1000)
        self.seek.sliderReleased.connect(lambda: self.media.set_position(self.seek.value() / 1000))
        self.seek.setFocusPolicy(Qt.NoFocus)
        self.time = QLabel()
        seek_row = QHBoxLayout()
        seek_row.addWidget(self.seek, 1)
        seek_row.addWidget(self.time)
        self.seek_box = QWidget()
        self.seek_box.setLayout(seek_row)
        bar.addWidget(self.seek_box)
        bar.addLayout(row)
        self.volume = QSlider(Qt.Horizontal)
        self.volume.setRange(0, 100)
        self.volume.setFixedWidth(140)
        self.volume.setFocusPolicy(Qt.NoFocus)
        self.volume.setValue(app.settings["volume"])
        self.volume.valueChanged.connect(self.set_volume)
        self.volume_label = QLabel()
        row.addWidget(self.volume_label)
        row.addWidget(self.volume)
        root.addWidget(self.live_bar)

        self.tick = QTimer(self, interval=500)
        self.tick.timeout.connect(self._tick)
        self.hide_info = QTimer(self, singleShot=True, interval=4500)
        self.hide_info.timeout.connect(self.info.hide)
        self.hide_bar = QTimer(self, singleShot=True, interval=8000)
        self.hide_bar.timeout.connect(self.live_bar.hide)

    def _button(self, row, action):
        b = QPushButton()
        b.setFocusPolicy(Qt.NoFocus)
        b.clicked.connect(lambda: (action(), self.setFocus()))
        row.addWidget(b)
        return b

    # -------------------------------------------------------------- playback

    def current(self):
        return self.playlist[self.index] if 0 <= self.index < len(self.playlist) else None

    def open(self, playlist, index):
        tr = self.app.tr
        self.playlist, self.index = list(playlist), index
        for button, text in ((self.btn_prev, "⏮ " + tr("prev_channel")), (self.btn_play, "⏯ " + tr("play_pause")),
                             (self.btn_next, tr("next_channel") + " ⏭"), (self.btn_full, "⛶ " + tr("fullscreen")),
                             (self.btn_back, "✕ " + tr("back"))):
            button.setText(text)
        self.volume_label.setText("🔊 " + tr("volume"))
        self.tick.start()
        self.play(index)
        self.show_bar()
        self.setFocus()

    def _attach(self):
        handle = int(self.video.winId())
        if sys.platform == "win32":
            self.media.set_hwnd(handle)
        elif sys.platform == "darwin":
            self.media.set_nsobject(handle)
        else:
            self.media.set_xwindow(handle)
        self.media.video_set_mouse_input(False)
        self.media.video_set_key_input(False)

    def live_url(self, c):
        url = c.url
        if c.kind == LIVE and "/live/" in url:
            ts = self.app.settings["live_ts"]
            if ts and url.endswith(".m3u8"):
                return url[:-5] + ".ts"
            if not ts and url.endswith(".ts"):
                return url[:-3] + ".m3u8"
        return url

    def _start(self, url, position_ms=0):
        self._discard()
        media = self.vlc.media_new(url)
        seconds = self.app.settings["buffer_s"]
        media.add_option(":http-user-agent=" + core.USER_AGENT)
        media.add_option(":network-caching=1500")
        # Start fast (1.5 s) and keep reading ahead: about 1 MB per second of the chosen buffer.
        media.add_option(":prefetch-buffer-size=%d" % (seconds * 1024))
        if position_ms:
            media.add_option(":start-time=%.1f" % (position_ms / 1000))
        self.media.set_media(media)
        self.media.play()
        self.media.audio_set_mute(False)
        self.media.audio_set_volume(self.volume.value())

    def _discard(self):
        """Replaces the VLC player. Stopping one in place on the UI thread can deadlock on macOS."""
        old = self.media
        old.audio_set_mute(True)
        self.media = self.vlc.media_player_new()
        self._attach()

        def close():
            old.stop()
            old.release()
        threading.Thread(target=close, daemon=True).start()

    def play(self, index):
        if not self.playlist:
            return
        self.save_progress()
        self.index = index % len(self.playlist)
        self.tried_alt = self.finished = False
        c = self.current()
        self.playing_url = self.live_url(c)
        self.resume_ms = self.app.library.position(c.url) if c.kind in (MOVIE, EPISODE) else 0
        self._start(self.playing_url, self.resume_ms)
        title = c.name if c.kind == EPISODE else "%d. %s" % (self.index + 1, c.name)
        if self.resume_ms:
            title += "\n" + self.app.tr("resuming_fmt", clock(self.resume_ms))
        self.show_info(title)
        self.live_title.setText("%d. %s" % (self.index + 1, c.name))
        self.seek_box.setVisible(c.kind != LIVE)
        self.live_epg.setVisible(c.kind == LIVE)
        self.update_favorite()
        if c.kind == LIVE:
            self.load_epg(c)

    def zap(self, step):
        self.play(self.index + step)
        self.show_bar(4000)

    def toggle_pause(self):
        self.media.pause()
        self.show_bar()

    def set_volume(self, value):
        self.media.audio_set_volume(value)
        self.app.settings.set(volume=value)

    def save_progress(self):
        c = self.current()
        if not c or self.finished or c.kind not in (MOVIE, EPISODE):
            return
        duration = self.media.get_length()
        if duration > 0:
            self.app.library.save_progress(c, self.media.get_time(), duration)

    def _tick(self):
        c = self.current()
        if not c:
            return
        state = self.media.get_state()
        if state == vlc.State.Error or (state == vlc.State.Ended and c.kind == LIVE):
            self.on_error()
        elif state == vlc.State.Ended:
            self.on_finished()
        elif state == vlc.State.Playing and c.kind != LIVE:
            length, now = self.media.get_length(), self.media.get_time()
            if length > 0 and not self.seek.isSliderDown():
                self.seek.setValue(int(1000 * now / length))
                self.time.setText("%s / %s" % (clock(now), clock(length)))
            if time.time() - self.last_save > SAVE_EVERY:
                self.last_save = time.time()
                self.save_progress()

    def on_error(self):
        c = self.current()
        if c.kind == LIVE and not self.tried_alt and "/live/" in c.url:
            # Xtream servers may only serve one of HLS / MPEG-TS: try the other one.
            self.tried_alt = True
            url = self.playing_url
            self.playing_url = url[:-5] + ".ts" if url.endswith(".m3u8") else url[:-3] + ".m3u8"
            self._start(self.playing_url)
            return
        if not self.finished:
            self.finished = True
            self._discard()
            self.info.setText(self.app.tr("playback_error", c.name))
            self.info.show()
            self.hide_info.stop()

    def on_finished(self):
        if self.finished:
            return
        self.finished = True
        c = self.current()
        self.app.library.remove(c.url)
        if c.kind == MOVIE:
            self.app.library.remove_favorite(c)
            self.update_favorite()
        elif c.kind == EPISODE and self.index + 1 < len(self.playlist):
            self.play(self.index + 1)

    def stop(self):
        self.save_progress()
        self.finished = True
        self.epg_token += 1
        self.tick.stop()
        self._discard()

    def leave(self):
        self.stop()
        self.app.back()

    # -------------------------------------------------------------- overlays

    def show_info(self, text):
        self.info.setText(text)
        self.info.show()
        self.hide_info.start()

    def show_bar(self, timeout=8000):
        self.live_bar.show()
        self.hide_bar.start(timeout)

    def update_favorite(self):
        c = self.current()
        if c:
            self.btn_fav.setText(("★ " if self.app.library.is_favorite(c) else "☆ ") + self.app.tr("fav_button"))

    def toggle_favorite(self):
        added = self.app.library.toggle_favorite(self.current())
        self.show_info(self.app.tr("fav_added" if added else "fav_removed"))
        self.update_favorite()

    def load_epg(self, c):
        api = self.app.api
        if not api or not c.stream_id:
            self.live_epg.setText(self.app.tr("epg_xtream_only" if not api else "no_epg"))
            return
        self.epg_token += 1
        token = self.epg_token
        self.live_epg.setText(self.app.tr("epg_loading"))

        def done(items, error):
            if token == self.epg_token:
                self.live_epg.setText(guide_text(self.app.tr, items, 4))
        self.app.bridge.run(lambda: api.epg(c.stream_id), done)

    # ----------------------------------------------------------------- input

    def eventFilter(self, obj, event):
        if event.type() == QEvent.MouseButtonDblClick:
            self.app.toggle_fullscreen()
            return True
        if event.type() == QEvent.MouseButtonPress:
            if self.live_bar.isVisible():
                self.live_bar.hide()
            else:
                self.show_bar()
            self.setFocus()
            return True
        return False

    def keyPressEvent(self, event):
        c, key = self.current(), event.key()
        live = not c or c.kind == LIVE
        if key in (Qt.Key_Escape, Qt.Key_Backspace):
            if self.app.isFullScreen():
                self.app.toggle_fullscreen()
            else:
                self.leave()
        elif key in (Qt.Key_Space, Qt.Key_Return, Qt.Key_Enter, Qt.Key_MediaPlay, Qt.Key_MediaTogglePlayPause):
            self.toggle_pause()
        elif key == Qt.Key_F11:
            self.app.toggle_fullscreen()
        elif key in (Qt.Key_F, Qt.Key_Menu):
            self.toggle_favorite()
            self.show_bar()
        elif key in (Qt.Key_I,):
            self.show_bar()
        elif live and key in (Qt.Key_Up, Qt.Key_Right, Qt.Key_PageUp, Qt.Key_MediaNext):
            self.zap(1)
        elif live and key in (Qt.Key_Down, Qt.Key_Left, Qt.Key_PageDown, Qt.Key_MediaPrevious):
            self.zap(-1)
        elif not live and key in (Qt.Key_Left, Qt.Key_Right):
            self.media.set_time(max(0, self.media.get_time() + (10000 if key == Qt.Key_Right else -10000)))
            self.show_bar()
        elif not live and key in (Qt.Key_PageUp, Qt.Key_MediaNext):
            self.zap(1)
        elif not live and key in (Qt.Key_PageDown, Qt.Key_MediaPrevious):
            self.zap(-1)
        elif not live and key in (Qt.Key_Up, Qt.Key_Down):
            self.show_bar()
        else:
            super().keyPressEvent(event)
