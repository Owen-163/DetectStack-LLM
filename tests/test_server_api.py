import io
import os
import sys
import unittest
import zlib
from unittest.mock import patch
from PIL import Image

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SERVER_DIR = os.path.join(REPO_ROOT, "apps", "server")
for _p in (REPO_ROOT, SERVER_DIR):
    if _p not in sys.path:
        sys.path.insert(0, _p)

os.environ["DETECTOR_BACKEND"] = "mock"
os.environ["LLM_PROVIDER"] = "mock"
os.environ["DOMAIN_PROFILE"] = "cucumber_disease"

from fastapi.testclient import TestClient
import app as server_app


from pdf_test_helpers import extract_pdf_text as _extract_pdf_text


class TestServerAPI(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.client = TestClient(server_app.app)

    def test_home_and_hero_image(self):
        r = self.client.get("/")
        self.assertEqual(r.status_code, 200)
        self.assertIn("DetectStack-LLM", r.text)

        img = self.client.get("/images/hero_bg.jpg")
        self.assertEqual(img.status_code, 200)

    def test_health_endpoint_exposes_profile_metadata(self):
        r = self.client.get("/api/health")
        self.assertEqual(r.status_code, 200)
        data = r.json()
        self.assertEqual(data["status"], "ok")
        self.assertEqual(data["service"], "detectstack_llm")
        self.assertEqual(data["profile"], "cucumber_disease")
        self.assertEqual(data["detector_backend"], "mock")
        self.assertEqual(data["provider_name"], "mock")
        self.assertTrue(data["mock_mode"])
        self.assertIn("normal_classes", data)
        self.assertEqual(data["no_detection_status"], "unknown")
        self.assertEqual(len(data["report_sections"]), 7)

    def test_v1_inspect_with_mock_pipeline(self):
        buf = io.BytesIO()
        Image.new("RGB", (320, 240), (30, 160, 60)).save(buf, format="PNG")
        buf.seek(0)
        r = self.client.post(
            "/api/v1/inspect",
            files={"image": ("sample.png", buf.getvalue(), "image/png")},
            data={"conf": "0.5", "mode": "quick"},
        )
        self.assertEqual(r.status_code, 200)
        body = r.json()
        self.assertEqual(body["schema_version"], "1.0")
        self.assertEqual(body["detection_result"]["model_id"], "mock-detector-v1")
        self.assertTrue(body["analysis"]["is_mock"])
        self.assertIn("status", body["rule_decision"])

    def test_empty_uploads(self):
        empty = {"image": ("empty.png", b"", "image/png")}
        for route in ("v1/inspect", "detect", "diagnose"):
            with self.subTest(route=route):
                self.assertIn("error", self.client.post("/api/" + route, files=empty).json())
        resp = self.client.post("/api/diagnose-stream", files=empty)
        self.assertIn('"type": "error"', resp.text)

    def test_zero_interval_rejected(self):
        resp = self.client.post("/api/video-detect", files={"video": ("clip.mp4", b"x")}, data={"interval": 0})
        self.assertEqual(resp.status_code, 422)

    @staticmethod
    def _sample():
        buf = io.BytesIO()
        Image.new("RGB", (20, 20)).save(buf, "PNG")
        return ("test.png", buf.getvalue(), "image/png")

    def test_unavailable_detector_reports_errors(self):
        with patch.object(server_app, "get_detector", side_effect=FileNotFoundError()):
            self.assertEqual(self.client.get("/api/health").status_code, 503)
        with patch.object(server_app, "perform_detection", side_effect=FileNotFoundError("missing")):
            result = self.client.post("/api/diagnose-stream", files={"image": self._sample()})
            self.assertIn('"type": "error"', result.text)
            batch = self.client.post("/api/batch-diagnose", files={"images": self._sample()})
            self.assertEqual(batch.json()["results"][0]["code"], "MODEL_NOT_CONFIGURED")

    def test_batch_keeps_confidences_per_image(self):
        outputs = [([{"class": "Esca", "confidence": c, "box": [1, 1, 10, 10]}], 1) for c in (0.93, 0.98)]
        def explain(dets, *args, **kwargs):
            yield "", str(dets[0]["confidence"])
        with patch.object(server_app, "perform_detection", side_effect=outputs), patch.object(
            server_app, "generate_advice_stream", side_effect=explain
        ):
            result = self.client.post("/api/batch-diagnose", files=[("images", self._sample())] * 2)
        self.assertEqual([r["advice"] for r in result.json()["results"]], ["0.93", "0.98"])

    def test_v1_inspect_invalid_image(self):
        r = self.client.post(
            "/api/v1/inspect",
            files={"image": ("bad.png", b"not-an-image", "image/png")},
            data={"conf": "0.5", "mode": "quick"},
        )
        self.assertEqual(r.status_code, 200)
        self.assertEqual(r.json().get("code"), "INVALID_IMAGE")

    def test_export_pdf_endpoint_unicode_font_embedded(self):
        payload = {
            "detections": [{"class": "Leaf_blight", "confidence": 0.91}],
            "time_ms": 12.0,
            "advice": "1. Overview: Test\n2. Notes: Demo",
            "thinking": "",
            "mode": "quick",
            "image": "",
            "original_image": "",
        }
        r = self.client.post("/api/export-pdf", json=payload)
        self.assertEqual(r.status_code, 200)
        self.assertTrue(r.content.startswith(b"%PDF"))
        self.assertGreater(len(r.content), 1000)
        if r.headers.get("X-PDF-Font-Fallback") != "helvetica-ascii":
            self.assertIn(b"/ToUnicode", r.content)

    def test_export_pdf_generic_class_names(self):
        payload = {
            "detections": [{"class": "person", "confidence": 0.92}],
            "time_ms": 8.5,
            "advice": "1. Summary: Person detected\n2. Notes: Review",
            "thinking": "",
            "image": "",
            "original_image": "",
        }
        r = self.client.post("/api/export-pdf", json=payload)
        self.assertEqual(r.status_code, 200)
        self.assertTrue(r.content.startswith(b"%PDF"))

    def test_pdf_stream_extractor_preserves_compressed_trailing_cr(self):
        # Adler-32 checksum makes this compressed fixture end with a literal CR.
        # The old stream regex consumed that byte as part of a CRLF delimiter.
        raw = b"BT (fixture marker 119) Tj ET\n"
        compressed = zlib.compress(raw)
        self.assertEqual(compressed[-1:], b"\r")
        header = f"<< /Length {len(compressed)} /Filter /FlateDecode >>\n".encode()
        pdf = b"%PDF-1.4\n1 0 obj\n" + header + b"stream\n" + compressed + b"\nendstream\nendobj\n"
        self.assertEqual(_extract_pdf_text(pdf), raw.decode("latin-1"))

    def test_pdf_stream_extractor_honors_length_and_rejects_truncation(self):
        raw = b"BT (fixture) Tj ET\nendstream\nmore"
        header = f"<< /Length {len(raw)} >>\n".encode()
        pdf = b"%PDF-1.4\n1 0 obj\n" + header + b"stream\n" + raw + b"\nendstream\nendobj\n"
        self.assertEqual(_extract_pdf_text(pdf), raw.decode("latin-1"))
        compressed = zlib.compress(raw)[:-1]
        header = f"<< /Length {len(compressed)} /Filter /FlateDecode >>\n".encode()
        pdf = b"%PDF-1.4\n1 0 obj\n" + header + b"stream\n" + compressed + b"\nendstream\nendobj\n"
        with self.assertRaises((ValueError, zlib.error)):
            _extract_pdf_text(pdf)

    def test_pdf_endpoints_readable_ascii_fallback_without_system_fonts(self):
        single_payload = {
            "detections": [{"class": "Leaf_blight", "confidence": 0.91}],
            "time_ms": 12.0,
            "advice": "1. Overview: Test\n2. Notes: Demo",
            "thinking": "",
            "image": "",
            "original_image": "",
        }
        batch_payload = {"results": [single_payload]}
        video_payload = {
            "filename": "demo.mp4",
            "duration": 10.0,
            "total_frames": 300,
            "stats": {"Leaf_blight": 4, "Healthy": 6},
            "keyframes": {},
            "advice": "1. Overview: Test\n2. Notes: Demo",
            "video_analysis": "Summary line",
        }
        with patch.object(server_app, "_resolve_pdf_fonts", return_value=(None, None)):
            for endpoint, payload, expected_tokens in (
                ("/api/export-pdf", single_payload, ("DetectStack-LLM", "Detection Results", "Leaf_blight", "91.0%")),
                ("/api/batch-export-pdf", batch_payload, ("DetectStack-LLM", "Batch", "Leaf_blight", "91.0%")),
                ("/api/video-export-pdf", video_payload, ("DetectStack-LLM", "Video", "Leaf_blight", "60.0%")),
            ):
                r = self.client.post(endpoint, json=payload)
                self.assertEqual(r.status_code, 200, f"{endpoint} failed without fonts")
                self.assertTrue(r.content.startswith(b"%PDF"))
                self.assertEqual(r.headers.get("X-PDF-Font-Fallback"), "helvetica-ascii")
                extracted = _extract_pdf_text(r.content)
                for tok in expected_tokens:
                    self.assertIn(tok, extracted, f"{endpoint} missing readable token '{tok}' in fallback PDF")
                self.assertNotIn("???", extracted, f"{endpoint} contains garbled '???' text in fallback PDF")

    def test_pdf_empty_detections_report_unknown_not_normal(self):
        single_payload = {
            "detections": [],
            "time_ms": 10.0,
            "advice": "",
            "image": "",
            "original_image": "",
        }
        video_payload = {
            "filename": "empty.mp4",
            "duration": 5.0,
            "total_frames": 20,
            "stats": {},
            "keyframes": {},
            "advice": "",
            "video_analysis": "",
        }
        with patch.object(server_app, "_resolve_pdf_fonts", return_value=(None, None)):
            rs = self.client.post("/api/export-pdf", json=single_payload)
            self.assertEqual(rs.status_code, 200)
            ts = _extract_pdf_text(rs.content)
            self.assertIn("unknown", ts.lower())
            self.assertNotIn("normal state", ts.lower())

            rv = self.client.post("/api/video-export-pdf", json=video_payload)
            self.assertEqual(rv.status_code, 200)
            tv = _extract_pdf_text(rv.content)
            self.assertIn("unknown", tv.lower())
            self.assertNotIn("100.0%", tv)

    def test_v1_profiles_and_per_request_profile_override(self):
        r = self.client.get("/api/v1/profiles")
        self.assertEqual(r.status_code, 200)
        data = r.json()
        self.assertEqual(data["active_profile"], "cucumber_disease")
        self.assertIn("mock", data["available_detectors"])
        self.assertIn("mock", data["available_providers"])
        ids = [p["id"] for p in data["profiles"]]
        self.assertIn("cucumber_disease", ids)
        self.assertIn("industrial_defect", ids)

        ok_override = self.client.post(
            "/api/v1/inspect",
            files={"image": self._sample()},
            data={"profile": "industrial_defect", "mode": "quick"},
        )
        self.assertEqual(ok_override.status_code, 200)
        ind_body = ok_override.json()
        self.assertEqual(ind_body["profile"], "industrial_defect")
        self.assertEqual(ind_body["detection_result"]["detections"][0]["class_name"], "scratch")
        self.assertEqual(ind_body["rule_decision"]["status"], "abnormal")
        self.assertIn("划痕", ind_body["analysis"]["summary"])

        coco_override = self.client.post(
            "/api/v1/inspect",
            files={"image": self._sample()},
            data={"profile": "generic_coco", "mode": "quick"},
        )
        self.assertEqual(coco_override.status_code, 200)
        coco_body = coco_override.json()
        self.assertEqual(coco_body["profile"], "generic_coco")
        self.assertEqual(coco_body["detection_result"]["detections"][0]["class_name"], "person")
        self.assertEqual(coco_body["rule_decision"]["status"], "normal")

        class _FixedWeightDetector:
            def model_spec(self):
                from core.contracts.models import ModelSpec
                return ModelSpec(model_id="fixed.onnx", backend="onnx", classes=["Black_rot", "Healthy"])

        with patch.object(server_app.detector_module if hasattr(server_app, "detector_module") else __import__("detector"), "get_detector", return_value=_FixedWeightDetector()):
            mismatch = self.client.post(
                "/api/v1/inspect",
                files={"image": self._sample()},
                data={"profile": "industrial_defect", "mode": "quick"},
            )
            self.assertEqual(mismatch.status_code, 409)
            self.assertEqual(mismatch.json()["code"], "PROFILE_MODEL_MISMATCH")

        missing = self.client.post(
            "/api/v1/inspect",
            files={"image": self._sample()},
            data={"profile": "no_such_profile", "mode": "quick"},
        )
        self.assertEqual(missing.status_code, 404)
        self.assertEqual(missing.json()["code"], "PROFILE_NOT_FOUND")

    def test_v1_samples_listing_serving_and_traversal_block(self):
        r = self.client.get("/api/v1/samples")
        self.assertEqual(r.status_code, 200)
        samples = r.json()["samples"]
        self.assertGreater(len(samples), 0)
        first = samples[0]
        img_resp = self.client.get(first["url"])
        self.assertEqual(img_resp.status_code, 200)
        self.assertGreater(len(img_resp.content), 100)

        bad_resp = self.client.get("/api/v1/samples/..%2F..%2FREADME.md")
        self.assertEqual(bad_resp.status_code, 404)
        bad_bslash = self.client.get("/api/v1/samples/..%5CREADME.md")
        self.assertEqual(bad_bslash.status_code, 404)

    def test_cors_local_demo_vs_production_policy(self):
        import config as server_config
        r_local = self.client.get("/api/health", headers={"Origin": "http://localhost:3000"})
        self.assertEqual(r_local.status_code, 200)
        self.assertEqual(r_local.headers.get("access-control-allow-origin"), "http://localhost:3000")
        self.assertIn("detector_loaded", r_local.json())

        r_evil = self.client.get("/api/health", headers={"Origin": "https://evil.example.com"})
        self.assertEqual(r_evil.status_code, 200)
        self.assertIsNone(r_evil.headers.get("access-control-allow-origin"))

        self.assertEqual(server_config.resolve_cors_policy("production", ""), ([], None))
        self.assertEqual(
            server_config.resolve_cors_policy("production", "https://app.example.com"),
            (["https://app.example.com"], None),
        )
        with self.assertRaises(ValueError):
            server_config.resolve_cors_policy("production", "*")
        with self.assertRaises(ValueError):
            server_config.resolve_cors_policy("production", "https://*.example.com")

    def test_v1_inspect_detector_value_error_returns_503(self):
        with patch.object(server_app, "detect_result", side_effect=ValueError("bad detector config")):
            r = self.client.post("/api/v1/inspect", files={"image": self._sample()}, data={"mode": "quick"})
            self.assertEqual(r.status_code, 503)
            self.assertEqual(r.json()["code"], "MODEL_NOT_CONFIGURED")

    def test_health_and_endpoints_report_invalid_provider_503(self):
        import agent as server_agent
        import config as server_config

        server_agent.reset_provider()
        try:
            with patch.object(server_config, "LLM_PROVIDER", "invalid_provider"):
                r_health = self.client.get("/api/health")
                self.assertEqual(r_health.status_code, 503)
                self.assertEqual(r_health.json()["code"], "PROVIDER_NOT_CONFIGURED")

                r_inspect = self.client.post(
                    "/api/v1/inspect",
                    files={"image": self._sample()},
                    data={"mode": "quick"},
                )
                self.assertEqual(r_inspect.status_code, 503)
                self.assertEqual(r_inspect.json()["code"], "PROVIDER_NOT_CONFIGURED")

                r_diag = self.client.post("/api/diagnose", files={"image": self._sample()})
                self.assertEqual(r_diag.status_code, 503)
                self.assertEqual(r_diag.json()["code"], "PROVIDER_NOT_CONFIGURED")

                r_batch = self.client.post("/api/batch-diagnose", files=[("images", self._sample())])
                self.assertEqual(r_batch.status_code, 503)
                self.assertEqual(r_batch.json()["code"], "PROVIDER_NOT_CONFIGURED")

                r_vadv = self.client.post("/api/video-advice", json={"stats": {"Black_rot": 1}, "mode": "quick"})
                self.assertEqual(r_vadv.status_code, 503)
                self.assertEqual(r_vadv.json()["code"], "PROVIDER_NOT_CONFIGURED")
        finally:
            server_agent.reset_provider()


if __name__ == "__main__":
    unittest.main()
