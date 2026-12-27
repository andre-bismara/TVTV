"""Data layer: settings, translations, themes, Xtream/M3U client, cache, favorites, history."""
import base64
import gzip
import json
import locale
import os
import re
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from dataclasses import asdict, dataclass

VERSION = "1.0.0"
LIVE, MOVIE, SERIES, EPISODE = 0, 1, 2, 3
WEEK = 7 * 24 * 3600
USER_AGENT = "VLC/3.0.18 LibVLC/3.0.18"
LANGS = [("en", "English", "values"), ("es", "Español", "values-es"),
         ("pt-BR", "Português (Brasil)", "values-pt-rBR"), ("ko", "한국어", "values-ko"),
         ("zh", "中文", "values-zh"), ("ja", "日本語", "values-ja")]
THEMES = [("Dark", "theme_dark"), ("Light", "theme_light"), ("Amoled", "theme_amoled"),
          ("Ocean", "theme_ocean"), ("Forest", "theme_forest"), ("Sunset", "theme_sunset")]
# Desktop-only texts: remote-control wording replaced by mouse / keyboard.
EXTRA = {
    "en": {"fav_hint": "Right-click or press F to add a title to Favorites", "fullscreen": "Full screen",
           "back": "Back", "previous_error": "Previous error", "volume": "Volume"},
    "es": {"fav_hint": "Clic derecho o tecla F para añadir a Favoritos", "fullscreen": "Pantalla completa",
           "back": "Volver", "previous_error": "Error anterior", "volume": "Volumen"},
    "pt-BR": {"fav_hint": "Clique com o botão direito ou tecle F para favoritar", "fullscreen": "Tela cheia",
              "back": "Voltar", "previous_error": "Erro anterior", "volume": "Volume"},
    "ko": {"fav_hint": "마우스 오른쪽 버튼 또는 F 키로 즐겨찾기 추가", "fullscreen": "전체 화면",
           "back": "뒤로", "previous_error": "이전 오류", "volume": "음량"},
    "zh": {"fav_hint": "右键单击或按 F 键添加到收藏", "fullscreen": "全屏",
           "back": "返回", "previous_error": "上次错误", "volume": "音量"},
    "ja": {"fav_hint": "右クリックまたは F キーでお気に入りに追加", "fullscreen": "全画面",
           "back": "戻る", "previous_error": "前回のエラー", "volume": "音量"},
}


def resource_dir():
    """Android resources (strings, colors, images) shared with the mobile app."""
    base = getattr(sys, "_MEIPASS", None)
    if base:
        return os.path.join(base, "res")
    return os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
                        "app", "src", "main", "res")


def data_dir():
    if os.environ.get("TVTV_DATA"):
        d = os.environ["TVTV_DATA"]
    elif sys.platform == "win32":
        d = os.path.join(os.environ.get("APPDATA", os.path.expanduser("~")), "TVTV")
    elif sys.platform == "darwin":
        d = os.path.expanduser("~/Library/Application Support/TVTV")
    else:
        d = os.path.expanduser("~/.config/tvtv")
    os.makedirs(d, exist_ok=True)
    return d


