"""Raspberry Pi / edge auto-detection and capture script (cleaned & generalized).

Displays real model confidence values only. Optional HSV pre-filter can be enabled
with `--enable-hsv-prefilter` to save CPU on plant/leaf inspection workloads.
"""

from __future__ import annotations

import argparse
import os
import sys
import time
import cv2
import numpy as np

_REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
if _REPO_ROOT not in sys.path:
    sys.path.insert(0, _REPO_ROOT)

from core.detectors import create_detector
from core.profiles import load_profile
from core.rules import RuleEvaluator


def gamma_correct(frame: np.ndarray, gamma: float = 1.25) -> np.ndarray:
    table = np.array([((i / 255.0) ** gamma) * 255 for i in range(256)], dtype="uint8")
    return cv2.LUT(frame, table)


def has_vegetation(frame: np.ndarray, ratio_threshold: float = 0.10) -> tuple[bool, float]:
    """Optional HSV color pre-filter for green/yellow/brown leaf scenes."""
    hsv = cv2.cvtColor(frame, cv2.COLOR_BGR2HSV)
    green = cv2.inRange(hsv, np.array([30, 30, 30]), np.array([90, 255, 255]))
    yellow = cv2.inRange(hsv, np.array([15, 30, 30]), np.array([35, 255, 255]))
    brown = cv2.inRange(hsv, np.array([5, 20, 20]), np.array([20, 200, 180]))
    mask = cv2.bitwise_or(green, cv2.bitwise_or(yellow, brown))
    ratio = float(np.count_nonzero(mask)) / float(mask.size)
    return ratio >= ratio_threshold, ratio


def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(description="DetectStack-LLM Raspberry Pi edge auto-capture")
    p.add_argument("--backend", default="auto", choices=["auto", "onnx", "ultralytics", "mock"])
    p.add_argument("--model", default="", help="Path to your .onnx or .pt model")
    p.add_argument("--profile", default="cucumber_disease", help="Profile id under profiles/")
    p.add_argument("--camera", type=int, default=0)
    p.add_argument("--conf", type=float, default=0.5)
    p.add_argument("--iou", type=float, default=0.45)
    p.add_argument("--save-dir", default="./detections")
    p.add_argument("--save-interval", type=float, default=3.0)
    p.add_argument("--exposure", type=int, default=200, help="V4L2 manual exposure value")
    p.add_argument("--gamma", type=float, default=1.25)
    p.add_argument("--enable-hsv-prefilter", action="store_true")
    p.add_argument("--hsv-threshold", type=float, default=0.10)
    return p.parse_args()


def capture_target(result, profile):
    """Select the most confident actionable detection, not just any top box."""
    abnormal_ids = set(RuleEvaluator.evaluate(result, profile).abnormal_detection_ids)
    return max(
        (item for item in result.detections if item.id in abnormal_ids),
        key=lambda item: item.confidence, default=None,
    )


def main() -> None:
    args = parse_args()
    os.makedirs(args.save_dir, exist_ok=True)
    profile = load_profile(args.profile)
    detector = create_detector(backend=args.backend, model_path=args.model, profile=profile)
    colors = profile.class_colors_bgr

    saved = 0
    cap = cv2.VideoCapture(args.camera)
    try:
        if not cap.isOpened():
            raise RuntimeError(f"Failed to open camera index {args.camera}")

        cap.set(cv2.CAP_PROP_AUTO_EXPOSURE, 1)
        cap.set(cv2.CAP_PROP_EXPOSURE, args.exposure)
        for _ in range(10):
            cap.read()
            time.sleep(0.05)

        last_save = 0.0
        print(f"Edge node started | backend={detector.model_spec().backend} | profile={profile.profile_id}")

        while True:
            ret, frame = cap.read()
            if not ret:
                time.sleep(0.2)
                continue
            frame = gamma_correct(frame, args.gamma)

            if args.enable_hsv_prefilter:
                ok, ratio = has_vegetation(frame, args.hsv_threshold)
                if not ok:
                    print(f"\rPrefilter skip (ratio={ratio * 100:.1f}%)", end="", flush=True)
                    continue

            res = detector.detect(frame, conf=args.conf, iou=args.iou)
            best = capture_target(res, profile)
            if best:
                x1, y1, x2, y2 = map(int, best.bbox)
                col = colors.get(best.class_name, (16, 185, 129))
                cv2.rectangle(frame, (x1, y1), (x2, y2), col, 2)
                label = f"{best.class_name} {best.confidence * 100:.1f}%"
                cv2.putText(frame, label, (x1, max(20, y1 - 8)), cv2.FONT_HERSHEY_SIMPLEX, 0.6, col, 2)

                now = time.time()
                if (now - last_save) >= args.save_interval:
                    ts = time.strftime("%Y%m%d_%H%M%S")
                    out_path = os.path.join(
                        args.save_dir,
                        f"det_{ts}_{best.class_name}_{best.confidence * 100:.1f}.jpg",
                    )
                    if cv2.imwrite(out_path, frame, [cv2.IMWRITE_JPEG_QUALITY, 95]):
                        last_save = now
                        saved += 1
                        print(f"\nSaved #{saved}: {out_path}")
                    else:
                        print("Could not save capture", file=sys.stderr)
    except KeyboardInterrupt:
        print(f"\nStopped. Total captures: {saved}")
    finally:
        cap.release()


if __name__ == "__main__":
    main()
