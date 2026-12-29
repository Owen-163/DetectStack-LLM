"""Download public open-source pretrained object detection weights without bundling them in Git.

Never overwrites existing model files, label files, or `.env`.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
import hashlib
import os
import subprocess
import sys
import urllib.request

_MODELS_DIR = os.path.dirname(os.path.abspath(__file__))
_REPO_ROOT = os.path.dirname(_MODELS_DIR)
if _REPO_ROOT not in sys.path:
    sys.path.insert(0, _REPO_ROOT)

from core.profiles import load_profile


@dataclass(frozen=True)
class ModelEntry:
    model_id: str
    filename: str
    url: str
    fmt: str
    license_name: str
    profile: str
    labels_file: str
    min_bytes: int
    note: str


MODEL_CATALOG: dict[str, ModelEntry] = {
    "yolo11n": ModelEntry(
        model_id="yolo11n",
        filename="yolo11n.pt",
        url="https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11n.pt",
        fmt="pt",
        license_name="AGPL-3.0 / Ultralytics Enterprise",
        profile="generic_coco",
        labels_file="coco80.txt",
        min_bytes=1_000_000,
        note="Fastest COCO 80-class model. Export to .onnx for pure ONNXRuntime/Android (license terms still apply).",
    ),
    "yolo11s": ModelEntry(
        model_id="yolo11s",
        filename="yolo11s.pt",
        url="https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11s.pt",
        fmt="pt",
        license_name="AGPL-3.0 / Ultralytics Enterprise",
        profile="generic_coco",
        labels_file="coco80.txt",
        min_bytes=5_000_000,
        note="Higher-accuracy COCO 80-class model. Export to .onnx for pure ONNXRuntime/Android.",
    ),
    "yolov8n": ModelEntry(
        model_id="yolov8n",
        filename="yolov8n.pt",
        url="https://github.com/ultralytics/assets/releases/download/v8.3.0/yolov8n.pt",
        fmt="pt",
        license_name="AGPL-3.0 / Ultralytics Enterprise",
        profile="generic_coco",
        labels_file="coco80.txt",
        min_bytes=1_000_000,
        note="Lightweight YOLOv8 COCO 80-class checkpoint.",
    ),
    "yolov8s": ModelEntry(
        model_id="yolov8s",
        filename="yolov8s.pt",
        url="https://github.com/ultralytics/assets/releases/download/v8.3.0/yolov8s.pt",
        fmt="pt",
        license_name="AGPL-3.0 / Ultralytics Enterprise",
        profile="generic_coco",
        labels_file="coco80.txt",
        min_bytes=5_000_000,
        note="Balanced YOLOv8 COCO 80-class checkpoint.",
    ),
    "yolox_s": ModelEntry(
        model_id="yolox_s",
        filename="yolox_s.onnx",
        url="https://github.com/Megvii-BaseDetection/YOLOX/releases/download/0.1.1rc0/yolox_s.onnx",
        fmt="onnx",
        license_name="Apache-2.0",
        profile="generic_coco",
        labels_file="coco80.txt",
        min_bytes=5_000_000,
        note="Commercial-friendly Apache-2.0 ONNX checkpoint (requires a custom BaseDetector head adapter).",
    ),
}


def compute_sha256(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def verify_downloaded_file(
    path: str,
    fmt: str,
    min_bytes: int,
    expected_sha256: str | None = None,
) -> str:
    if not os.path.isfile(path):
        raise FileNotFoundError(f"Downloaded file not found: {path}")
    size = os.path.getsize(path)
    if size < min_bytes:
        raise ValueError(
            f"Downloaded file is unexpectedly small ({size} bytes < {min_bytes} bytes): {path}"
        )
    if fmt == "pt":
        with open(path, "rb") as f:
            header = f.read(4)
        if not (header.startswith(b"PK\x03\x04") or header.startswith(b"\x80")):
            raise ValueError(
                f"Downloaded .pt file does not have a valid PyTorch/ZIP header: {header!r}"
            )
    digest = compute_sha256(path)
    if expected_sha256 and digest.lower() != expected_sha256.strip().lower():
        raise ValueError(
            f"SHA-256 mismatch for {path}: expected {expected_sha256}, got {digest}"
        )
    return digest


def download_file(
    url: str,
    dest_path: str,
    fmt: str,
    min_bytes: int,
    expected_sha256: str | None = None,
    force: bool = False,
) -> tuple[bool, str]:
    """Download `url` to `dest_path` atomically. Returns `(downloaded, sha256)`."""
    if os.path.isfile(dest_path) and not force:
        digest = verify_downloaded_file(dest_path, fmt, min_bytes, expected_sha256)
        return False, digest

    os.makedirs(os.path.dirname(os.path.abspath(dest_path)), exist_ok=True)
    part_path = dest_path + ".part"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "DetectStack-LLM-Downloader/1.0"})
        with urllib.request.urlopen(req, timeout=120) as resp, open(part_path, "wb") as out:
            while True:
                chunk = resp.read(256 * 1024)
                if not chunk:
                    break
                out.write(chunk)
        digest = verify_downloaded_file(part_path, fmt, min_bytes, expected_sha256)
        os.replace(part_path, dest_path)
        return True, digest
    except Exception:
        if os.path.exists(part_path):
            os.remove(part_path)
        raise


def write_label_file(profile_id: str, output_dir: str, labels_filename: str, force: bool = False) -> tuple[str, bool]:
    """Generate a UTF-8 newline-separated label file from a profile YAML."""
    labels_dir = os.path.join(output_dir, "labels")
    os.makedirs(labels_dir, exist_ok=True)
    dest = os.path.join(labels_dir, labels_filename)
    if os.path.isfile(dest) and not force:
        return dest, False
    profile = load_profile(profile_id)
    with open(dest, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(profile.class_names) + "\n")
    return dest, True


def print_catalog() -> None:
    print("Available public pretrained models:\n")
    for entry in MODEL_CATALOG.values():
        print(f"  {entry.model_id:<10} [{entry.fmt:<4}]  {entry.license_name}")
        print(f"             URL: {entry.url}")
        print(f"             Note: {entry.note}")


def print_next_steps(entry: ModelEntry, weight_path: str, label_path: str, onnx_path: str | None) -> None:
    rel_weight = os.path.relpath(weight_path, _REPO_ROOT).replace("\\", "/")
    rel_labels = os.path.relpath(label_path, _REPO_ROOT).replace("\\", "/")
    active_model = os.path.relpath(onnx_path, _REPO_ROOT).replace("\\", "/") if onnx_path else rel_weight
    active_backend = "onnx" if active_model.endswith(".onnx") else "ultralytics"

    print("\n=== License Notice ===")
    print(f"Model: {entry.model_id} | Upstream License: {entry.license_name}")
    if "AGPL" in entry.license_name:
        print("Note: Exporting an AGPL-3.0 .pt checkpoint to .onnx does NOT remove upstream license terms.")

    print("\n=== Next Steps (your existing .env was NOT modified) ===")
    if entry.model_id == "yolox_s":
        print("YOLOX requires a custom BaseDetector adapter for preprocessing and decoding.")
        print("See docs/model-integration.md. The built-in server and Android decoders are incompatible.")
        return
    print("1) Web / Server (.env):")
    print(f"   DOMAIN_PROFILE={entry.profile}")
    print(f"   DETECTOR_BACKEND={active_backend}")
    print(f"   MODEL_PATH={active_model}")
    print("   python apps/server/app.py")

    print("\n2) Desktop Workstation:")
    print(f"   # Set DOMAIN_PROFILE={entry.profile} in .env before launching the desktop GUI.")
    print(f"   python apps/desktop/gui.py   # Click '选择模型' and pick {active_model}")

    print("\n3) PC / USB Camera Edge (CLI flags, NOT .env):")
    print(f"   python edge/pc/live_camera.py --backend {active_backend} --model {active_model} --profile {entry.profile} --camera 0")

    print("\n4) Raspberry Pi Edge (CLI flags, NOT .env):")
    print(f"   python edge/raspberry_pi/detect_auto.py --backend {active_backend} --model {active_model} --profile {entry.profile} --camera 0")

    if onnx_path:
        print("\n5) Android Offline Import:")
        print(f"   Import model:  {active_model}")
        print(f"   Import labels: {rel_labels}")
    elif entry.fmt == "pt":
        print("\n5) Export to ONNX (for pure ONNX Runtime / Android):")
        print('   pip install -e ".[ultralytics]"')
        print("   pip install onnx onnxslim")
        print(f"   python models/export_onnx.py --weights {rel_weight} --imgsz 640")
        print(f"   Android labels ready at: {rel_labels}")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Download public open-source detection weights")
    parser.add_argument("--list", action="store_true", help="List available public models and exit")
    parser.add_argument("--model", choices=sorted(MODEL_CATALOG.keys()), help="Model ID to download")
    parser.add_argument("--output-dir", default=_MODELS_DIR, help="Directory to store downloaded weights")
    parser.add_argument("--export-onnx", action="store_true", help="Export downloaded .pt weight to .onnx")
    parser.add_argument("--imgsz", type=int, default=640, help="Input image size for ONNX export")
    parser.add_argument("--sha256", default="", help="Optional expected SHA-256 checksum")
    parser.add_argument("--force", action="store_true", help="Overwrite existing model/label/onnx files")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    if args.list:
        print_catalog()
        return 0
    if not args.model:
        print_catalog()
        print("\nSpecify --model <id> to download a weight.", file=sys.stderr)
        return 1

    entry = MODEL_CATALOG[args.model]
    dest_path = os.path.join(args.output_dir, entry.filename)
    print(f"Downloading {entry.model_id} from {entry.url} ...")
    downloaded, digest = download_file(
        url=entry.url,
        dest_path=dest_path,
        fmt=entry.fmt,
        min_bytes=entry.min_bytes,
        expected_sha256=args.sha256 or None,
        force=args.force,
    )
    status = "Downloaded" if downloaded else "Skipped existing file"
    print(f"{status}: {dest_path} (sha256={digest})")

    label_path, label_created = write_label_file(entry.profile, args.output_dir, entry.labels_file, force=args.force)
    print(f"{'Generated' if label_created else 'Kept existing'} labels: {label_path}")

    onnx_path: str | None = dest_path if entry.fmt == "onnx" else None
    if args.export_onnx and entry.fmt == "pt":
        candidate_onnx = os.path.splitext(dest_path)[0] + ".onnx"
        if os.path.isfile(candidate_onnx) and not args.force:
            print(f"Skipped existing ONNX file: {candidate_onnx}")
            onnx_path = candidate_onnx
        else:
            export_script = os.path.join(_MODELS_DIR, "export_onnx.py")
            cmd = [sys.executable, export_script, "--weights", dest_path, "--imgsz", str(args.imgsz)]
            print(f"Exporting ONNX: {' '.join(cmd)}")
            try:
                subprocess.run(cmd, check=True)
            except (subprocess.CalledProcessError, FileNotFoundError) as exc:
                print(
                    "\nONNX export failed. Make sure optional dependencies are installed:\n"
                    '  pip install -e ".[ultralytics]"\n'
                    "  pip install onnx onnxslim\n"
                    f"Details: {exc}",
                    file=sys.stderr,
                )
                return 1
            if os.path.isfile(candidate_onnx):
                onnx_path = candidate_onnx

    print_next_steps(entry, dest_path, label_path, onnx_path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
