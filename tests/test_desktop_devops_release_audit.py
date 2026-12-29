"""Desktop and capture regressions. Never exercise a live provider or real camera."""
import importlib.util
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from types import SimpleNamespace

ROOT = Path(__file__).resolve().parents[1]


class EdgeCaptureTests(unittest.TestCase):
    def test_normal_top_score_does_not_mask_abnormal_target(self):
        from core.contracts.models import Detection, DetectionResult
        from core.profiles import load_profile
        from edge.raspberry_pi.detect_auto import capture_target

        p = load_profile("cucumber_disease")
        clean = Detection("clean", 0, sorted(p.normal_classes)[0], .99, (1, 1, 3, 3))
        anomaly = Detection("anomaly", 1, sorted(p.abnormal_classes)[0], .85, (2, 2, 4, 4))
        frame = DetectionResult("fixture", 8, 8, [clean, anomaly], 0)
        self.assertIs(capture_target(frame, p), anomaly)
        frame.detections = [clean]
        self.assertIsNone(capture_target(frame, p))
        frame.detections = []
        self.assertIsNone(capture_target(frame, p))

    def test_failed_edge_image_save_is_not_reported_as_success(self):
        import numpy as np
        from edge.raspberry_pi import camera_capture
        camera = SimpleNamespace(isOpened=lambda: True, set=lambda *a: True,
                                 read=lambda: (True, np.zeros((8, 8, 3), dtype=np.uint8)))
        released = []
        camera.release = lambda: released.append(1)
        with patch.object(sys, "argv", ["capture", "--out", "capture.jpg"]), \
             patch.object(camera_capture.cv2, "VideoCapture", return_value=camera), \
             patch.object(camera_capture.time, "sleep"), \
             patch.object(camera_capture.cv2, "imwrite", return_value=False), \
             self.assertRaises(OSError):
            camera_capture.main()
        self.assertEqual(released, [1])

    def test_failed_recorder_releases_camera_and_writer(self):
        import numpy as np
        from edge.raspberry_pi import record_video
        from unittest.mock import MagicMock
        cam, writer = MagicMock(), MagicMock()
        cam.isOpened.return_value = True
        cam.read.return_value = (True, np.zeros((8, 8, 3), dtype=np.uint8))
        writer.isOpened.return_value = False
        with patch.object(sys, "argv", ["record", "--duration", "0"]), \
             patch.object(record_video.cv2, "VideoCapture", return_value=cam), \
             patch.object(record_video.cv2, "VideoWriter", return_value=writer), \
             patch.object(record_video.time, "sleep"), self.assertRaises(OSError):
            record_video.main()
        cam.release.assert_called_once_with()
        writer.release.assert_called_once_with()


class DesktopReleaseTests(unittest.TestCase):
    @unittest.skipUnless(importlib.util.find_spec("PyQt5"), "requires the optional real PyQt5")
    def test_real_offscreen_clicks_and_mock_only_analysis(self):
        # Real Qt in a dedicated child; don't contaminate the stub-only import smoke test.
        child = """\
import os, sys, time
from pathlib import Path
from unittest.mock import MagicMock, patch
import cv2, numpy as np
sys.path.insert(0, str(Path.cwd() / 'apps' / 'desktop'))
import gui
app = gui.QtWidgets.QApplication([])
w = gui.DetectionSystem()
w.show()
app.processEvents()
for name in ('select_model_btn','select_image_btn','select_folder_btn','select_video_btn',
             'start_camera_btn','prev_button','next_button','play_button','advice_btn'):
    b = getattr(w, name)
    assert b.receivers(b.clicked) > 0, name
frame = np.zeros((64,64,3), np.uint8)
image_path = str(Path(os.environ['AUDIT_TMP']) / 'sample.png')
assert cv2.imwrite(image_path, frame)
with patch.object(gui.QFileDialog, 'getOpenFileName', return_value=(image_path, '')), \\
     patch.object(gui, 'generate_advice', return_value='offline advice') as advice:
    w.select_image_btn.click()
    assert w.current_source == 'image' and w.advice_btn.isEnabled()
    cap = MagicMock()
    cap.isOpened.return_value = True
    cap.read.side_effect = [(True,frame.copy())]*3 + [(False,None)]
    w.capture, w.is_camera_on, w.current_source = cap, True, 'camera'
    with patch.object(gui.QTimer,'singleShot'):
        for _ in range(3):
            w.process_camera_frame()
    assert advice.call_count == 0
    w.advice_btn.click()
    w.advice_btn.click()
    deadline = time.monotonic() + 4
    while w._advice_busy and time.monotonic() < deadline:
        app.processEvents()
        time.sleep(.01)
    assert advice.call_count == 1 and 'offline advice' in w.advice_edit.toPlainText()
    w.process_camera_frame()
    assert not w.is_camera_on and w.capture is None
    cap.release.assert_called_once_with()
w.close()
"""
        with tempfile.TemporaryDirectory() as td:
            env = {**os.environ, "QT_QPA_PLATFORM": "offscreen", "LLM_PROVIDER": "mock",
                   "DETECTOR_BACKEND": "mock", "DOMAIN_PROFILE": "cucumber_disease", "MODEL_PATH": "",
                   "AI_API_KEY": "", "AI_BASE_URL": "", "AI_MODEL": "", "AUDIT_TMP": td}
            proc = subprocess.run([sys.executable, "-B", "-c", child], cwd=ROOT,
                                  env=env, capture_output=True, text=True, timeout=25)
            self.assertEqual(proc.returncode, 0, proc.stderr + proc.stdout)


if __name__ == "__main__":
    unittest.main()