def read_json(name, default):
    try:
        with open(os.path.join(data_dir(), name), encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return default


def write_json(name, value):
    path = os.path.join(data_dir(), name)
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(value, f, ensure_ascii=False)
    os.replace(path + ".tmp", path)
    try:
        os.chmod(path, 0o600)
    except OSError:
        pass


class Settings:
    DEFAULTS = {"signed_in": False, "m3u": False, "server": "", "user": "", "pass": "", "lang": None,
                "theme": 0, "live_ts": True, "buffer_s": 30, "volume": 80, "last_check": 0, "account": ""}

    def __init__(self):
        self.values = dict(self.DEFAULTS)
        self.values.update(read_json("settings.json", {}))

    def __getitem__(self, k):
        return self.values[k]

    def set(self, **kw):
        self.values.update(kw)
        write_json("settings.json", self.values)

    def account_id(self):
        return "%s|%s|%s" % ("m3u" if self["m3u"] else "xtream", self["server"], self["user"])


class Strings:
    def __init__(self, lang=None):
        if not lang:
            code = (os.environ.get("LANG") or (locale.getlocale()[0] or "") or "en").lower()
            lang = next((c for c, _, _ in LANGS if code.startswith(c[:2])), "en")
            names = {"portuguese": "pt-BR", "spanish": "es", "korean": "ko", "chinese": "zh", "japanese": "ja"}
            lang = next((v for k, v in names.items() if code.startswith(k)), lang)
        self.lang = lang
        self.table = {}
        folder = next((f for c, _, f in LANGS if c == lang), "values")
        for f in ("values", folder):
            path = os.path.join(resource_dir(), f, "strings.xml")
            for node in ET.parse(path).getroot().findall("string"):
                text = (node.text or "").strip('"').replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
                self.table[node.get("name")] = text
        self.table.update(EXTRA.get(lang, EXTRA["en"]))

    def __call__(self, key, *args):
        text = self.table.get(key, key)
        for i, a in enumerate(args, 1):
            text = text.replace("%%%d$s" % i, str(a)).replace("%%%d$d" % i, str(a))
        return text


def theme_colors(index):
    name = "Theme.TVTV." + THEMES[index % len(THEMES)][0]
    root = ET.parse(os.path.join(resource_dir(), "values", "styles.xml")).getroot()
    colors = {}
    for style in root.findall("style"):
        if style.get("name") == name:
            for item in style.findall("item"):
                v = item.text.strip()
                colors[item.get("name").split(":")[-1]] = "#" + v[3:] if len(v) == 9 else v
    light = THEMES[index % len(THEMES)][0] == "Light"
    colors["text"] = "#202124" if light else "#ffffff"
    return colors


def contrast_on(color):
    r, g, b = (int(color[i:i + 2], 16) for i in (1, 3, 5))
    return "#000000" if (299 * r + 587 * g + 114 * b) / 1000 > 140 else "#ffffff"


@dataclass
class Channel:
    name: str
    group: str
    url: str = None
    kind: int = LIVE
    series_id: str = None
    stream_id: str = None
    icon: str = None
    season: int = 0
    added: int = 0
    suffix: str = ""

    def key(self):
        if self.kind == SERIES:
            return "s:%s" % self.series_id
        return self.url or self.name


def channel_from(d):
    return Channel(**{k: v for k, v in d.items() if k in Channel.__dataclass_fields__})


# ------------------------------------------------------------------------ client

class AuthError(Exception):
    pass


def http(url, timeout=90):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def normalize_base(server):
    s = server.strip()
    if not s.startswith(("http://", "https://")):
        s = "http://" + s
    parts = urllib.parse.urlsplit(s)
    return "%s://%s" % (parts.scheme, parts.netloc)


def _int(v):
    try:
        return int(str(v).strip())
    except ValueError:
        return 0


def _icon(v):
    v = (v or "").strip()
    return v if v.startswith("http") else None


class Xtream:
    def __init__(self, server, user, password):
        self.base = normalize_base(server)
        self.user = urllib.parse.quote(user, safe="")
        self.password = urllib.parse.quote(password, safe="")
        self.api = "%s/player_api.php?username=%s&password=%s" % (self.base, self.user, self.password)
        self.epg_cache = {}

    def call(self, action="", **params):
        url = self.api
        if action:
            url += "&action=" + action
        for k, v in params.items():
            url += "&%s=%s" % (k, urllib.parse.quote(str(v)))
        return json.loads(http(url).decode("utf-8", "replace"))

    def auth(self):
        info = self.call()
        user = info.get("user_info") if isinstance(info, dict) else None
        if not user or str(user.get("auth")) != "1":
            raise AuthError("Invalid username or password")
        status = user.get("status") or "Active"
        if status.lower() != "active":
            raise AuthError("Account status: " + status)

    def _categories(self, action):
        return {str(c.get("category_id")): c.get("category_name") for c in self.call(action)}

    def _url(self, kind, ident, ext):
        return "%s/%s/%s/%s/%s.%s" % (self.base, kind, self.user, self.password, ident, ext)

    def live(self):
        cats = self._categories("get_live_categories")
        return [Channel(str(o.get("name") or o["stream_id"]), cats.get(str(o.get("category_id"))) or "Other",
                        self._url("live", o["stream_id"], "m3u8"), LIVE, stream_id=str(o["stream_id"]))
                for o in self.call("get_live_streams") if o.get("stream_id") not in (None, "")]

    def movies(self):
        cats = self._categories("get_vod_categories")
        return [Channel(str(o.get("name") or o["stream_id"]), cats.get(str(o.get("category_id"))) or "Other",
                        self._url("movie", o["stream_id"], o.get("container_extension") or "mp4"), MOVIE,
                        icon=_icon(o.get("stream_icon")), added=_int(o.get("added")))
                for o in self.call("get_vod_streams") if o.get("stream_id") not in (None, "")]

    def series(self):
        cats = self._categories("get_series_categories")
        return [Channel(str(o.get("name") or o["series_id"]), cats.get(str(o.get("category_id"))) or "Other",
                        None, SERIES, series_id=str(o["series_id"]), icon=_icon(o.get("cover")),
                        added=_int(o.get("last_modified")))
                for o in self.call("get_series") if o.get("series_id") not in (None, "")]

    def episodes(self, series_id, series_name):
        eps = self.call("get_series_info", series_id=series_id).get("episodes") or {}
        seasons = [eps[k] for k in sorted(eps, key=_int)] if isinstance(eps, dict) else eps
        out = []
        for season in seasons:
            for e in season:
                if e.get("id") in (None, ""):
                    continue
                s, n, title = _int(e.get("season")), _int(e.get("episode_num")), e.get("title") or ""
                label = "S%02dE%02d" % (s, n) + (" - " + title if title else "")
                out.append(Channel(label, series_name,
                                   self._url("series", e["id"], e.get("container_extension") or "mp4"),
                                   EPISODE, series_id=series_id, season=s))
        return out

    def epg(self, stream_id, limit=6):
        """Current and upcoming programs as (title, start, end), cached for five minutes."""
        key = (stream_id, limit)
        hit = self.epg_cache.get(key)
        if hit and time.time() - hit[0] < 300:
            return hit[1]
        data = self.call("get_short_epg", stream_id=stream_id, limit=limit)
        out = []
        for e in (data.get("epg_listings") or []) if isinstance(data, dict) else []:
            start, end = _int(e.get("start_timestamp")), _int(e.get("stop_timestamp"))
            if not start or end < time.time():
                continue
            title = e.get("title") or ""
            try:
                title = base64.b64decode(title, validate=True).decode("utf-8")
            except ValueError:
                pass
            out.append((title or "(no title)", start, end))
        self.epg_cache[key] = (time.time(), out)
        return out


def load_m3u(url):
    text = http(url.strip()).decode("utf-8", "replace")
    live, movies, series = [], [], []
    name, group, logo = None, "Other", None
    for raw in text.split("\n"):
        line = raw.strip()
        if line.startswith("#EXTINF"):
            m = re.search(r'tvg-logo="([^"]*)"', line)
            logo = _icon(m.group(1)) if m else None
            m = re.search(r'group-title="([^"]*)"', line)
            group = m.group(1) if m and m.group(1) else "Other"
            name = line[line.rfind(",") + 1:].strip() if "," in line else "Channel"
        elif line and not line.startswith("#"):
            low = line.lower()
            path = low.split("?")[0]
            title = name or line
            if "/series/" in low:
                series.append(Channel(title, group, line, EPISODE))
            elif "/movie/" in low or path.endswith((".mp4", ".mkv", ".avi", ".mov")):
                movies.append(Channel(title, group, line, MOVIE, icon=logo))
            else:
                live.append(Channel(title, group, line, LIVE))
            name, group = None, "Other"
    if not (live or movies or series):
        raise ValueError("Playlist has no entries")
    return live, movies, series


# ------------------------------------------------------------------------- cache

def cache_path(name):
    return os.path.join(data_dir(), "cache_%s.json.gz" % name)


def cache_save(name, items):
    with gzip.open(cache_path(name) + ".tmp", "wt", encoding="utf-8") as f:
        json.dump([asdict(c) for c in items], f, ensure_ascii=False)
    os.replace(cache_path(name) + ".tmp", cache_path(name))


def cache_load(name):
    try:
        with gzip.open(cache_path(name), "rt", encoding="utf-8") as f:
            return [channel_from(d) for d in json.load(f)]
    except (OSError, ValueError, TypeError):
        return None


def cache_delete(name):
    try:
        os.remove(cache_path(name))
    except OSError:
        pass


def cache_clear():
    for n in ("live", "movies", "series"):
        cache_delete(n)


# ----------------------------------------------------------------------- library

class Library:
    """Favorites and "continue watching"."""

    def __init__(self):
        data = read_json("library.json", {})
        self.favs = [channel_from(d) for d in data.get("favs", [])]
        self.history = [(channel_from(d["c"]), d["p"], d["d"]) for d in data.get("history", [])]

    def save(self):
        write_json("library.json", {"favs": [asdict(c) for c in self.favs],
                                    "history": [{"c": asdict(c), "p": p, "d": d} for c, p, d in self.history]})

    @staticmethod
    def target(c):
        if c.kind == EPISODE and c.series_id:
            return Channel(c.group, c.group, None, SERIES, c.series_id)
        return Channel(**{**asdict(c), "suffix": ""})

    def is_favorite(self, c):
        key = self.target(c).key()
        return any(f.key() == key for f in self.favs)

    def toggle_favorite(self, c):
        if self.is_favorite(c):
            self.remove_favorite(c)
            return False
        self.favs.insert(0, self.target(c))
        self.save()
        return True

    def remove_favorite(self, c):
        key = self.target(c).key()
        self.favs = [f for f in self.favs if f.key() != key]
        self.save()

    def position(self, url):
        return next((p for c, p, _ in self.history if c.url == url), 0)

    def save_progress(self, c, pos_ms, dur_ms):
        if not c.url or c.kind not in (MOVIE, EPISODE):
            return
        if dur_ms > 0 and (pos_ms >= dur_ms - 60000 or pos_ms >= dur_ms * 95 // 100):
            # For clips under two minutes only the 95% rule applies.
            if dur_ms > 120000 or pos_ms >= dur_ms * 95 // 100:
                self.remove(c.url)
                return
        if pos_ms < 5000:
            return
        self.history = [h for h in self.history if h[0].url != c.url]
        self.history.insert(0, (Channel(**{**asdict(c), "suffix": ""}), pos_ms, dur_ms))
        del self.history[50:]
        self.save()

    def remove(self, url):
        n = len(self.history)
        self.history = [h for h in self.history if h[0].url != url]
        if len(self.history) != n:
            self.save()

    def history_channels(self):
        out = []
        for c, p, d in self.history:
            suffix = "  ·  %d%%" % min(99, p * 100 // d) if d > 0 else ""
            out.append(Channel(**{**asdict(c), "suffix": suffix}))
        return out
