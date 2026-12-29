"""Fixed-duration video recording helper for Raspberry Pi."""

from __future__ import annotations

import argparse
import os
import time
import cv2


def main() -> None:
    p = argparse.ArgumentParser(description="Record a short MJPG video on Raspberry Pi")
    p.add_argument("--duration", type=int, default=10)
    p.add_argument("--camera", type=int, default=0)
    p.add_argument("--fps", type=int, default=15)
    p.add_argument("--exposure", type=int, default=200)
    p.add_argument("--out", default="")
    args = p.parse_args()

    cap = cv2.VideoCapture(args.camera)
    writer = None
    try:
        if not cap.isOpened():
            raise RuntimeError(f"Failed to open camera index {args.camera}")
        cap.set(cv2.CAP_PROP_AUTO_EXPOSURE, 1)
        cap.set(cv2.CAP_PROP_EXPOSURE, args.exposure)
        for _ in range(15):
            cap.read()
            time.sleep(0.1)

        ret, frame = cap.read()
        if not ret:
            raise RuntimeError("Camera read failed")

        h, w = frame.shape[:2]
        ts = time.strftime("%Y%m%d_%H%M%S")
        out_path = args.out or f"recording_{ts}.avi"
        writer = cv2.VideoWriter(out_path, cv2.VideoWriter_fourcc(*"MJPG"), args.fps, (w, h))
        if not writer.isOpened():
            raise OSError("Video writer could not open the destination")

        start = time.time()
        frames = 0
        while (time.time() - start) < args.duration:
            ok, frm = cap.read()
            if not ok:
                break
            writer.write(frm)
            frames += 1

    finally:
        if writer is not None:
            writer.release()
        cap.release()
    mb = os.path.getsize(out_path) / (1024 * 1024)
    print(f"Done: {frames} frames, {mb:.2f} MB -> {out_path}")
    print(f"Download example: scp <PI_USER>@<PI_HOST>:{out_path} .")


if __name__ == "__main__":
    main()
