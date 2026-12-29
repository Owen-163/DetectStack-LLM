"""Single-frame camera capture helper with V4L2 exposure and gamma tuning."""

from __future__ import annotations

import argparse
import time
import cv2
import numpy as np


def main() -> None:
    p = argparse.ArgumentParser(description="Capture a single tuned frame on Raspberry Pi")
    p.add_argument("--camera", type=int, default=0)
    p.add_argument("--exposure", type=int, default=200)
    p.add_argument("--gamma", type=float, default=1.25)
    p.add_argument("--alpha", type=float, default=1.1)
    p.add_argument("--beta", type=float, default=15.0)
    p.add_argument("--out", default="capture.jpg")
    args = p.parse_args()

    cap = cv2.VideoCapture(args.camera)
    try:
        if not cap.isOpened():
            raise RuntimeError(f"Failed to open camera index {args.camera}")

        cap.set(cv2.CAP_PROP_AUTO_EXPOSURE, 1)
        cap.set(cv2.CAP_PROP_EXPOSURE, args.exposure)
        for _ in range(15):
            cap.read()
            time.sleep(0.1)

        ret, frame = cap.read()
    finally:
        cap.release()
    if not ret:
        raise RuntimeError("Camera read failed")

    table = np.array([((i / 255.0) ** args.gamma) * 255 for i in range(256)], dtype="uint8")
    frame = cv2.LUT(frame, table)
    frame = cv2.convertScaleAbs(frame, alpha=args.alpha, beta=args.beta)
    if not cv2.imwrite(args.out, frame, [cv2.IMWRITE_JPEG_QUALITY, 95]):
        raise OSError(f"Could not write capture: {args.out}")
    print(f"Saved {args.out}")
    print(f"Download example: scp <PI_USER>@<PI_HOST>:{args.out} .")


if __name__ == "__main__":
    main()
