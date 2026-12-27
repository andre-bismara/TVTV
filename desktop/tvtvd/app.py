"""Main window and screens: login, home, episodes, search, EPG, settings and player."""
import time

from PySide6.QtCore import Qt, QTimer
from PySide6.QtGui import QIcon, QKeySequence, QPixmap, QShortcut
from PySide6.QtWidgets import (QComboBox, QHBoxLayout, QLabel, QLineEdit, QMainWindow, QMessageBox,
                               QPushButton, QStackedWidget, QVBoxLayout, QWidget, QApplication)

from . import core
from .core import EPISODE, LIVE, MOVIE, SERIES
from .player import Player, guide_text
from .widgets import Bridge, ChannelList, Posters

SECTIONS = ["live_tv", "movies", "series", "favorites", "continue_watching"]
S_LIVE, S_MOVIES, S_SERIES, S_FAV, S_CONTINUE = range(5)
SORTS = {1: "sort_az", 2: "sort_za", 3: "sort_newest", 4: "sort_oldest"}
MAX_RESULTS = 400


def asset(*parts):
    import os
    return os.path.join(core.resource_dir(), *parts)


def button(text, action, row=None, checkable=False):
    b = QPushButton(text)
    b.setCheckable(checkable)
    b.setAutoDefault(True)
    b.clicked.connect(lambda _=False: action())
    if row is not None:
        row.addWidget(b)
    return b


class Screen(QWidget):
    def __init__(self, app):
        super().__init__()
        self.app = app

    def keyPressEvent(self, event):
        if event.key() == Qt.Key_Escape:
            self.app.back()
        else:
            super().keyPressEvent(event)

    def header(self, layout, title):
        row = QHBoxLayout()
        button("← " + self.app.tr("back"), self.app.back, row)
        label = QLabel(title)
        label.setStyleSheet("font-size: 22px; font-weight: bold;")
        row.addWidget(label, 1)
        layout.addLayout(row)
        return row


class Login(Screen):
    def __init__(self, app, error=None):
        super().__init__(app)
        tr, s = app.tr, app.settings
        self.m3u = s["m3u"]
        outer = QHBoxLayout(self)
        box = QVBoxLayout()
        outer.addStretch(1)
        outer.addLayout(box, 2)
        outer.addStretch(1)
        box.addStretch()
        logo = QLabel(alignment=Qt.AlignCenter)
        logo.setPixmap(QPixmap(asset("drawable-nodpi", "splash_logo.png")).scaledToHeight(150, Qt.SmoothTransformation))
        box.addWidget(logo)
        self.mode = button("", self.switch_mode)
        self.server = QLineEdit(s["server"])
        self.user = QLineEdit(s["user"])
        self.user.setPlaceholderText(tr("hint_user"))
        self.password = QLineEdit(s["pass"], echoMode=QLineEdit.Password)
        self.password.setPlaceholderText(tr("hint_pass"))
        pass_row = QWidget()
        row = QHBoxLayout(pass_row)
        row.setContentsMargins(0, 0, 0, 0)
        row.addWidget(self.password, 1)
        button("👁", self.toggle_password, row)
        self.pass_row = pass_row
        self.ok = button(tr("login"), self.login)
        self.status = QLabel(tr("error_fmt", error) if error else "", wordWrap=True, objectName="status")
        for w in (self.mode, self.server, self.user, pass_row, self.ok, self.status,
                  button(tr("settings"), lambda: app.push(Settings(app)))):
            box.addWidget(w)
        box.addStretch()
        for field in (self.server, self.user, self.password):
            field.returnPressed.connect(self.login)
        self.apply_mode()

    def toggle_password(self):
        hidden = self.password.echoMode() == QLineEdit.Password
        self.password.setEchoMode(QLineEdit.Normal if hidden else QLineEdit.Password)

    def switch_mode(self):
        self.m3u = not self.m3u
        self.apply_mode()

    def apply_mode(self):
        tr = self.app.tr
        self.mode.setText(tr("mode_m3u" if self.m3u else "mode_xtream"))
        self.server.setPlaceholderText(tr("hint_m3u" if self.m3u else "hint_server"))
        self.user.setVisible(not self.m3u)
        self.pass_row.setVisible(not self.m3u)

    def login(self):
        app, m3u = self.app, self.m3u
        server, user, password = self.server.text().strip(), self.user.text().strip(), self.password.text()
        if not server or (not m3u and not (user and password)):
            self.status.setText(app.tr("fill_all"))
            return
        if not self.ok.isEnabled():
            return
        self.ok.setEnabled(False)
        self.status.setText(app.tr("loading"))

        def work():
            if m3u:
                return core.load_m3u(server)
            api = core.Xtream(server, user, password)
            api.auth()
            return api.live(), None, None

        def done(result, error):
            self.ok.setEnabled(True)
            if error:
                self.status.setText(app.tr("error_fmt", error))
                return
            app.settings.set(signed_in=True, m3u=m3u, server=server, user=user, **{"pass": password})
            core.cache_clear()
            app.sign_in()
            app.store_lists(*result)
            app.show_home()
        app.bridge.run(work, done)


