"""Lists: text rows with marquee on the current item, and a lazily loaded poster grid."""
import hashlib
import os
from concurrent.futures import ThreadPoolExecutor

from PySide6.QtCore import QAbstractListModel, QModelIndex, QObject, QRect, QSize, Qt, QTimer, Signal
from PySide6.QtGui import QColor, QImage, QPainter, QPixmap
from PySide6.QtWidgets import QListView, QStyle, QStyledItemDelegate

from . import core

POSTER_W, POSTER_H = 150, 225


class Bridge(QObject):
    """Runs work on a thread pool and delivers the result on the UI thread."""
    done = Signal(object, object, object)

    def __init__(self):
        super().__init__()
        self.pool = ThreadPoolExecutor(4)
        self.done.connect(lambda cb, result, error: cb(result, error))

    def run(self, work, callback, pool=None):
        def job():
            try:
                self.done.emit(callback, work(), None)
            except Exception as e:  # reported to the screen that asked
                self.done.emit(callback, None, e)
        (pool or self.pool).submit(job)


class Posters(QObject):
    ready = Signal()

    def __init__(self, bridge):
        super().__init__()
        self.bridge = bridge
        self.pool = ThreadPoolExecutor(3)
        self.memory = {}
        self.pending = set()
        self.folder = os.path.join(core.data_dir(), "posters")
        os.makedirs(self.folder, exist_ok=True)

    def get(self, url):
        if not url:
            return None
        if url in self.memory:
            return self.memory[url]
        if url not in self.pending:
            self.pending.add(url)
            self.bridge.run(lambda: self._fetch(url), lambda img, err, u=url: self._store(u, img), self.pool)
        return None

    def _fetch(self, url):
        path = os.path.join(self.folder, hashlib.sha1(url.encode()).hexdigest())
        if os.path.exists(path):
            with open(path, "rb") as f:
                data = f.read()
        else:
            data = core.http(url, 20)
            with open(path, "wb") as f:
                f.write(data)
        img = QImage.fromData(data)
        if img.isNull():
            return None
        return img.scaled(POSTER_W, POSTER_H, Qt.KeepAspectRatioByExpanding, Qt.SmoothTransformation)

    def _store(self, url, img):
        if len(self.memory) > 600:
            self.memory.clear()
            self.pending.clear()
        self.memory[url] = QPixmap.fromImage(img) if img is not None else None
        self.ready.emit()


class ChannelModel(QAbstractListModel):
    def __init__(self):
        super().__init__()
        self.items = []

    def set_items(self, items):
        self.beginResetModel()
        self.items = list(items)
        self.endResetModel()

    def rowCount(self, parent=QModelIndex()):
        return 0 if parent.isValid() else len(self.items)

    def data(self, index, role=Qt.DisplayRole):
        if not index.isValid():
            return None
        item = self.items[index.row()]
        if role == Qt.DisplayRole:
            return item if isinstance(item, str) else item.name + item.suffix
        if role == Qt.UserRole:
            return item
        if role == Qt.ToolTipRole:
            return self.data(index, Qt.DisplayRole)
        return None


