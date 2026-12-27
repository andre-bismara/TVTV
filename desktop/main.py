import os
import sys
import traceback


def setup_vlc():
    """Use the VLC libraries shipped inside the installed app."""
    if not getattr(sys, "frozen", False):
        return
    base = os.path.dirname(sys.executable)
    if sys.platform == "darwin":
        folder = os.path.join(base, "..", "Resources", "vlc")
        lib = os.path.join(folder, "lib", "libvlc.dylib")
        core_lib = os.path.join(folder, "lib", "libvlccore.dylib")
    else:
        folder = os.path.join(base, "vlc")
        lib = os.path.join(folder, "libvlc.dll")
        core_lib = os.path.join(folder, "libvlccore.dll")
        if os.path.isdir(folder) and hasattr(os, "add_dll_directory"):
            os.add_dll_directory(folder)
    if os.path.exists(lib):
        import ctypes
        ctypes.CDLL(core_lib)
        os.environ["PYTHON_VLC_LIB_PATH"] = lib
        os.environ["PYTHON_VLC_MODULE_PATH"] = folder
        os.environ["VLC_PLUGIN_PATH"] = os.path.join(folder, "plugins")


def main():
    setup_vlc()
    from PySide6.QtWidgets import QApplication, QMessageBox
    from tvtvd import core

    crash = os.path.join(core.data_dir(), "crash.txt")

    def hook(kind, value, tb):
        text = "".join(traceback.format_exception(kind, value, tb))
        with open(crash, "w", encoding="utf-8") as f:
            f.write(text[-4000:])
        if sys.stderr:
            sys.stderr.write(text)

    sys.excepthook = hook
    qt = QApplication(sys.argv)
    qt.setStyle("Fusion")
    qt.setApplicationName("TVTV")
    if "--selftest" in sys.argv:
        from tvtvd.selftest import run
        sys.exit(run(qt))
    from tvtvd.app import App
    window = App()
    window.show()
    if os.path.exists(crash):
        with open(crash, encoding="utf-8") as f:
            text = f.read()
        os.remove(crash)
        QMessageBox.warning(window, window.tr("previous_error"), text[-1500:])
    sys.exit(qt.exec())


if __name__ == "__main__":
    main()