class Home(Screen):
    def __init__(self, app):
        super().__init__(app)
        tr = app.tr
        self.section, self.group, self.categories, self.visible = S_LIVE, None, [], []
        self.epg_token = 0
        root = QVBoxLayout(self)
        top = QHBoxLayout()
        root.addLayout(top)
        self.tabs = []
        for i, key in enumerate(SECTIONS):
            self.tabs.append(button(tr(key), lambda i=i: self.select(i), top, True))
            if i == S_LIVE:
                button(tr("epg"), lambda: app.push(Guide(app)), top)
        top.addStretch()
        self.search = QLineEdit(placeholderText=tr("search"))
        self.search.textChanged.connect(lambda _: self.refresh())
        self.search.setMaximumWidth(220)
        top.addWidget(self.search)
        button("🔍", lambda: app.push(Search(app)), top).setToolTip(tr("search_hint_all"))
        self.sort = button("", self.next_sort, top)
        button(tr("settings"), lambda: app.push(Settings(app)), top)
        button(tr("logout"), app.logout, top)

        body = QHBoxLayout()
        root.addLayout(body, 1)
        self.cats = ChannelList(app.colors)
        self.cats.setFixedWidth(300)
        self.list = ChannelList(app.colors, app.posters)
        body.addWidget(self.cats)
        body.addWidget(self.list, 1)
        self.status = QLabel(wordWrap=True, objectName="status")
        root.addWidget(self.status)
        hint = QLabel(tr("fav_hint"))
        hint.setStyleSheet("font-size: 12px;")
        root.addWidget(hint)

        self.cats.opened.connect(self.choose_category)
        self.cats.go_right.connect(lambda: self.list.focus_list())
        self.list.go_left.connect(lambda: self.cats.focus_list(max(0, self.cats.marked)))
        self.list.opened.connect(lambda row: app.open_item(self.visible, row, self.section == S_CONTINUE))
        self.list.favorite.connect(self.toggle_favorite)
        self.list.highlighted.connect(self.preview_epg)
        self.epg_timer = QTimer(self, singleShot=True, interval=400)
        self.epg_timer.timeout.connect(self.load_epg)
        self.select(S_LIVE)
        QTimer.singleShot(0, lambda: self.cats.focus_list(0))

    def source(self):
        a = self.app
        return [a.live, a.movies, a.series, a.library.favs, None][self.section] \
            if self.section != S_CONTINUE else a.library.history_channels()

    def select(self, section):
        self.section, self.group = section, None
        for i, t in enumerate(self.tabs):
            t.setChecked(i == section)
        self.list.set_grid(section in (S_MOVIES, S_SERIES))
        if self.source() is None:
            self.status.setText(self.app.tr("loading"))
            self.list.set_items([])
            self.cats.set_items([])

            def done(result, error):
                if error:
                    if self.section == section:
                        self.status.setText(self.app.tr("error_fmt", error))
                elif self.section == section:
                    self.select(section)
            self.app.load_vod(section == S_MOVIES, done)
            return
        self.rebuild()

    def rebuild(self):
        src = self.source() or []
        counts = {}
        for c in src:
            counts[c.group] = counts.get(c.group, 0) + 1
        self.categories = [None] + list(counts)
        if self.group not in counts:
            self.group = None
        self.cats.marked = self.categories.index(self.group)
        self.cats.set_items(["%s (%d)" % (self.app.tr("all"), len(src))] +
                            ["%s (%d)" % (g, n) for g, n in counts.items()])
        self.refresh()

    def choose_category(self, row):
        self.group = self.categories[row]
        self.cats.marked = row
        self.cats.viewport().update()
        self.refresh()

    def refresh(self):
        query = self.search.text().strip().lower()
        self.visible = self.app.sorted(c for c in (self.source() or [])
                                       if (self.group is None or c.group == self.group)
                                       and query in c.name.lower())
        self.list.set_items(self.visible)
        self.sort.setText(self.app.sort_label())
        if not self.visible and self.section in (S_FAV, S_CONTINUE):
            self.status.setText(self.app.tr("empty_list"))
        else:
            self.status.setText(self.app.tr("items_count", len(self.visible)))

    def reload(self):
        row = self.list.current_row()
        if self.section in (S_FAV, S_CONTINUE):
            self.rebuild()
        elif self.source() is None:
            self.select(self.section)
        else:
            self.rebuild()
        if 0 <= row < len(self.visible):
            self.list.setCurrentIndex(self.list.model_.index(row))

    def next_sort(self):
        self.app.next_sort()
        self.refresh()

    def toggle_favorite(self, row):
        added = self.app.library.toggle_favorite(self.visible[row])
        if self.section == S_FAV:
            self.rebuild()
        self.status.setText(self.app.tr("fav_added" if added else "fav_removed"))

    def preview_epg(self, row):
        self.epg_timer.start()

    def load_epg(self):
        row = self.list.current_row()
        api = self.app.api
        if not api or not 0 <= row < len(self.visible):
            return
        c = self.visible[row]
        if c.kind != LIVE or not c.stream_id:
            return
        self.epg_token += 1
        token = self.epg_token

        def done(items, error):
            if token == self.epg_token and items is not None:
                self.status.setText(c.name + "\n" + guide_text(self.app.tr, items, 2))
        self.app.bridge.run(lambda: api.epg(c.stream_id, 2), done)


