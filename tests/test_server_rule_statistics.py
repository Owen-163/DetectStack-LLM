"""Regressions for rule-derived normal/abnormal/unknown report statistics."""
import os
import sys
import unittest
from dataclasses import replace
from unittest.mock import patch

import numpy as np
from fastapi.testclient import TestClient

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
for path in (ROOT, os.path.join(ROOT, "apps", "server")):
    if path not in sys.path:
        sys.path.insert(0, path)
os.environ["DETECTOR_BACKEND"] = "mock"
os.environ["LLM_PROVIDER"] = "mock"

import app as server
from core.contracts.models import Detection, DetectionResult
from core.profiles import load_profile
from core.rules import RuleEvaluator
from test_server_release_audit import pdf_text, sse


def observation(name, confidence=.98):
    return {"class": name, "confidence": confidence, "box": [1, 1, 10, 10]}


def rule_for(names, profile):
    detections = [Detection(str(i), i, name, .98, (1, 1, 10, 10)) for i, name in enumerate(names)]
    return RuleEvaluator.evaluate(DetectionResult("fixture", 32, 32, detections, 1), profile)


class MiniClip:
    def __init__(self):
        self.frames = iter([np.zeros((32, 32, 3), dtype=np.uint8)] * 2)
        self.released = False

    def isOpened(self): return True

    def get(self, key):
        return {server.cv2.CAP_PROP_FPS: 100, server.cv2.CAP_PROP_FRAME_COUNT: 2,
                server.cv2.CAP_PROP_FRAME_WIDTH: 32, server.cv2.CAP_PROP_FRAME_HEIGHT: 32}[key]

    def read(self):
        frame = next(self.frames, None)
        return frame is not None, frame

    def release(self): self.released = True


