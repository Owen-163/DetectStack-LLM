"""Export a YOLO/RT-DETR `.pt` weight to ONNX for server ONNXDetector and Android LocalDetectorEngine.

Requires optional dependency: pip install ultralytics onnx onnxslim
"""

from __future__ import annotations

import argparse


def main() -> None:
    parser = argparse.ArgumentParser(description="Export .pt detection weights to ONNX")
    parser.add_argument("--weights", required=True, help="Path to input .pt weight")
    parser.add_argument("--imgsz", type=int, default=640, help="Square input size")
    parser.add_argument("--opset", type=int, default=12, help="ONNX opset version")
    parser.add_argument("--simplify", action="store_true", help="Run onnxsim simplification")
    args = parser.parse_args()

    from ultralytics import YOLO

    model = YOLO(args.weights)
    exported = model.export(
        format="onnx",
        imgsz=args.imgsz,
        opset=args.opset,
        simplify=args.simplify,
    )
    print(f"Exported ONNX model: {exported}")


if __name__ == "__main__":
    main()
