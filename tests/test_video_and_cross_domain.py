import json
import os
import sys
import tempfile
import unittest
from unittest.mock import patch
import cv2
import numpy as np

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SERVER_DIR = os.path.join(REPO_ROOT, "apps", "server")
for _p in (REPO_ROOT, SERVER_DIR):
    if _p not in sys.path:
        sys.path.insert(0, _p)

os.environ["DETECTOR_BACKEND"] = "mock"
os.environ["LLM_PROVIDER"] = "mock"

from fastapi.testclient import TestClient
from core.profiles import load_profile
import app as server_app
import config

ALL_PROFILES = (
    "cucumber_disease",
    "generic_coco",
    "industrial_defect",
    "safety_ppe",
    "drone_patrol",
    "custom_template",
)


def _create_dummy_mp4(path: str, num_frames: int = 4, fps: float = 4.0) -> str:
    fourcc = cv2.VideoWriter_fourcc(*"mp4v")
    writer = cv2.VideoWriter(path, fourcc, fps, (160, 120))
    if not writer.isOpened():
        avi_path = os.path.splitext(path)[0] + ".avi"
        fourcc = cv2.VideoWriter_fourcc(*"MJPG")
        writer = cv2.VideoWriter(avi_path, fourcc, fps, (160, 120))
        path = avi_path
    for i in range(num_frames):
        frame = np.full((120, 160, 3), i * 30, dtype=np.uint8)
        writer.write(frame)
    writer.release()
    return path


def _parse_sse_events(text: str) -> list[dict]:
    events: list[dict] = []
    for line in text.splitlines():
        if line.startswith("data: "):
            events.append(json.loads(line[6:]))
    return events


class TestVideoAndCrossDomain(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.client = TestClient(server_app.app)

    def test_all_six_profiles_empty_detection_returns_unknown_not_100_percent(self):
        ag_words = ("叶片", "病害", "减产", "浇水", "施肥", "植保")
        for pid in ALL_PROFILES:
            prof = load_profile(pid)
            decision, analysis_text, conf_stats, det_for_ai = server_app.build_video_analysis(
                stats={},
                class_confs={},
                abnormal_timeline={},
                frame_idx=4,
                interval=1,
                fps=4.0,
                width=320,
                height=240,
                duration=1.0,
                profile=prof,
            )
            self.assertEqual(decision["status"], "unknown", f"{pid} did not return unknown")
            self.assertTrue(decision["requires_human_review"], f"{pid} should require human review")
            self.assertEqual(conf_stats, {})
            self.assertEqual(det_for_ai, [])
            self.assertNotIn("100.0%", analysis_text)
            self.assertNotIn("叶片健康率", analysis_text)
            self.assertNotIn("状况优秀", analysis_text)
            if pid != "cucumber_disease":
                for w in ag_words:
                    self.assertNotIn(w, analysis_text, f"{pid} leaked agriculture term '{w}'")

    def test_video_detect_sse_empty_on_generic_coco(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            vid_path = _create_dummy_mp4(os.path.join(tmpdir, "empty.mp4"), num_frames=4, fps=4.0)
            with open(vid_path, "rb") as f:
                vid_bytes = f.read()

            coco_profile = load_profile("generic_coco")
            with (
                patch.object(config, "PROFILE", coco_profile),
                patch.object(config, "CLASS_CN", coco_profile.class_display_names),
                patch.object(config, "NORMAL_CLASSES", coco_profile.normal_classes),
                patch.object(server_app, "perform_detection", return_value=([], 5.0)),
            ):
                r = self.client.post(
                    "/api/video-detect",
                    files={"video": (os.path.basename(vid_path), vid_bytes, "video/mp4")},
                    data={"conf": "0.5", "interval": "1"},
                )
            self.assertEqual(r.status_code, 200)
            events = _parse_sse_events(r.text)
            done = next(e for e in events if e.get("type") == "done")
            self.assertEqual(done["rule_decision"]["status"], "unknown")
            self.assertNotIn("100.0%", done["video_analysis"])
            self.assertNotIn("叶片", done["video_analysis"])

    def test_video_detect_preserves_real_confidences_no_fake_09(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            vid_path = _create_dummy_mp4(os.path.join(tmpdir, "confs.mp4"), num_frames=2, fps=2.0)
            with open(vid_path, "rb") as f:
                vid_bytes = f.read()

            frame_outputs = [
                ([{"class": "scratch", "confidence": 0.62, "box": [10, 10, 50, 50]}], 4.0),
                ([{"class": "scratch", "confidence": 0.84, "box": [12, 12, 52, 52]}], 4.5),
            ]
            captured_dets = []

            def _fake_stream(dets, question="", mode="quick"):
                captured_dets.extend(dets)
                yield "thinking", "1. Overview: real confidence"

            ind_profile = load_profile("industrial_defect")
            with (
                patch.object(config, "PROFILE", ind_profile),
                patch.object(config, "CLASS_CN", ind_profile.class_display_names),
                patch.object(config, "NORMAL_CLASSES", ind_profile.normal_classes),
                patch.object(server_app, "perform_detection", side_effect=frame_outputs),
                patch.object(server_app, "generate_advice_stream", side_effect=_fake_stream),
            ):
                r = self.client.post(
                    "/api/video-detect",
                    files={"video": (os.path.basename(vid_path), vid_bytes, "video/mp4")},
                    data={"conf": "0.5", "interval": "1"},
                )
            self.assertEqual(r.status_code, 200)
            events = _parse_sse_events(r.text)
            done = next(e for e in events if e.get("type") == "done")
            self.assertEqual(done["confidence_aggregation"], "max")
            self.assertAlmostEqual(done["confidence_stats"]["scratch"]["max"], 0.84, places=3)
            self.assertAlmostEqual(done["confidence_stats"]["scratch"]["mean"], 0.73, places=3)
            self.assertEqual(done["confidence_stats"]["scratch"]["count"], 2)
            self.assertEqual(len(captured_dets), 1)
            self.assertAlmostEqual(captured_dets[0]["confidence"], 0.84, places=3)
            self.assertNotAlmostEqual(captured_dets[0]["confidence"], 0.9, places=2)

    def test_video_advice_empty_stats_does_not_fabricate_healthy(self):
        captured = []

        def _fake_generate(dets, user_question="", mode="quick"):
            captured.extend(dets)
            return "status=unknown"

        with patch("agent.generate_advice", side_effect=_fake_generate):
            r = self.client.post("/api/video-advice", json={"stats": {}, "mode": "quick"})
        self.assertEqual(r.status_code, 200)
        self.assertEqual(captured, [])


if __name__ == "__main__":
    unittest.main()
