import importlib.util
import os
import pathlib
import sys
import tempfile
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from core.profiles import load_profile

_SPEC = importlib.util.spec_from_file_location(
    "detectstack_download_model",
    os.path.join(REPO_ROOT, "models", "download_model.py"),
)
download_model = importlib.util.module_from_spec(_SPEC)
sys.modules[_SPEC.name] = download_model
_SPEC.loader.exec_module(download_model)


class TestDownloadModel(unittest.TestCase):
    def test_yolox_requires_adapter(self):
        import io
        from contextlib import redirect_stdout
        out = io.StringIO()
        entry = download_model.MODEL_CATALOG["yolox_s"]
        with redirect_stdout(out):
            download_model.print_next_steps(entry, entry.filename, entry.labels_file, entry.filename)
        self.assertIn("custom BaseDetector", out.getvalue())
        self.assertNotIn("DETECTOR_BACKEND=onnx", out.getvalue())
        self.assertNotIn("Android Offline Import", out.getvalue())

    def test_catalog_entries_valid(self):
        self.assertIn("yolo11n", download_model.MODEL_CATALOG)
        self.assertIn("yolox_s", download_model.MODEL_CATALOG)
        for mid, entry in download_model.MODEL_CATALOG.items():
            self.assertEqual(mid, entry.model_id)
            self.assertTrue(entry.url.startswith("https://"))
            self.assertTrue(len(entry.license_name) > 0)
            prof = load_profile(entry.profile)
            self.assertTrue(len(prof.class_names) > 0)

    def test_write_label_file_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            path, created = download_model.write_label_file("generic_coco", tmpdir, "coco80.txt", force=False)
            self.assertTrue(created)
            with open(path, "r", encoding="utf-8") as f:
                lines = [ln.strip() for ln in f if ln.strip()]
            self.assertEqual(lines, load_profile("generic_coco").class_names)

            with open(path, "w", encoding="utf-8") as f:
                f.write("custom\n")
            _path2, created2 = download_model.write_label_file("generic_coco", tmpdir, "coco80.txt", force=False)
            self.assertFalse(created2)
            with open(path, "r", encoding="utf-8") as f:
                self.assertEqual(f.read().strip(), "custom")

    def test_download_file_atomic_verify_and_skip_existing(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            src = os.path.join(tmpdir, "src.pt")
            dst = os.path.join(tmpdir, "out", "model.pt")
            payload = b"PK\x03\x04" + b"X" * 2048
            with open(src, "wb") as f:
                f.write(payload)
            expected_sha = download_model.compute_sha256(src)
            url = pathlib.Path(src).as_uri()

            downloaded, digest = download_model.download_file(
                url=url,
                dest_path=dst,
                fmt="pt",
                min_bytes=1024,
                expected_sha256=expected_sha,
                force=False,
            )
            self.assertTrue(downloaded)
            self.assertEqual(digest, expected_sha)

            # Second call without force skips overwrite
            downloaded2, digest2 = download_model.download_file(
                url=url,
                dest_path=dst,
                fmt="pt",
                min_bytes=1024,
                expected_sha256=expected_sha,
                force=False,
            )
            self.assertFalse(downloaded2)
            self.assertEqual(digest2, expected_sha)

            # Mismatched SHA raises and cleans up .part file
            bad_dst = os.path.join(tmpdir, "out", "bad.pt")
            with self.assertRaises(ValueError):
                download_model.download_file(
                    url=url,
                    dest_path=bad_dst,
                    fmt="pt",
                    min_bytes=1024,
                    expected_sha256="0" * 64,
                    force=True,
                )
            self.assertFalse(os.path.exists(bad_dst))
            self.assertFalse(os.path.exists(bad_dst + ".part"))


if __name__ == "__main__":
    unittest.main()
