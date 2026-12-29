import importlib.util
import inspect
import os
import sys
import types
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DESKTOP_GUI = os.path.join(REPO_ROOT, "apps", "desktop", "gui.py")


def _install_pyqt5_stubs():
    """Install minimal PyQt5 module stubs so gui.py can be imported in headless environments."""
    injected = {}
    if "PyQt5" in sys.modules:
        return injected

    class _DummyBase:
        def __init__(self, *args, **kwargs):
            pass

        def __getattr__(self, _name):
            return _DummyBase()

    pyqt5 = types.ModuleType("PyQt5")
    qt_widgets = types.ModuleType("PyQt5.QtWidgets")
    qt_widgets.QMainWindow = _DummyBase
    for name in (
        "QFileDialog", "QMessageBox", "QHBoxLayout", "QVBoxLayout",
        "QGroupBox", "QFormLayout", "QDoubleSpinBox", "QComboBox",
        "QListWidget", "QLabel", "QPushButton", "QCheckBox", "QTextEdit",
        "QApplication",
    ):
        setattr(qt_widgets, name, _DummyBase)
    qt_uic = types.ModuleType("PyQt5.uic")
    qt_core = types.ModuleType("PyQt5.QtCore")
    qt_core.Qt = _DummyBase
    qt_core.QTimer = _DummyBase
    qt_gui = types.ModuleType("PyQt5.QtGui")
    qt_gui.QImage = _DummyBase
    qt_gui.QPixmap = _DummyBase

    pyqt5.QtWidgets = qt_widgets
    pyqt5.uic = qt_uic
    pyqt5.QtCore = qt_core
    pyqt5.QtGui = qt_gui

    for mod_name, mod in (
        ("PyQt5", pyqt5),
        ("PyQt5.QtWidgets", qt_widgets),
        ("PyQt5.uic", qt_uic),
        ("PyQt5.QtCore", qt_core),
        ("PyQt5.QtGui", qt_gui),
    ):
        sys.modules[mod_name] = mod
        injected[mod_name] = mod
    return injected


class TestDesktopSmoke(unittest.TestCase):
    def test_gui_imports_without_torch_ultralytics_or_legacy_get_model(self):
        os.environ["DETECTOR_BACKEND"] = "mock"
        os.environ["LLM_PROVIDER"] = "mock"
        stubs = _install_pyqt5_stubs()
        had_torch = "torch" in sys.modules
        had_ultra = "ultralytics" in sys.modules
        try:
            spec = importlib.util.spec_from_file_location("detectstack_desktop_gui_smoke", DESKTOP_GUI)
            mod = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(mod)

            self.assertTrue(hasattr(mod, "DetectionSystem"))
            self.assertTrue(hasattr(mod, "_configure_qt_plugin_path"))
            mod._configure_qt_plugin_path()
            self.assertTrue(hasattr(mod, "get_detector"))
            self.assertTrue(hasattr(mod, "set_detector_model"))

            if not had_torch:
                self.assertNotIn("torch", sys.modules)
            if not had_ultra:
                self.assertNotIn("ultralytics", sys.modules)

            src = inspect.getsource(mod.DetectionSystem.select_model)
            self.assertIn("set_detector_model", src)
            self.assertNotIn("_det._model", src)
            self.assertNotIn("YOLO(", src)

            # Verify Mock detector without model_path is treated as ready across all entrypoints
            from core.detectors import MockDetector

            fake_win = object.__new__(mod.DetectionSystem)
            fake_win.detector = MockDetector(class_names=["person"])
            fake_win.model_path = ""
            self.assertTrue(fake_win._is_detector_ready())
            fake_win.detector = None
            self.assertFalse(fake_win._is_detector_ready())

            for meth_name in (
                "select_image",
                "select_folder",
                "select_video",
                "toggle_camera",
                "start_detection",
                "update_ui_state",
                "next_image",
                "previous_image",
            ):
                meth_src = inspect.getsource(getattr(mod.DetectionSystem, meth_name))
                self.assertIn("_is_detector_ready()", meth_src, f"{meth_name} must use _is_detector_ready()")
                self.assertNotIn("if not self.model_path", meth_src)
                self.assertNotIn("if self.model_path", meth_src)
        finally:
            for mod_name in stubs:
                sys.modules.pop(mod_name, None)


if __name__ == "__main__":
    unittest.main()