class Episodes(Screen):
    def __init__(self, app, series_id, name, icon=None, resume_url=None):
        super().__init__(app)
        self.all, self.episodes, self.seasons, self.buttons = [], [], [], []
        root = QVBoxLayout(self)
        self.header(root, name)
        top = QHBoxLayout()
        root.addLayout(top)
        self.poster = QLabel()
        self.poster.setFixedSize(150, 225)
        self.poster.setVisible(bool(icon))
        self.icon = icon
        app.posters.ready.connect(self.show_poster)
        self.show_poster()
        top.addWidget(self.poster, 0, Qt.AlignTop)
        right = QVBoxLayout()
        top.addLayout(right, 1)
        self.season_row = QHBoxLayout()
        right.addLayout(self.season_row)
        self.list = ChannelList(app.colors)
        right.addWidget(self.list, 1)
        root.setStretchFactor(top, 1)
        self.status = QLabel(app.tr("loading_episodes"), objectName="status")
        root.addWidget(self.status)
        self.list.opened.connect(self.play)
        self.list.favorite.connect(self.toggle_favorite)
        api = app.api

        def done(items, error):
            if error or not items:
                self.status.setText(app.tr("error_fmt", error) if error else app.tr("no_episodes"))
                return
            self.all = items
            self.status.setText(app.tr("items_count", len(items)))
            resume = next((e for e in items if e.url == resume_url), None)
            self.build(resume.season if resume else None)
            if resume:
                row = self.episodes.index(resume)
                self.list.focus_list(row)
                self.play(row)
            else:
                self.list.focus_list(0)
        app.bridge.run(lambda: api.episodes(series_id, name), done)

    def show_poster(self):
        pix = self.app.posters.get(self.icon)
        if pix:
            self.poster.setPixmap(pix)

    def build(self, season=None):
        self.seasons = sorted({e.season for e in self.all})
        if len(self.seasons) > 1:
            tr = self.app.tr
            for i, n in enumerate(self.seasons):
                text = tr("season_n", n) if n > 0 else tr("season_unknown")
                self.buttons.append(button(text, lambda i=i: self.show_season(i), self.season_row, True))
            self.season_row.addStretch()
        self.show_season(self.seasons.index(season) if season in self.seasons else 0)

    def show_season(self, index):
        for i, b in enumerate(self.buttons):
            b.setChecked(i == index)
        self.episodes = [e for e in self.all if e.season == self.seasons[index]]
        self.list.set_items(self.episodes)

    def play(self, row):
        # The playlist is the whole series, so playback continues into the next season.
        self.app.play(self.all, self.all.index(self.episodes[row]))

    def toggle_favorite(self, row):
        added = self.app.library.toggle_favorite(self.episodes[row])
        self.status.setText(self.app.tr("fav_added" if added else "fav_removed"))


