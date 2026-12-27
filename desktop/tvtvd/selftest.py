"""Drives the real window against the mock server (tests/mock.py). Used here and in CI."""
import faulthandler
import os
import time
import traceback

from PySide6.QtCore import Qt
from PySide6.QtTest import QTest


def run(qt):
    from . import app as ui
    from . import core
    server = os.environ.get("TVTV_TEST_SERVER", "http://127.0.0.1:8099")
    shots = os.environ.get("TVTV_SHOTS")
    report = os.environ.get("TVTV_REPORT")
    failures = []
    # If something hangs, print where before the CI guard kills the process.
    hang = open(report + ".hang", "w") if report else None
    faulthandler.dump_traceback_later(240, exit=True, **({"file": hang} if hang else {}))

    def log(text):
        print(text, flush=True)
        if report:
            with open(report, "a", encoding="utf-8") as f:
                f.write(text + "\n")

    def wait(condition, seconds=20):
        end = time.time() + seconds
        while time.time() < end:
            qt.processEvents()
            if condition():
                return True
            time.sleep(0.02)
        return False

    def check(name, condition, seconds=20):
        ok = wait(condition, seconds)
        log(("OK   " if ok else "FAIL ") + name)
        if not ok:
            failures.append(name)
        return ok

    def shot(name):
        if shots:
            wait(lambda: False, 1.0)
            window.grab().save(os.path.join(shots, name + ".png"))

    try:
        window = ui.App()
        window.show()
        login = window.top()
        login.server.setText(server)
        login.user.setText("u")
        login.password.setText("p")
        shot("01_login")
        login.login()
        if not check("login", lambda: isinstance(window.top(), ui.Home), 120):
            log("login status: " + login.status.text())
            raise SystemExit
        home = window.top()
        check("live list", lambda: len(home.visible) == 80)
        check("sorted A-Z", lambda: home.visible == sorted(home.visible, key=lambda c: c.name.lower()))
        check("epg preview", lambda: (home.list.focus_list(0), "Programa 1" in home.status.text())[1])
        home.choose_category(1)
        check("category filter and mark", lambda: len(home.visible) == 40 and home.cats.marked == 1)
        shot("02_live")
        home.select(ui.S_MOVIES)
        check("movie posters", lambda: len(home.visible) == 60 and window.posters.get(home.visible[0].icon))
        shot("03_movies")
        movie = home.visible[0]
        home.toggle_favorite(0)
        check("favorite added", lambda: window.library.is_favorite(movie))
        home.select(ui.S_SERIES)
        check("series", lambda: len(home.visible) == 20)
        window.open_item(home.visible, 0, False)
        episodes = window.top()
        check("season buttons", lambda: len(episodes.buttons) == 3 and len(episodes.episodes) == 4)
        episodes.show_season(1)
        check("season 2", lambda: episodes.episodes and episodes.episodes[0].season == 2)
        shot("04_series")
        window.back()
        window.push(ui.Guide(window))
        guide = window.top()
        check("epg screen", lambda: "Programa 2" in guide.status.text())
        shot("05_epg")
        window.back()
        window.push(ui.Search(window))
        search = window.top()
        search.field.setText("teste numero 1")
        check("search", lambda: len(search.results) > 5)
        window.back()
        window.push(ui.Settings(window))
        shot("06_settings")
        for theme in range(len(core.THEMES)):
            window.apply_look(theme=theme)
        for lang, _, _ in core.LANGS:
            window.apply_look(lang=lang)
        window.apply_look(theme=1, lang="pt-BR")
        shot("07_light_pt")
        window.apply_look(theme=0)
        home = window.stack.widget(1)
        window.back()
        check("back to home", lambda: window.top() is home)

        playing = lambda: (str(window.player.media.get_state()) == "State.Playing"
                           and window.player.media.get_time() > 500)
        window.open_item(home.visible, 0, False)
        check("live playback", playing, 30)
        shot("08_player")
        QTest.keyClick(window.player, Qt.Key_Up)
        check("next channel with arrow", lambda: window.player.index == 1 and playing(), 30)
        window.player.leave()
        home.select(ui.S_MOVIES)
        window.open_item(home.visible, 0, False)
        check("movie playback", playing, 30)
        check("finished movie leaves favorites", lambda: not window.library.is_favorite(movie), 40)
        window.player.leave()
        window.close()
        window = ui.App()
        window.show()
        check("saved login and cache skip login", lambda: isinstance(window.top(), ui.Home))
        window.close()
    except SystemExit:
        pass
    except Exception:
        failures.append("exception")
        log(traceback.format_exc())
    log("RESULT: " + ("FAILED %s" % failures if failures else "ALL PASSED"))
    return 1 if failures else 0