class Delegate(QStyledItemDelegate):
    def __init__(self, view):
        super().__init__(view)
        self.view = view

    def sizeHint(self, option, index):
        if self.view.poster_mode:
            return QSize(POSTER_W + 14, POSTER_H + 56)
        return QSize(100, 40)

    def paint(self, p, option, index):
        view, c = self.view, self.view.colors
        focused = bool(option.state & QStyle.State_Selected) and view.hasFocus()
        hover = bool(option.state & QStyle.State_MouseOver)
        if focused:
            bg = c["selFocused"]
        elif index.row() == view.marked or (view.marked < 0 and option.state & QStyle.State_Selected):
            a, b = QColor(c["colorBackground"]), QColor(c["colorAccent"])
            bg = QColor((a.red() + b.red()) // 2, (a.green() + b.green()) // 2, (a.blue() + b.blue()) // 2)
        elif hover:
            bg = c["colorButtonNormal"]
        else:
            bg = c["colorBackground"]
        r = option.rect
        p.fillRect(r, QColor(bg))
        fg = core.contrast_on(c["selFocused"]) if focused else c["text"]
        p.setPen(QColor(fg))
        text = index.data(Qt.DisplayRole)
        if view.poster_mode:
            img = QRect(r.x() + 7, r.y() + 7, POSTER_W, POSTER_H)
            item = index.data(Qt.UserRole)
            pix = view.posters.get(item.icon)
            if pix:
                p.drawPixmap(img, pix, QRect((pix.width() - POSTER_W) // 2, (pix.height() - POSTER_H) // 2,
                                             POSTER_W, POSTER_H))
            else:
                p.fillRect(img, QColor(c["colorButtonNormal"]))
            label = QRect(r.x() + 7, img.bottom() + 4, POSTER_W, 44)
            p.save()
            p.setClipRect(label)
            p.drawText(label, Qt.TextWordWrap | Qt.AlignLeft | Qt.AlignTop, text)
            p.restore()
            return
        area = r.adjusted(10, 0, -10, 0)
        fm = option.fontMetrics
        width = fm.horizontalAdvance(text)
        if width > area.width() and focused:
            gap = 60
            shift = view.scroll_offset % (width + gap)
            p.save()
            p.setClipRect(area)
            for x in (area.x() - shift, area.x() - shift + width + gap):
                p.drawText(QRect(x, area.y(), width, area.height()), Qt.AlignVCenter, text)
            p.restore()
        else:
            p.drawText(area, Qt.AlignVCenter, fm.elidedText(text, Qt.ElideRight, area.width()))


class ChannelList(QListView):
    opened = Signal(int)
    favorite = Signal(int)
    highlighted = Signal(int)
    go_left = Signal()
    go_right = Signal()

    def __init__(self, colors, posters=None):
        super().__init__()
        self.colors, self.posters = colors, posters
        self.poster_mode = False
        self.marked = -1
        self.scroll_offset = 0
        self.model_ = ChannelModel()
        self.setModel(self.model_)
        self.setItemDelegate(Delegate(self))
        self.setUniformItemSizes(True)
        self.setMouseTracking(True)
        self.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
        self.setVerticalScrollMode(QListView.ScrollPerPixel)
        self.clicked.connect(lambda i: self.opened.emit(i.row()))
        self.selectionModel().currentChanged.connect(self._changed)
        self.timer = QTimer(self, interval=40)
        self.timer.timeout.connect(self._tick)
        self.timer.start()
        if posters:
            posters.ready.connect(self.viewport().update)

    def set_grid(self, grid):
        self.poster_mode = grid
        self.setViewMode(QListView.IconMode if grid else QListView.ListMode)
        self.setResizeMode(QListView.Adjust)
        self.setMovement(QListView.Static)
        self.setFlow(QListView.LeftToRight if grid else QListView.TopToBottom)
        self.setWrapping(grid)

    def set_items(self, items):
        self.model_.set_items(items)
        self.scroll_offset = 0

    def current_row(self):
        return self.currentIndex().row()

    def focus_list(self, row=None):
        if self.model_.rowCount():
            if row is None:
                row = max(0, self.current_row())
            self.setCurrentIndex(self.model_.index(row))
        self.setFocus()

    def _changed(self, current, previous):
        self.scroll_offset = 0
        if current.isValid():
            self.highlighted.emit(current.row())

    def _tick(self):
        if self.hasFocus() and not self.poster_mode and self.currentIndex().isValid():
            self.scroll_offset += 2
            self.viewport().update(self.visualRect(self.currentIndex()))

    def contextMenuEvent(self, event):
        index = self.indexAt(event.pos())
        if index.isValid():
            self.favorite.emit(index.row())

    def keyPressEvent(self, event):
        key, row = event.key(), self.current_row()
        if key in (Qt.Key_Return, Qt.Key_Enter, Qt.Key_Space) and row >= 0:
            self.opened.emit(row)
        elif key in (Qt.Key_F, Qt.Key_Menu) and row >= 0:
            self.favorite.emit(row)
        elif key == Qt.Key_Right and not self.poster_mode:
            self.go_right.emit()
        elif key == Qt.Key_Left and (not self.poster_mode or self.visualRect(self.currentIndex()).x() < POSTER_W):
            self.go_left.emit()
        else:
            super().keyPressEvent(event)