class Search(Screen):
    def __init__(self, app):
        super().__init__(app)
        tr = app.tr
        self.results = []
        self.loading = False
        root = QVBoxLayout(self)
        row = self.header(root, tr("search"))
        self.sort = button(app.sort_label(), self.next_sort, row)
        self.field = QLineEdit(placeholderText=tr("search_hint_all"))
        self.field.textChanged.connect(lambda _: self.run())
        root.addWidget(self.field)
        self.list = ChannelList(app.colors)
        root.addWidget(self.list, 1)
        self.status = QLabel(objectName="status")
        root.addWidget(self.status)
        self.list.opened.connect(lambda i: app.open_item(self.results, i, False))
        self.list.favorite.connect(self.toggle_favorite)
        self.field.returnPressed.connect(lambda: self.list.focus_list(0))
        if app.api and (app.movies is None or app.series is None):
            self.loading = True

            def movies_done(result, error):
                app.load_vod(False, series_done)

            def series_done(result, error):
                self.loading = False
                self.run()
            app.load_vod(True, movies_done)
        self.run()
        QTimer.singleShot(0, self.field.setFocus)

    def run(self):
        tr, q = self.app.tr, self.field.text().strip().lower()
        found = []
        if len(q) >= 2:
            for items, tag in ((self.app.live, "tag_live"), (self.app.movies, "tag_movie"),
                               (self.app.series, "tag_series")):
                for c in items or []:
                    if len(found) >= MAX_RESULTS:
                        break
                    if q in c.name.lower():
                        found.append(core.Channel(**{**c.__dict__, "suffix": "  [%s]" % tr(tag)}))
        self.results = self.app.sorted(found)
        self.list.set_items(self.results)
        if len(q) < 2:
            self.status.setText(tr("search_loading" if self.loading else "search_min"))
        else:
            text = tr("items_count", len(self.results))
            self.status.setText(text + ("  -  " + tr("search_loading") if self.loading else ""))

    def next_sort(self):
        self.app.next_sort()
        self.sort.setText(self.app.sort_label())
        self.run()

    def toggle_favorite(self, row):
        added = self.app.library.toggle_favorite(self.results[row])
        self.status.setText(self.app.tr("fav_added" if added else "fav_removed"))