class RuleStatisticsTests(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(server.app)
        self.fonts = patch.object(server, "_resolve_pdf_fonts", return_value=(None, None))
        self.fonts.start()

    def tearDown(self):
        self.fonts.stop()
        self.client.close()

    def pdf(self, route, payload):
        response = self.client.post("/api/" + route, json=payload)
        self.assertEqual(response.status_code, 200)
        return pdf_text(response.content)

    def test_single_and_batch_pdf_count_neutral_without_false_warning(self):
        fixtures = [
            ("safety_ppe", ["person"], "unknown", 0, 0, 1),
            ("safety_ppe", ["helmet", "person", "unmapped", "person"], "unknown", 1, 0, 3),
            ("safety_ppe", ["helmet", "no_helmet", "person", "unmapped"], "abnormal", 1, 1, 2),
            ("generic_coco", ["unmapped"], "unknown", 0, 0, 1),
            ("generic_coco", ["person"], "normal", 1, 0, 0),
            ("safety_ppe", [], "unknown", 0, 0, 0),
        ]
        for profile_id, names, status, normal, abnormal, unknown in fixtures:
            with self.subTest(profile=profile_id, names=names):
                rule = rule_for(names, load_profile(profile_id))
                self.assertEqual((rule.status, len(rule.normal_detection_ids), len(rule.abnormal_detection_ids)),
                                 (status, normal, abnormal))
                payload = {"profile": profile_id, "image": "", "time_ms": 1, "advice": "",
                           "detections": [observation(n) for n in names]}
                for route, body in (("export-pdf", payload), ("batch-export-pdf", {"results": [payload]})):
                    text = self.pdf(route, body)
                    self.assertIn(f"Status: {status}", text)
                    self.assertIn(f"Abnormal: {abnormal}, Normal: {normal}, Unknown: {unknown}", text)
                    if abnormal == 0:
                        self.assertNotIn("High-confidence alert:", text)
                    if status == "unknown":
                        self.assertNotIn("Routine monitoring notes for normal detection results", text)
                        self.assertNotIn("All detected targets matched normal classes", text)
                if "no_helmet" in names:
                    single = self.pdf("export-pdf", payload)
                    self.assertIn("1 abnormal detections", single)
                    self.assertNotIn("abnormal detections \\(no_helmet, person", single)

    def test_video_pdf_and_text_weighted_class_counts_match_rules(self):
        stats = {"helmet": 2, "no_helmet": 1, "person": 4, "unmapped": 3}
        profile = load_profile("safety_ppe")
        decision = rule_for([n for n, count in stats.items() for _ in range(count)], profile)
        self.assertEqual((decision.status, decision.severity), ("abnormal", "critical"))
        d, summary, _, ai = server.build_video_analysis(
            stats, {n: [.98] * count for n, count in stats.items()}, {}, 2, 1, 10, 32, 32, .2, profile)
        self.assertEqual((d["status"], d["severity"]), (decision.status, decision.severity))
        self.assertIn("正常 2", summary)
        self.assertIn("异常 1", summary)
        self.assertIn("中性/待定 7", summary)
        self.assertEqual([row["class"] for row in ai], ["no_helmet"])
        payload = {"profile": profile.profile_id, "filename": "fixture.mp4", "duration": .2,
                   "total_frames": 2, "stats": stats, "keyframes": {}}
        text = self.pdf("video-export-pdf", payload)
        self.assertIn("abnormal / critical", text)
        self.assertIn("Abnormal classes: 1", text)
        self.assertIn("Abnormal: 1, Normal: 2, Unknown: 7", text)
        self.assertIn("20.0%", text)

    def test_unknown_only_video_never_becomes_violation_or_all_normal(self):
        stats = {"person": 2, "unmapped": 3, "no_helmet": 0}
        for profile_id in ("safety_ppe", "industrial_defect"):
            profile = load_profile(profile_id)
            decision, summary, _, ai = server.build_video_analysis(stats, {}, {}, 2, 1, 10, 32, 32, .2, profile)
            self.assertEqual(decision["status"], "unknown")
            self.assertEqual(ai, [])
            self.assertIn("中性/待定 5", summary)
            self.assertNotIn("均属于当前配置定义的正常类别", summary)
            text = self.pdf("video-export-pdf", {"profile": profile_id, "filename": "fixture.mp4",
                "duration": .2, "total_frames": 2, "stats": stats, "keyframes": {}})
            self.assertIn("unknown / info", text)
            self.assertIn("Abnormal classes: 0", text)
            self.assertIn("Abnormal: 0, Normal: 0, Unknown: 5", text)

    def test_video_sse_partitions_keyframes_and_ai_without_dropping_neutral(self):
        profile = load_profile("safety_ppe")
        for names in (["helmet", "person", "unmapped", "no_helmet"], ["person"]):
            cap = MiniClip()
            captured = []
            def fake_stream(rows, question="", mode="quick"):
                captured.extend(rows)
                yield "", "fixture advice"

            with patch.object(server.config, "PROFILE", profile), \
                 patch.object(server.cv2, "VideoCapture", return_value=cap), \
                 patch.object(server, "perform_detection", return_value=([observation(n) for n in names], 1)), \
                 patch.object(server, "generate_advice_stream", side_effect=fake_stream):
                response = self.client.post("/api/video-detect",
                    files={"video": ("fixture.mp4", b"placeholder", "video/mp4")}, data={"interval": 1})
            self.assertEqual(response.status_code, 200)
            events = sse(response)
            done = events[-1]
            self.assertEqual(done["type"], "done")
            self.assertTrue(cap.released)
            rule = rule_for(names * 2, profile)
            self.assertEqual(done["rule_decision"]["status"], rule.status)
            a, n = len(rule.abnormal_detection_ids), len(rule.normal_detection_ids)
            expected = {"normal": n, "abnormal": a, "unknown": len(names) * 2 - a - n}
            self.assertEqual(done["category_counts"], expected)
            self.assertEqual([e for e in events if e["type"] == "frame"][-1]["category_counts"], expected)
            self.assertEqual(set(done["keyframes"]), {"no_helmet"} if a else set())
            self.assertEqual([r["class"] for r in captured], ["no_helmet"] if a else [])
            self.assertEqual(done["analysis_status"], "complete" if a else "not_requested")
            self.assertEqual(done["class_statuses"]["person"], "unknown")
            self.assertEqual(done["stats"]["person"], 2)

    def test_video_advice_fallback_filters_to_known_abnormal_classes(self):
        profile = load_profile("safety_ppe")
        with patch.object(server.config, "PROFILE", profile), \
             patch("agent.generate_advice", return_value="fixture") as generate:
            response = self.client.post("/api/video-advice", json={
                "stats": {"person": 3, "no_helmet": "2", "unmapped": 1, "no_vest": 0},
                "class_confidences": {"no_helmet": .83}})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(generate.call_args.args[0], [{"class": "no_helmet", "confidence": .83}])

    def test_video_summary_english_unknown_not_all_normal(self):
        profile = replace(load_profile("generic_coco"), analysis_language="en")
        decision, summary, _, ai = server.build_video_analysis(
            {"person": 4, "unmapped": 1}, {}, {}, 1, 1, 10, 32, 32, .1, profile)
        self.assertEqual(decision["status"], "unknown")
        self.assertIn("Abnormal: 0, Normal: 4, Unknown: 1", summary)
        self.assertIn("Normal share: 80.0%", summary)
        self.assertNotIn("All detected targets matched normal classes", summary)
        self.assertEqual(ai, [])

    def test_class_policy_edge_cases_match_evaluator(self):
        base = load_profile("safety_ppe")
        fixtures = [
            (replace(base, abnormal_classes=set()), ["no_helmet", "person", "helmet"]),
            (replace(base, abnormal_classes=set(), normal_classes=set()), ["no_helmet", "person", "helmet"]),
            (replace(base, normal_classes={"no_helmet", "helmet"}), ["no_helmet", "helmet", "unmapped"]),
        ]
        for profile, names in fixtures:
            with self.subTest(profile=profile.profile_id, normal=profile.normal_classes):
                expected = rule_for(names, profile)
                result, summary, _, ai = server.build_video_analysis(
                    {n: 1 for n in names}, {}, {}, 1, 1, 10, 32, 32, .1, profile)
                self.assertEqual((result["status"], result["severity"]), (expected.status, expected.severity))
                self.assertEqual([r["class"] for r in ai],
                                 [name for i, name in enumerate(names) if str(i) in expected.abnormal_detection_ids])
                self.assertIn(f"异常 {len(expected.abnormal_detection_ids)}", summary)


if __name__ == "__main__":
    unittest.main()
