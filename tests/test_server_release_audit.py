"""Offline regression checks for release-audit report and REST/SSE contracts."""
from __future__ import annotations

import base64
import io
import json
import os
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

from PIL import Image
from pdf_test_helpers import extract_pdf_text as pdf_text
from fastapi.testclient import TestClient

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT / "apps" / "server"), str(ROOT)]
os.environ.update(DETECTOR_BACKEND="mock", LLM_PROVIDER="mock", DOMAIN_PROFILE="cucumber_disease")
import app as server
import agent
from core.profiles import load_profile
from core.providers.openai_compatible import OpenAICompatibleProvider


def sse(response):
    return [json.loads(line[6:]) for line in response.text.splitlines() if line.startswith("data: ")]


class ServerReleaseAudit(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(server.app)
        image = io.BytesIO()
        Image.new("RGB", (24, 24), "gray").save(image, format="PNG")
        self.image = ("small.png", image.getvalue(), "image/png")

    def tearDown(self):
        self.client.close()

    def test_numbered_report_sections_keep_positions_and_decimal_values(self):
        headings = ["Overview", "Scene Context", "Risk Assessment", "Recommended Actions"]
        src = "1. Overview: detection at 0.93.\n3. Alternate risk wording: verify.\n4. Recommended Actions: review."
        self.assertEqual(server.parse_advice_modules("1.概述：甲\n2.分析：乙", ["概述", "分析"], True), ["甲", "乙"])
        self.assertEqual(server.parse_advice_modules(src, headings, True),
                         ["detection at 0.93.", "N/A", "verify.", "review."])

    def test_cross_profile_v1_observations_export_with_same_rule(self):
        rr = self.client.post("/api/v1/inspect", files={"image": self.image}, data={"profile": "generic_coco"}).json()
        self.assertEqual(rr["rule_decision"]["status"], "normal")
        payload = {"profile": rr["profile"], "image": "", "detections": rr["detection_result"]["detections"],
                   "time_ms": 1.0, "advice": rr["analysis"]["text"]}
        with patch.object(server, "_resolve_pdf_fonts", return_value=(None, None)):
            r = self.client.post("/api/export-pdf", json=payload)
            self.assertEqual(r.status_code, 200)
            self.assertIn("Status: normal", pdf_text(r.content))
            missing = self.client.post("/api/export-pdf", json={**payload, "profile": "absent-fixture"})
            self.assertEqual(missing.status_code, 404)

    def test_video_pdf_preserves_rule_severity_and_true_sampling_count(self):
        prof = load_profile("industrial_defect")
        stats = {"ok": 9, "crack": 1}
        dec, summary, _, _ = server.build_video_analysis(stats, {"ok": [0.9] * 9, "crack": [0.98]}, {}, 4, 3, 25, 32, 24, .16, prof)
        self.assertEqual(dec["severity"], "critical")
        self.assertIn("采样检测 2 帧", summary)
        with patch.object(server, "_resolve_pdf_fonts", return_value=(None, None)):
            payload = {"profile": prof.profile_id, "filename": "clip.avi", "duration": .16, "total_frames": 4,
                       "stats": stats, "keyframes": {}, "video_analysis": ""}
            result = self.client.post("/api/video-export-pdf", json=payload)
            self.assertEqual(result.status_code, 200)
            self.assertIn("abnormal / critical", pdf_text(result.content))
            self.assertIn("90.0%", pdf_text(result.content))

    def test_known_upstream_outage_is_not_successful_advice(self):
        provider = OpenAICompatibleProvider(model="fixture")
        with patch.object(provider, "_get_client", side_effect=TimeoutError("fixture")), patch.object(agent, "get_provider", return_value=provider):
            for path, opts in (("diagnose", {"files": {"image": self.image}}),
                               ("batch-diagnose", {"files": [("images", self.image)]}),
                               ("video-advice", {"json": {"stats": {"Healthy": 1}}})):
                with self.subTest(endpoint=path):
                    rr = self.client.post("/api/" + path, **opts)
                    self.assertEqual((rr.status_code, rr.json()["code"]), (503, "PROVIDER_UNAVAILABLE"))
            rr = self.client.post("/api/v1/inspect", files={"image": self.image})
            self.assertEqual((rr.status_code, rr.json()["analysis"]["error_code"]), (200, "PROVIDER_UNAVAILABLE"))
            events = sse(self.client.post("/api/diagnose-stream", files={"image": self.image}))
            self.assertEqual([e["type"] for e in events], ["detection", "error"])
            self.assertEqual(events[-1]["code"], "PROVIDER_UNAVAILABLE")

    def test_video_preserves_detections_if_only_advice_fails(self):
        import numpy as np

        class MiniClip:
            def __init__(self):
                self.frames = iter([np.zeros((32, 32, 3), dtype=np.uint8)])
                self.released = False

            def isOpened(self): return True
            def get(self, key): return {server.cv2.CAP_PROP_FPS: 100, server.cv2.CAP_PROP_FRAME_COUNT: 1,
                                        server.cv2.CAP_PROP_FRAME_WIDTH: 32, server.cv2.CAP_PROP_FRAME_HEIGHT: 32}[key]
            def read(self):
                frame = next(self.frames, None)
                return frame is not None, frame
            def release(self): self.released = True

        cap = MiniClip()
        provider = OpenAICompatibleProvider(model="fixture")
        with patch.object(server.cv2, "VideoCapture", return_value=cap), patch.object(
            provider, "_get_client", side_effect=TimeoutError("fixture")
        ), patch.object(agent, "get_provider", return_value=provider):
            events = sse(self.client.post("/api/video-detect", files={"video": ("fixture.mp4", b"fixture", "video/mp4")}))
        self.assertEqual([e["type"] for e in events], ["info", "frame", "warning", "done"])
        self.assertEqual(events[-1]["analysis_status"], "unavailable")
        self.assertTrue(events[-1]["stats"])
        self.assertTrue(cap.released)

    def test_confidence_and_iou_parameters_are_fractions(self):
        for key, value in (("conf", "1.1"), ("iou", "-0.1")):
            with self.subTest(key=key):
                response = self.client.post("/api/v1/inspect", files={"image": self.image}, data={key: value})
                self.assertEqual(response.status_code, 422)

    def test_small_upload_limits_at_and_above_threshold(self):
        size = len(self.image[1])
        with patch.object(server.config, "MAX_IMAGE_BYTES", size):
            self.assertEqual(self.client.post("/api/detect", files={"image": self.image}).status_code, 200)
        with patch.object(server.config, "MAX_IMAGE_BYTES", size - 1):
            for url in ("v1/inspect", "detect", "diagnose", "diagnose-stream"):
                resp = self.client.post("/api/" + url, files={"image": self.image})
                self.assertEqual((resp.status_code, resp.json()["code"]), (413, "IMAGE_TOO_LARGE"))
        files = [("images", self.image)] * 2
        with patch.object(server.config, "MAX_BATCH_FILES", 1):
            resp = self.client.post("/api/batch-diagnose", files=files)
            self.assertEqual((resp.status_code, resp.json()["code"]), (413, "TOO_MANY_IMAGES"))
        with patch.object(server.config, "MAX_BATCH_BYTES", size * 2 - 1):
            resp = self.client.post("/api/batch-diagnose", files=files)
            self.assertEqual((resp.status_code, resp.json()["code"]), (413, "BATCH_TOO_LARGE"))
        with patch.object(server.config, "MAX_VIDEO_BYTES", 3):
            resp = self.client.post("/api/video-detect", files={"video": ("a.mp4", b"four", "video/mp4")})
            self.assertEqual((resp.status_code, resp.json()["code"]), (413, "VIDEO_TOO_LARGE"))

    def test_client_and_server_provenance_stay_distinct(self):
        server_req = agent._legacy_to_request([], server_detection=True)
        self.assertTrue(server_req.detection_result.is_mock)
        client_req = agent._legacy_to_request([])
        self.assertEqual(client_req.detection_result.model_id, "client-observations")
        self.assertFalse(client_req.detection_result.is_mock)

    def test_pdf_uses_in_memory_images(self):
        orig = server.FPDF.image
        captured = []
        def record(pdf, source, *args, **kwargs):
            captured.append(source)
            return orig(pdf, source, *args, **kwargs)
        raw = base64.b64encode(self.image[1]).decode("ascii")
        with patch.object(server.FPDF, "image", record), patch.object(server, "_resolve_pdf_fonts", return_value=(None, None)):
            r = self.client.post("/api/export-pdf", json={"image": raw, "original_image": raw, "time_ms": 1, "advice": "", "detections": []})
        self.assertEqual(r.status_code, 200)
        self.assertEqual(len(captured), 2)
        self.assertTrue(all(isinstance(item, io.BytesIO) for item in captured))