class Guide(Screen):
    """EPG screen: live channels with the upcoming programs of the highlighted one."""

    def __init__(self, app):
        super().__init__(app)
        self.channels = list(app.live or [])
        self.token = 0
        root = QVBoxLayout(self)
        self.header(root, app.tr("epg"))
        self.status = QLabel(wordWrap=True, objectName="status")
        self.status.setMinimumHeight(150)
        self.status.setAlignment(Qt.AlignTop)
        root.addWidget(self.status)
        self.list = ChannelList(app.colors)
        root.addWidget(self.list, 1)
        self.list.set_items(self.channels)
        self.timer = QTimer(self, singleShot=True, interval=300)
        self.timer.timeout.connect(self.load)
        self.list.highlighted.connect(lambda _: self.timer.start())
        self.list.opened.connect(lambda row: app.play(self.channels, row))
        if not self.channels:
            self.status.setText(app.tr("no_epg"))
        QTimer.singleShot(0, lambda: self.list.focus_list(0))

    def load(self):
        row = self.list.current_row()
        if not 0 <= row < len(self.channels):
            return
        c, api = self.channels[row], self.app.api
        if not api or not c.stream_id:
            self.status.setText(c.name + "\n" + self.app.tr("no_epg"))
            return
        self.token += 1
        token = self.token
        self.status.setText(c.name)

        def done(items, error):
            if token == self.token:
                self.status.setText(c.name + "\n" + guide_text(self.app.tr, items))
        self.app.bridge.run(lambda: api.epg(c.stream_id), done)


class Settings(Screen):
    def __init__(self, app):
        super().__init__(app)
        tr, s = app.tr, app.settings
        root = QVBoxLayout(self)
        self.header(root, tr("settings_title"))
        language = QComboBox()
        language.addItems([name for _, name, _ in core.LANGS])
        language.setCurrentIndex([c for c, _, _ in core.LANGS].index(app.tr.lang))
        language.activated.connect(lambda i: app.apply_look(lang=core.LANGS[i][0]))
        theme = QComboBox()
        theme.addItems([tr(key) for _, key in core.THEMES])
        theme.setCurrentIndex(s["theme"])
        theme.activated.connect(lambda i: app.apply_look(theme=i))
        for label, widget in ((tr("language"), language), (tr("theme_title"), theme)):
            row = QHBoxLayout()
            text = QLabel(label)
            text.setFixedWidth(160)
            row.addWidget(text)
            row.addWidget(widget, 1)
            root.addLayout(row)
        self.format = button("", self.toggle_format)
        self.buffer = button("", self.next_buffer)
        self.sort = button("", self.next_sort)
        self.status = QLabel(objectName="status")
        for w in (self.format, self.buffer, self.sort,
                  button(tr("refresh_lists"), self.refresh_lists),
                  button(tr("clear_history"), self.clear_history),
                  button(tr("clear_favorites"), self.clear_favorites),
                  self.status, QLabel(tr("version_fmt", core.VERSION))):
            root.addWidget(w)
        root.addStretch()
        self.labels()

    def labels(self):
        tr, s = self.app.tr, self.app.settings
        self.format.setText(tr("live_format_fmt", "MPEG-TS" if s["live_ts"] else "HLS (m3u8)"))
        self.buffer.setText(tr("buffer_fmt", s["buffer_s"]))
        self.sort.setText(self.app.sort_label())

    def toggle_format(self):
        self.app.settings.set(live_ts=not self.app.settings["live_ts"])
        self.labels()

    def next_buffer(self):
        now = self.app.settings["buffer_s"]
        self.app.settings.set(buffer_s=next((v for v in (15, 30, 45, 60) if v > now), 15))
        self.labels()

    def next_sort(self):
        self.app.next_sort()
        self.labels()

    def clear_history(self):
        self.app.library.history = []
        self.app.library.save()
        self.status.setText(self.app.tr("clear_history"))

    def clear_favorites(self):
        self.app.library.favs = []
        self.app.library.save()
        self.status.setText(self.app.tr("clear_favorites"))

    def refresh_lists(self):
        if not self.app.signed_in:
            return
        self.status.setText(self.app.tr("refresh_started"))
        self.app.refresh_lists(lambda ok: self.status.setText(self.app.tr("refresh_done" if ok else "refresh_failed")))


