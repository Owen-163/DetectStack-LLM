"""Offline release regressions. No network, private weights, camera, or model service."""
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch

import numpy as np
import yaml

from core.contracts import AnalysisRequest, Detection, DetectionResult
from core.detectors import ONNXDetector, MockDetector, register_detector
from core.profiles import load_profile
from core.providers import MockProvider, OpenAICompatibleProvider, create_provider, register_provider
from core.providers.base import ProviderUnavailableError
from core.rules import RuleEvaluator
from examples.custom_detector.custom_detector_example import CustomDetectorExample


def result(name):
    return DetectionResult("fixture", 8, 8, [Detection("d", 0, name, .8, (0, 0, 4, 4))], 1)


def mixed_request():
    profile = load_profile("industrial_defect")
    res = MockDetector(profile.class_names).detect(np.zeros((8, 8, 3), np.uint8))
    return AnalysisRequest(res, RuleEvaluator.evaluate(res, profile), profile.profile_id,
                           profile.name, profile.class_display_names, profile.normal_classes,
                           language="en")


class AuditRegressionTests(unittest.TestCase):
    def test_ppe_context_is_not_a_violation(self):
        profile = load_profile("safety_ppe")
        for label in ("person", "unrecognized"):
            decision = RuleEvaluator.evaluate(result(label), profile)
            self.assertEqual((decision.status, decision.abnormal_detection_ids,
                              decision.requires_human_review), ("unknown", [], True))
        self.assertEqual(RuleEvaluator.evaluate(result("no_helmet"), profile).severity, "critical")
        self.assertEqual(RuleEvaluator.evaluate(result("helmet"), profile).status, "normal")

    def test_legacy_implicit_defect_class_preserved_but_unmapped_not_assumed(self):
        p = load_profile("industrial_defect")
        p.abnormal_classes.clear()
        self.assertEqual(RuleEvaluator.evaluate(result("scratch"), p).status, "abnormal")
        self.assertEqual(RuleEvaluator.evaluate(result("foreign_label"), p).status, "unknown")

    def test_explicit_class_id_is_authoritative(self):
        raw = {"classes": [{"id": 1, "name": "ok"}, {"id": 0, "name": "defect"}],
               "rules": {"normal_classes": ["ok"], "abnormal_classes": ["defect"]}}
        with tempfile.TemporaryDirectory() as td:
            p = Path(td, "fixture.yaml")
            p.write_text(yaml.safe_dump(raw), encoding="utf-8")
            self.assertEqual(load_profile("fixture", td).class_names, ["defect", "ok"])
            raw["classes"][0]["id"] = 0
            p.write_text(yaml.safe_dump(raw), encoding="utf-8")
            with self.assertRaises(ValueError):
                load_profile("fixture", td)

    def test_bad_profile_fails_early(self):
        for rules in ({"normal_classes": ["missing"]}, {"normal_classes": ["x"], "abnormal_classes": ["x"]},
                      {"no_detection": "bad"}, {"iou_threshold": 1.1}, {"confidence_threshold": float("nan")}):
            with self.subTest(rules=rules), tempfile.TemporaryDirectory() as td:
                Path(td, "fixture.yaml").write_text(
                    yaml.safe_dump({"classes": [{"id": 0, "name": "x"}], "rules": rules}), encoding="utf-8")
                with self.assertRaises(ValueError):
                    load_profile("fixture", td)

    def test_invalid_detector_outputs_do_not_become_observations(self):
        detector = ONNXDetector("unused", class_names=["ok", "scratch"])
        rows = np.array([[float("nan"), 10, 8, 8, .8, .1], [10, 10, -4, 8, .8, .1],
                         [900, 900, 2, 2, .8, .1], [20, 30, 3, 3, 1.5, .1]], np.float32)
        self.assertEqual(detector._decode_output(rows, 32, 32, .5, .45), [])

    def test_nms_is_class_specific_and_preserves_coordinates(self):
        d = ONNXDetector("unused", class_names=["a", "b"])
        x = np.array([[320, 160, 100, 80, .9, .1], [320, 160, 100, 80, .8, .1],
                      [320, 160, 100, 80, .15, .85]], dtype=np.float16)
        for arr in [x[None], x.T[None]]:
            out = d._decode_output(arr, 320, 240, .5, .45, 640, 320)
            self.assertEqual([b.class_name for b in out], ["a", "b"])
            self.assertEqual([b.bbox for b in out], [(135., 90., 185., 150.)] * 2)

    def test_model_spec_uses_actual_metadata(self):
        d = ONNXDetector("unused")
        d._session = SimpleNamespace(get_inputs=lambda: [SimpleNamespace(
            name="img", type="tensor(uint8)", shape=[1, 3, 320, 640])])
        spec = d.model_spec()
        self.assertEqual((spec.input_width, spec.input_height, spec.normalization), (640, 320, "0_255"))

    def test_synthetic_example_is_marked(self):
        self.assertTrue(CustomDetectorExample().detect(np.zeros((8, 8, 3), np.uint8)).is_mock)

    def test_mixed_source_is_explicit_in_prompt_and_analysis_limitations(self):
        req = mixed_request()
        endpoint = OpenAICompatibleProvider(model="toy-lora")
        with patch.object(endpoint, "_get_client") as client:
            call = client.return_value.chat.completions.create
            call.return_value = SimpleNamespace(choices=[SimpleNamespace(message=SimpleNamespace(content="sample"))])
            res = endpoint.analyze(req)
            self.assertIn("[MOCK INPUT]", call.call_args.kwargs["messages"][0]["content"])
            self.assertIn("[MOCK INPUT]", res.limitations[0])
            self.assertFalse(res.is_mock)  # provider provenance remains independent of detector provenance

    def test_explicit_errors_do_not_echo_provider_body(self):
        req = mixed_request()
        p = OpenAICompatibleProvider(model="local")
        with patch.object(p, "_get_client", side_effect=ValueError("fixture-only private detail")):
            analysis = p.analyze(req)
            self.assertEqual(analysis.error_code, "PROVIDER_UNAVAILABLE")
            with self.assertRaises(ProviderUnavailableError) as caught:
                list(p.stream_checked(req))
            self.assertNotIn("fixture-only", str(caught.exception))
            self.assertNotIn("fixture-only", str(list(p.stream(req))))
        self.assertEqual(list(MockProvider().stream_checked(req)), list(MockProvider().stream(req)))

    def test_reject_invalid_provider_config_and_non_callable_factories(self):
        for val in ("[1]", "not-json"):
            with self.assertRaises(ValueError):
                OpenAICompatibleProvider(model="local", extra_body_json=val)
        with self.assertRaises(ValueError):
            create_provider("openai_compatible", base_url="http://127.0.0.1/v1", model="")
        for reg in (register_detector, register_provider):
            with self.assertRaises(ValueError):
                reg("broken-audit-factory", None)
