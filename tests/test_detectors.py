import os
import sys
import unittest
import numpy as np

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SERVER_DIR = os.path.join(REPO_ROOT, "apps", "server")
for _p in (REPO_ROOT, SERVER_DIR):
    if _p not in sys.path:
        sys.path.insert(0, _p)

from core.detectors import (
    MockDetector,
    ONNXDetector,
    create_detector,
    list_detectors,
    register_detector,
    unregister_detector,
)
import detector as server_detector


class _FakeDeviceDetector:
    def __init__(self, device="cpu", half=False):
        self.device = device
        self.half = half
        self._session = object()
        self.last_call = None

    def is_ready(self):
        return True

    def detect(self, image_bgr, conf=0.5, iou=0.45):
        from core.contracts.models import DetectionResult

        self.last_call = (self.device, self.half, conf, iou)
        return DetectionResult(
            model_id="fake-det",
            image_width=image_bgr.shape[1],
            image_height=image_bgr.shape[0],
            detections=[],
            inference_ms=1.0,
        )


class _FakeInputMeta:
    def __init__(self, name="images", ort_type="tensor(float)", shape=None):
        self.name = name
        self.type = ort_type
        self.shape = [1, 3, 640, 640] if shape is None else shape


class _FakeOrtSession:
    def __init__(self, ort_type="tensor(float)", shape=None, out_tensor=None):
        self._meta = _FakeInputMeta(ort_type=ort_type, shape=shape)
        self._out = out_tensor
        self.last_input = None

    def get_inputs(self):
        return [self._meta]

    def run(self, _outputs, feed):
        self.last_input = next(iter(feed.values()))
        return [self._out]


