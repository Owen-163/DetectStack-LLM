import os
import sys
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from core.contracts import Detection, DetectionResult, ModelSpec
from core.profiles import load_profile
from core.rules import RuleEvaluator


class TestContractsAndRules(unittest.TestCase):
    def setUp(self):
        self.profile = load_profile("cucumber_disease")

    def test_no_detection_returns_unknown(self):
        res = DetectionResult(
            model_id="test",
            image_width=640,
            image_height=480,
            detections=[],
            inference_ms=2.0,
        )
        decision = RuleEvaluator.evaluate(res, self.profile)
        self.assertEqual(decision.status, "unknown")
        self.assertTrue(decision.requires_human_review)

    def test_normal_class_returns_normal(self):
        res = DetectionResult(
            model_id="test",
            image_width=640,
            image_height=480,
            detections=[Detection("d1", 4, "Healthy", 0.95, (10, 10, 100, 100))],
            inference_ms=3.0,
        )
        decision = RuleEvaluator.evaluate(res, self.profile)
        self.assertEqual(decision.status, "normal")
        self.assertFalse(decision.requires_human_review)

    def test_abnormal_class_returns_abnormal_and_severity(self):
        res = DetectionResult(
            model_id="test",
            image_width=640,
            image_height=480,
            detections=[Detection("d1", 0, "Black_rot", 0.91, (10, 10, 100, 100))],
            inference_ms=3.0,
        )
        decision = RuleEvaluator.evaluate(res, self.profile)
        self.assertEqual(decision.status, "abnormal")
        self.assertEqual(decision.severity, "critical")
        self.assertEqual(decision.abnormal_detection_ids, ["d1"])

    def test_model_spec_serialization(self):
        spec = ModelSpec(model_id="m1", backend="onnx", classes=["a", "b"])
        d = spec.to_dict()
        self.assertEqual(d["backend"], "onnx")
        self.assertEqual(d["classes"], ["a", "b"])

    def test_english_rule_summaries(self):
        en_profile = load_profile("cucumber_disease")
        en_profile.analysis_language = "en"
        abn = RuleEvaluator.evaluate(
            DetectionResult("t", 100, 100, [Detection("d1", 0, "Black_rot", 0.9, (0, 0, 10, 10))], 1.0),
            en_profile,
        )
        self.assertIn("Detected 1 abnormal target(s)", abn.summary)
        self.assertIn("Black Rot", abn.summary)

        norm = RuleEvaluator.evaluate(
            DetectionResult("t", 100, 100, [Detection("d1", 4, "Healthy", 0.95, (0, 0, 10, 10))], 1.0),
            en_profile,
        )
        self.assertEqual(norm.summary, "Detected 1 normal target(s).")


if __name__ == "__main__":
    unittest.main()
