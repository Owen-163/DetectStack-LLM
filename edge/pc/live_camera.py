"""Generalized real-time PC / USB camera detection script.

Usage:
    python edge/pc/live_camera.py --model models/best.onnx --camera 0 --conf 0.5
"""

from __future__ import annotations

import argparse
import os
import sys
import time
import cv2

_REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
if _REPO_ROOT not in sys.path:
    sys.path.insert(0, _REPO_ROOT)

from core.detectors import create_detector
from core.profiles import load_profile


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="DetectStack-LLM live USB camera detector")
    parser.add_argument("--backend", default="auto", choices=["auto", "onnx", "ultralytics", "mock"])
    parser.add_argument("--model", default="", help="Path to your .onnx or .pt model weight")
    parser.add_argument("--profile", default="cucumber_disease", help="Profile id under profiles/")
    parser.add_argument("--camera", type=int, default=0, help="Camera device index")
    parser.add_argument("--conf", type=float, default=0.5, help="Confidence threshold")
    parser.add_argument("--iou", type=float, default=0.45, help="IoU threshold")
    parser.add_argument("--device", default="cpu", help="cpu or cuda device")
    parser.add_argument("--headless", action="store_true", help="Print detections without a GUI")
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    profile = load_profile(args.profile)
    detector = create_detector(
        backend=args.backend,
        model_path=args.model,
        profile=profile,
        device=args.device,
    )
    colors = profile.class_colors_bgr

    headless = True
    cap = cv2.VideoCapture(args.camera)
    try:
        if not cap.isOpened():
            raise RuntimeError(f"Failed to open camera index {args.camera}")

        print(f"Backend={detector.model_spec().backend} | Profile={profile.profile_id} | Conf={args.conf}")
        headless = args.headless or any(
            line.strip().startswith("GUI:") and "NONE" in line for line in cv2.getBuildInformation().splitlines()
        )
        print("Headless mode: Ctrl+C to quit" if headless else "Controls: q=quit, +/-=adjust confidence, s=save snapshot")

        conf = args.conf
        prev = time.time()
        frames = 0
        fps = 0.0

        while True:
            ret, frame = cap.read()
            if not ret:
                break
            res = detector.detect(frame, conf=conf, iou=args.iou)
            if headless:
                frames += 1
                if frames == 1 or frames % 10 == 0:
                    print(f"Frame {frames}:", [(d.class_name, round(d.confidence, 3)) for d in res.detections])
                continue
            for det in res.detections:
                x1, y1, x2, y2 = map(int, det.bbox)
                col = colors.get(det.class_name, (16, 185, 129))
                cv2.rectangle(frame, (x1, y1), (x2, y2), col, 2)
                label = f"{det.class_name} {det.confidence:.2f}"
                (tw, th), bl = cv2.getTextSize(label, cv2.FONT_HERSHEY_SIMPLEX, 0.55, 2)
                top = max(0, y1 - th - bl - 6)
                cv2.rectangle(frame, (x1, top), (x1 + tw + 4, top + th + bl + 6), col, -1)
                cv2.putText(frame, label, (x1 + 2, top + th + 2), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (0, 0, 0), 2)

            frames += 1
            if frames % 10 == 0:
                now = time.time()
                fps = 10.0 / max(now - prev, 1e-6)
                prev = now

            info = f"FPS:{fps:.1f} Det:{len(res.detections)} Conf:{conf:.2f}"
            cv2.rectangle(frame, (0, 0), (340, 36), (0, 0, 0), -1)
            cv2.putText(frame, info, (8, 25), cv2.FONT_HERSHEY_SIMPLEX, 0.65, (0, 255, 0), 2)
            cv2.imshow("DetectStack-LLM Live", frame)

            key = cv2.waitKey(1) & 0xFF
            if key == ord("q"):
                break
            elif key in (ord("+"), ord("=")):
                conf = min(0.95, round(conf + 0.05, 2))
            elif key == ord("-"):
                conf = max(0.10, round(conf - 0.05, 2))
            elif key == ord("s"):
                cv2.imwrite("live_snapshot.png", frame)
                print("Saved live_snapshot.png")
    except KeyboardInterrupt:
        pass
    finally:
        cap.release()
        if not headless:
            cv2.destroyAllWindows()


if __name__ == "__main__":
    main()
