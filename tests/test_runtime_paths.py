"""Hardware-free tests for desktop model switching and edge capture."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "apps/server"))
import detector
from edge.pc import live_camera


class RuntimeTests(unittest.TestCase):
    def test_failed_model_switch_retains_active_detector(self):
        previous = detector.get_detector()
        path = detector.config.MODEL_PATH
        with patch.object(detector, "create_detector") as factory:
            factory.return_value.prepare.side_effect = ValueError("bad model")
            with self.assertRaises(ValueError):
                detector.set_detector_model("invalid.onnx")
        self.assertIs(previous, detector.get_detector())
        self.assertEqual(path, detector.config.MODEL_PATH)

    def test_headless_camera(self):
        with patch.object(sys, "argv", ["camera", "--backend", "mock", "--headless"]), patch.object(
            live_camera.cv2, "VideoCapture"
        ) as camera, patch.object(live_camera.cv2, "imshow") as show, patch.object(
            live_camera.cv2, "destroyAllWindows"
        ) as destroy:
            camera.return_value.read.side_effect = [(True, np.zeros((32, 32, 3), np.uint8)), (False, None)]
            live_camera.main()
            camera.return_value.release.assert_called_once()
            show.assert_not_called()
            destroy.assert_not_called()