class App(QMainWindow):
    def __init__(self):
        super().__init__()
        self.settings = core.Settings()
        self.library = core.Library()
        self.bridge = Bridge()
        self.posters = Posters(self.bridge)
        self.sort_mode = 1  # every launch starts A to Z
        self.signed_in = False
        self.api = None
        self.live = self.movies = self.series = None
        self.colors = {}
        self.tr = None
        self.setWindowTitle("TVTV")
        self.setWindowIcon(QIcon(asset("mipmap-xxxhdpi", "ic_launcher.png")))
        self.resize(1200, 760)
        self.stack = QStackedWidget()
        self.setCentralWidget(self.stack)
        self.player = None
        self.apply_look(initial=True)
        self.player = Player(self)
        self.stack.addWidget(self.player)
        QShortcut(QKeySequence(Qt.Key_F11), self, self.toggle_fullscreen)
        self.start()

    # ------------------------------------------------------------------ look

    def apply_look(self, lang=None, theme=None, initial=False):
        if lang:
            self.settings.set(lang=lang)
        if theme is not None:
            self.settings.set(theme=theme)
        self.tr = core.Strings(self.settings["lang"])
        self.colors.clear()
        self.colors.update(core.theme_colors(self.settings["theme"]))
        c = self.colors
        QApplication.instance().setStyleSheet(
            "QWidget {{ background: {colorBackground}; color: {text}; font-size: 15px; }}"
            "QPushButton, QComboBox {{ background: {colorButtonNormal}; border: 3px solid transparent;"
            " border-radius: 4px; padding: 6px 12px; }}"
            "QPushButton:checked {{ background: {colorAccent}; color: {on}; font-weight: bold;"
            " border-color: {text}; }}"
            "QPushButton:focus, QComboBox:focus {{ background: {selFocused}; color: {onfocus};"
            " border-color: {text}; }}"
            "QPushButton:pressed {{ background: {selPressed}; }}"
            "QLineEdit {{ background: {colorButtonNormal}; border: 2px solid transparent; border-radius: 6px;"
            " padding: 8px; }}"
            "QLineEdit:focus {{ border-color: {colorAccent}; }}"
            "QListView {{ border: none; outline: none; }}"
            "QLabel#status {{ color: {statusColor}; }}"
            .format(on=core.contrast_on(c["colorAccent"]), onfocus=core.contrast_on(c["selFocused"]), **c))
        if not initial:
            # Rebuild the screens so every text picks up the new language.
            while self.stack.count() > 1:
                w = self.stack.widget(1)
                self.stack.removeWidget(w)
                w.deleteLater()
            if self.signed_in:
                self.show_home()
                self.push(Settings(self))
            else:
                self.set_root(Login(self))
                self.push(Settings(self))

    # ------------------------------------------------------------ navigation

    def set_root(self, screen):
        self.player.stop()
        while self.stack.count() > 1:
            w = self.stack.widget(1)
            self.stack.removeWidget(w)
            w.deleteLater()
        self.push(screen)

    def push(self, screen):
        self.stack.addWidget(screen)
        self.stack.setCurrentWidget(screen)

    def top(self):
        return self.stack.currentWidget()

    def back(self):
        current = self.stack.currentWidget()
        if current is self.player:
            if self.isFullScreen():
                self.showNormal()
            self.stack.setCurrentIndex(self.stack.count() - 1)
        elif self.stack.count() > 2:
            self.stack.removeWidget(current)
            current.deleteLater()
            self.stack.setCurrentIndex(self.stack.count() - 1)
        below = self.stack.currentWidget()
        if isinstance(below, Home):
            below.reload()

    def toggle_fullscreen(self):
        if self.isFullScreen():
            self.showNormal()
        else:
            self.showFullScreen()

    def show_home(self):
        self.set_root(Home(self))

    def play(self, playlist, index):
        self.stack.setCurrentWidget(self.player)
        self.player.open(playlist, index)

    def open_item(self, items, row, resume):
        c = items[row]
        if c.kind == SERIES:
            self.push(Episodes(self, c.series_id, c.name, c.icon))
        elif c.kind == EPISODE and resume and c.series_id and self.api:
            self.push(Episodes(self, c.series_id, c.group, resume_url=c.url))
        elif c.kind in (LIVE, MOVIE):
            same = [x for x in items if x.kind == c.kind]
            self.play(same, next(i for i, x in enumerate(same) if x is c))
        else:
            self.play([c], 0)

    def closeEvent(self, event):
        self.player.stop()
        event.accept()

    # ------------------------------------------------------------------ data

    def sorted(self, items):
        items = list(items)
        if self.sort_mode <= 2:
            items.sort(key=lambda c: c.name.lower(), reverse=self.sort_mode == 2)
        else:
            items.sort(key=lambda c: c.added, reverse=self.sort_mode == 3)
        return items

    def next_sort(self):
        self.sort_mode = self.sort_mode % 4 + 1

    def sort_label(self):
        return self.tr("sort_fmt", self.tr(SORTS[self.sort_mode]))

    def sign_in(self):
        s = self.settings
        self.signed_in = True
        self.api = None if s["m3u"] else core.Xtream(s["server"], s["user"], s["pass"])

    def store_lists(self, live, movies, series):
        self.live, self.movies, self.series = live, movies, series
        for name, items in (("live", live), ("movies", movies), ("series", series)):
            if items is None:
                core.cache_delete(name)
            else:
                core.cache_save(name, items)
        self.settings.set(last_check=time.time(), account=self.settings.account_id())

    def load_vod(self, movies, done):
        attr = "movies" if movies else "series"
        api = self.api
        if getattr(self, attr) is not None or not api:
            done(getattr(self, attr), None)
            return

        def loaded(items, error):
            if not error and self.api is api:
                setattr(self, attr, items)
                core.cache_save(attr, items)
            done(items, error)
        self.bridge.run(api.movies if movies else api.series, loaded)

    def refresh_lists(self, report=None):
        """Downloads the lists again (weekly, or from Settings)."""
        api, server, m3u = self.api, self.settings["server"], self.settings["m3u"]
        keep_movies, keep_series = self.movies is not None, self.series is not None

        def work():
            if m3u:
                return core.load_m3u(server)
            api.auth()
            return api.live(), api.movies() if keep_movies else None, api.series() if keep_series else None

        def done(result, error):
            if isinstance(error, core.AuthError):
                self.logout(str(error))
                return
            if not error and self.signed_in:
                self.store_lists(*result)
                for i in range(self.stack.count()):
                    if isinstance(self.stack.widget(i), Home):
                        self.stack.widget(i).reload()
            if report:
                report(not error)
        self.bridge.run(work, done)

    def start(self):
        """Saved login and cached lists skip the login screen; the network is used only if needed."""
        s = self.settings
        if not s["signed_in"] or not s["server"]:
            self.set_root(Login(self))
            return
        self.sign_in()
        live = core.cache_load("live") if s["account"] == s.account_id() else None
        if live is None:
            self.set_root(Login(self))
            QTimer.singleShot(0, self.top().login)
            return
        self.live, self.movies, self.series = live, core.cache_load("movies"), core.cache_load("series")
        self.show_home()
        if time.time() - s["last_check"] > core.WEEK:
            self.refresh_lists()
        elif self.api:
            def checked(result, error):
                if isinstance(error, core.AuthError):
                    self.logout(str(error))
            self.bridge.run(self.api.auth, checked)

    def logout(self, error=None):
        self.signed_in = False
        self.api = None
        self.live = self.movies = self.series = None
        self.settings.set(signed_in=False)
        core.cache_clear()
        self.set_root(Login(self, error))