class TestDetectors(unittest.TestCase):
    def tearDown(self):
        server_detector.reset_detector()

    def test_auto_backend_missing_model_path_raises(self):
        with self.assertRaises(FileNotFoundError):
            create_detector(backend="auto", model_path="nonexistent_model.onnx")

    def test_auto_backend_empty_model_path_uses_mock(self):
        det = create_detector(backend="auto", model_path="")
        self.assertIsInstance(det, MockDetector)

    def test_unsupported_backend_raises(self):
        with self.assertRaises(ValueError):
            create_detector(backend="unknown_backend")

    def test_custom_detector_registration(self):
        name = "test_custom_backend"
        try:
            register_detector(name, lambda model_path, profile, **kwargs: MockDetector(class_names=["widget"]))
            self.assertIn(name, list_detectors())
            det = create_detector(backend=name)
            self.assertIsInstance(det, MockDetector)
            self.assertEqual(det.model_spec().classes, ["widget"])
            self.assertTrue(det.is_loaded())
            for reserved in ("auto", "mock", "onnx", "ultralytics"):
                with self.assertRaises(ValueError):
                    register_detector(reserved, lambda **kwargs: MockDetector())
        finally:
            unregister_detector(name)
        self.assertNotIn(name, list_detectors())

        onnx_det = ONNXDetector(model_path="dummy.onnx", class_names=["a"])
        self.assertFalse(onnx_det.is_loaded())
        onnx_det._session = _FakeOrtSession()
        self.assertTrue(onnx_det.is_loaded())

    def test_onnx_missing_model_raises(self):
        with self.assertRaises(FileNotFoundError):
            create_detector(backend="onnx", model_path="")
        with self.assertRaises(FileNotFoundError):
            create_detector(backend="onnx", model_path="missing.onnx")

    def test_onnx_invalid_layout_raises(self):
        with self.assertRaises(ValueError):
            ONNXDetector(model_path="x.onnx", output_layout="invalid")

    def test_onnx_decode_channels_first_and_last(self):
        classes = ["cat", "dog", "bird"]
        # [1, 4+3, 4] channels_first
        raw_cf = np.zeros((1, 7, 4), dtype=np.float32)
        raw_cf[0, :4, 0] = [320, 320, 100, 100]
        raw_cf[0, 5, 0] = 0.92  # class 1: dog

        for layout in ("auto", "channels_first"):
            det = ONNXDetector(model_path="dummy.onnx", class_names=classes, input_size=640, output_layout=layout)
            out = det._decode_output(raw_cf, image_width=640, image_height=640, conf=0.5, iou=0.45)
            self.assertEqual(len(out), 1)
            self.assertEqual(out[0].class_name, "dog")
            self.assertAlmostEqual(out[0].confidence, 0.92, places=4)

        # [1, 4, 4+3] channels_last
        raw_cl = np.transpose(raw_cf, (0, 2, 1))
        for layout in ("auto", "channels_last"):
            det = ONNXDetector(model_path="dummy.onnx", class_names=classes, input_size=640, output_layout=layout)
            out = det._decode_output(raw_cl, image_width=640, image_height=640, conf=0.5, iou=0.45)
            self.assertEqual(len(out), 1)
            self.assertEqual(out[0].class_name, "dog")

    def test_onnx_decode_validates_class_count_and_rank(self):
        det = ONNXDetector(model_path="dummy.onnx", class_names=["a", "b", "c"], output_layout="auto")
        wrong_classes = np.zeros((1, 9, 10), dtype=np.float32)  # 5 classes != 3
        with self.assertRaises(ValueError):
            det._decode_output(wrong_classes, 640, 640, 0.5, 0.45)

        wrong_rank = np.zeros((1, 1, 7, 10), dtype=np.float32)
        with self.assertRaises(ValueError):
            det._decode_output(wrong_rank, 640, 640, 0.5, 0.45)

    def test_onnx_fp16_fp32_and_static_input_shape(self):
        classes = ["cat", "dog", "bird"]
        raw_cf = np.zeros((1, 7, 4), dtype=np.float16)
        raw_cf[0, :4, 0] = [160, 160, 80, 80]
        raw_cf[0, 5, 0] = np.float16(0.88)

        # FP16 model input + FP16 output
        det16 = ONNXDetector(model_path="dummy16.onnx", class_names=classes, input_size=640)
        sess16 = _FakeOrtSession(ort_type="tensor(float16)", shape=[1, 3, 640, 640], out_tensor=raw_cf)
        det16._session = sess16
        img = np.zeros((480, 640, 3), dtype=np.uint8)
        res16 = det16.detect(img, conf=0.5, iou=0.45)
        self.assertEqual(sess16.last_input.dtype, np.float16)
        self.assertEqual(sess16.last_input.shape, (1, 3, 640, 640))
        self.assertEqual(len(res16.detections), 1)
        self.assertEqual(res16.detections[0].class_name, "dog")
        self.assertAlmostEqual(res16.detections[0].confidence, 0.88, places=2)

        # Non-square static input [1, 3, 320, 640] in FP32
        raw_ns = np.zeros((1, 7, 4), dtype=np.float32)
        raw_ns[0, :4, 0] = [320, 160, 100, 100]
        raw_ns[0, 4, 0] = 0.91
        det32 = ONNXDetector(model_path="dummy32.onnx", class_names=classes, input_size=640)
        sess32 = _FakeOrtSession(ort_type="tensor(float)", shape=[1, 3, 320, 640], out_tensor=raw_ns)
        det32._session = sess32
        res32 = det32.detect(img, conf=0.5, iou=0.45)
        self.assertEqual(sess32.last_input.dtype, np.float32)
        self.assertEqual(sess32.last_input.shape, (1, 3, 320, 640))
        self.assertEqual(len(res32.detections), 1)
        self.assertEqual(res32.detections[0].class_name, "cat")
        self.assertAlmostEqual((res32.detections[0].bbox[1] + res32.detections[0].bbox[3]) / 2.0, 240.0, places=1)

        # Invalid channel count & unsupported dtype
        det_bad_ch = ONNXDetector(model_path="bad.onnx", class_names=classes)
        det_bad_ch._session = _FakeOrtSession(ort_type="tensor(float)", shape=[1, 4, 640, 640], out_tensor=raw_ns)
        with self.assertRaises(ValueError):
            det_bad_ch.detect(img)

        det_bad_dt = ONNXDetector(model_path="bad.onnx", class_names=classes)
        det_bad_dt._session = _FakeOrtSession(ort_type="tensor(int64)", shape=[1, 3, 640, 640], out_tensor=raw_ns)
        with self.assertRaises(ValueError):
            det_bad_dt.detect(img)

    def test_server_detector_facade_set_and_device_half_propagation(self):
        det = server_detector.set_detector_model("", backend="mock", device="cpu", half=False)
        self.assertIsInstance(det, MockDetector)
        self.assertIs(server_detector.get_model(), det)

        fake = _FakeDeviceDetector(device="cpu", half=False)
        server_detector._detector = fake
        img = np.zeros((64, 64, 3), dtype=np.uint8)
        server_detector.perform_detection(img, conf=0.35, iou=0.55, device="cuda", half=True)
        self.assertEqual(fake.device, "cuda")
        self.assertTrue(fake.half)
        self.assertIsNone(fake._session)
        self.assertEqual(fake.last_call, ("cuda", True, 0.35, 0.55))


if __name__ == "__main__":
    unittest.main()
