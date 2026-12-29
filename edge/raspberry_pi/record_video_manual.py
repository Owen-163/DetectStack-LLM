"""Signal-safe manual start/stop video recorder for Raspberry Pi."""

from __future__ import annotations

import argparse
import os
import signal
import sys
import time
import cv2

_running = True


def _handle_stop(sig, frame) -> None:
    global _running
    _running = False


def main() -> None:
    p = argparse.ArgumentParser(description="Manual start/stop video recorder for edge nodes")
    p.add_argument("--camera", type=int, default=0)
    p.add_argument("--fps", type=int, default=15)
    p.add_argument("--exposure", type=int, default=200)
    p.add_argument("--out", default="./recording.avi")
    p.add_argument("--pid-file", default="./rec.pid")
    args = p.parse_args()

    signal.signal(signal.SIGTERM, _handle_stop)
    signal.signal(signal.SIGINT, _handle_stop)

    cap = cv2.VideoCapture(args.camera)
    pid_written = False
    writer = None
    try:
        if not cap.isOpened():
            print("CAMERA_INIT_FAILED", flush=True)
            sys.exit(1)
        cap.set(cv2.CAP_PROP_AUTO_EXPOSURE, 1)
        cap.set(cv2.CAP_PROP_EXPOSURE, args.exposure)
        for _ in range(15):
            cap.read()
            time.sleep(0.1)

        ret, frame = cap.read()
        if not ret:
            print("CAMERA_READ_FAILED", flush=True)
            sys.exit(1)

        h, w = frame.shape[:2]
        writer = cv2.VideoWriter(args.out, cv2.VideoWriter_fourcc(*"MJPG"), args.fps, (w, h))
        if not writer.isOpened():
            raise OSError("Video writer could not open the destination")
        with open(args.pid_file, "w", encoding="utf-8") as f:
            f.write(str(os.getpid()))
        pid_written = True

        print(f"REC_START path={args.out} size={w}x{h} fps={args.fps}", flush=True)
        frame_dt = 1.0 / max(args.fps, 1)
        start = time.time()
        frames = 0
        while _running:
            t0 = time.time()
            ok, frm = cap.read()
            if not ok:
                break
            writer.write(frm)
            frames += 1
            dt = time.time() - t0
            if dt < frame_dt:
                time.sleep(frame_dt - dt)

    finally:
        if writer is not None:
            writer.release()
        cap.release()
        if pid_written:
            try:
                with open(args.pid_file, encoding="utf-8") as handle:
                    owns_pid = handle.read().strip() == str(os.getpid())
                if owns_pid:
                    os.unlink(args.pid_file)
            except FileNotFoundError:
                pass
    mb = os.path.getsize(args.out) / (1024 * 1024)
    print(f"REC_DONE frames={frames} elapsed={time.time() - start:.1f}s size_mb={mb:.2f} path={args.out}", flush=True)


if __name__ == "__main__":
    main()
