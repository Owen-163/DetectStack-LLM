"""Pure ONNX Runtime detector adapter (no Ultralytics / PyTorch dependency)."""

from __future__ import annotations

import os
import time
import cv2
import numpy as np

from core.contracts.models import Detection, DetectionResult, ModelSpec
from core.detectors.base import BaseDetector

VALID_OUTPUT_LAYOUTS = ("auto", "channels_first", "channels_last")

_ORT_DTYPE_MAP = {
    "tensor(float16)": np.float16,
    "tensor(float)": np.float32,
    "tensor(double)": np.float64,
    "tensor(uint8)": np.uint8,
}


def _nms(detections: list[Detection], iou_threshold: float) -> list[Detection]:
    if not detections:
        return []
    ordered = sorted(detections, key=lambda d: d.confidence, reverse=True)
    kept: list[Detection] = []
    for cand in ordered:
        suppress = False
        for prev in kept:
            if cand.class_id != prev.class_id:
                continue
            x1 = max(cand.bbox[0], prev.bbox[0])
            y1 = max(cand.bbox[1], prev.bbox[1])
            x2 = min(cand.bbox[2], prev.bbox[2])
            y2 = min(cand.bbox[3], prev.bbox[3])
            inter = max(0.0, x2 - x1) * max(0.0, y2 - y1)
            a1 = max(0.0, cand.bbox[2] - cand.bbox[0]) * max(0.0, cand.bbox[3] - cand.bbox[1])
            a2 = max(0.0, prev.bbox[2] - prev.bbox[0]) * max(0.0, prev.bbox[3] - prev.bbox[1])
            union = a1 + a2 - inter
            if union > 0 and (inter / union) > iou_threshold:
                suppress = True
                break
        if not suppress:
            kept.append(cand)
    return kept


class ONNXDetector(BaseDetector):
    """Generic YOLO-format ONNX Runtime detector adapter (Apache-2.0 safe core)."""

    def __init__(
        self,
        model_path: str,
        class_names: list[str] | None = None,
        input_size: int = 640,
        output_layout: str = "auto",
        device: str = "cpu",
    ) -> None:
        layout = (output_layout or "auto").strip().lower()
        if layout not in VALID_OUTPUT_LAYOUTS:
            raise ValueError(
                f"Invalid output_layout '{output_layout}'. Expected one of {VALID_OUTPUT_LAYOUTS}."
            )
        self.model_path = model_path
        self.class_names = class_names or []
        self.input_size = input_size
        self.output_layout = layout
        self.device = device
        self._session = None

    def model_spec(self) -> ModelSpec:
        height = width = self.input_size
        normalization = "from_model_metadata"
        if self._session is not None:
            _, dtype, height, width = self._resolve_input_spec(self._session)
            normalization = "0_255" if dtype == np.dtype(np.uint8) else "0_1"
        return ModelSpec(
            model_id=os.path.basename(self.model_path) if self.model_path else "onnx-unconfigured",
            backend="onnx",
            input_width=width,
            input_height=height,
            color_format="RGB",
            normalization=normalization,
            output_format=f"yolo_xywh_scores:{self.output_layout}",
            classes=list(self.class_names),
        )

    def prepare(self) -> None:
        self._resolve_input_spec(self._ensure_session())

    def is_ready(self) -> bool:
        return bool(self.model_path and os.path.isfile(self.model_path))

    def is_loaded(self) -> bool:
        return self._session is not None

    def _select_providers(self, ort_module) -> list[str]:
        available = set(ort_module.get_available_providers())
        if "cuda" in (self.device or "").lower() and "CUDAExecutionProvider" in available:
            return ["CUDAExecutionProvider", "CPUExecutionProvider"]
        return ["CPUExecutionProvider"]

    def _ensure_session(self):
        if self._session is not None:
            return self._session
        if not self.is_ready():
            raise FileNotFoundError(
                f"ONNX model not found at '{self.model_path}'. Set MODEL_PATH in .env."
            )
        import onnxruntime as ort

        providers = self._select_providers(ort)
        self._session = ort.InferenceSession(self.model_path, providers=providers)
        return self._session

    def _resolve_input_spec(self, session) -> tuple[str, np.dtype, int, int]:
        inp_meta = session.get_inputs()[0]
        inp_type = getattr(inp_meta, "type", "tensor(float)")
        if inp_type not in _ORT_DTYPE_MAP:
            raise ValueError(
                f"Unsupported ONNX input type: {inp_type}. "
                f"Supported types: {sorted(_ORT_DTYPE_MAP.keys())}."
            )
        input_dtype = np.dtype(_ORT_DTYPE_MAP[inp_type])

        shape = getattr(inp_meta, "shape", None)
        target_h = self.input_size
        target_w = self.input_size
        if shape is not None and len(shape) > 0:
            if len(shape) != 4:
                raise ValueError(
                    f"Unsupported ONNX input rank: {shape}; expected 4D NCHW."
                )
            batch_dim, chan_dim, h_dim, w_dim = shape
            if isinstance(batch_dim, int) and batch_dim != 1:
                raise ValueError(
                    f"Unsupported ONNX batch size: {batch_dim}; expected 1."
                )
            if isinstance(chan_dim, int) and chan_dim != 3:
                raise ValueError(
                    f"Unsupported ONNX input channels: {chan_dim}; expected 3 (RGB)."
                )
            if isinstance(h_dim, int):
                if h_dim <= 0:
                    raise ValueError(f"Invalid ONNX input height: {h_dim}.")
                target_h = h_dim
            if isinstance(w_dim, int):
                if w_dim <= 0:
                    raise ValueError(f"Invalid ONNX input width: {w_dim}.")
                target_w = w_dim

        return inp_meta.name, input_dtype, target_h, target_w

    def _decode_output(
        self,
        raw_out: np.ndarray,
        image_width: int,
        image_height: int,
        conf: float,
        iou: float,
        input_width: int | None = None,
        input_height: int | None = None,
    ) -> list[Detection]:
        arr = np.asarray(raw_out, dtype=np.float32)
        if arr.ndim == 3:
            if arr.shape[0] != 1:
                raise ValueError(
                    f"Unsupported ONNX output shape: {arr.shape}; expected batch size 1."
                )
            arr = arr[0]
        elif arr.ndim != 2:
            raise ValueError(
                f"Unsupported ONNX output shape: {arr.shape}; expected (1, A, B) or (A, B)."
            )

        if self.output_layout == "channels_first":
            arr = arr.T
        elif self.output_layout == "channels_last":
            pass
        else:
            if self.class_names:
                expected_cols = 4 + len(self.class_names)
                m0 = arr.shape[0] == expected_cols
                m1 = arr.shape[1] == expected_cols
                if m0 and not m1:
                    arr = arr.T
                elif m1 and not m0:
                    pass
                elif m0 and m1:
                    raise ValueError(
                        f"Ambiguous square ONNX output shape {arr.shape} matching "
                        f"4+len(class_names)={expected_cols}; specify output_layout='channels_first' or 'channels_last'."
                    )
                else:
                    raise ValueError(
                        f"ONNX output shape {arr.shape} does not match expected feature dimension "
                        f"4 + {len(self.class_names)} classes = {expected_cols}."
                    )
            else:
                if min(arr.shape) <= 4:
                    raise ValueError(
                        f"ONNX output shape {arr.shape} must have >4 channels (4 bbox coords + >=1 class score)."
                    )
                if arr.shape[0] < arr.shape[1]:
                    arr = arr.T

        num_classes = arr.shape[1] - 4
        if num_classes <= 0:
            raise ValueError(
                f"Decoded ONNX output has invalid channel count {arr.shape[1]} (expected > 4)."
            )
        if self.class_names and num_classes != len(self.class_names):
            raise ValueError(
                f"ONNX output class count ({num_classes}) does not match configured "
                f"class_names ({len(self.class_names)})."
            )

        boxes = arr[:, :4]
        scores = arr[:, 4:]
        cls_ids = np.argmax(scores, axis=1)
        confs = scores[np.arange(scores.shape[0]), cls_ids]
        # Confidence is a probability; logits and malformed numeric outputs are not observations.
        mask = (
            np.isfinite(arr).all(axis=1)
            & (scores >= 0).all(axis=1) & (scores <= 1).all(axis=1)
            & (boxes[:, 2] > 0) & (boxes[:, 3] > 0) & (confs >= conf)
        )

        in_w = float(input_width or self.input_size)
        in_h = float(input_height or self.input_size)
        sx = image_width / in_w
        sy = image_height / in_h
        candidates: list[Detection] = []
        for idx, (box, cls_id, score) in enumerate(zip(boxes[mask], cls_ids[mask], confs[mask])):
            cx, cy, bw, bh = box
            x1 = float(np.clip((cx - bw / 2.0) * sx, 0, image_width))
            y1 = float(np.clip((cy - bh / 2.0) * sy, 0, image_height))
            x2 = float(np.clip((cx + bw / 2.0) * sx, 0, image_width))
            y2 = float(np.clip((cy + bh / 2.0) * sy, 0, image_height))
            if x2 <= x1 or y2 <= y1:
                continue
            cid = int(cls_id)
            cname = self.class_names[cid] if cid < len(self.class_names) else f"class_{cid}"
            candidates.append(
                Detection(
                    id=f"det_{idx + 1:03d}",
                    class_id=cid,
                    class_name=cname,
                    confidence=float(score),
                    bbox=(x1, y1, x2, y2),
                )
            )

        return _nms(candidates, iou)

    def detect(
        self,
        image_bgr: np.ndarray,
        conf: float = 0.5,
        iou: float = 0.45,
    ) -> DetectionResult:
        session = self._ensure_session()
        input_name, input_dtype, target_h, target_w = self._resolve_input_spec(session)
        h, w = image_bgr.shape[:2]
        start = time.perf_counter()

        rgb = cv2.cvtColor(image_bgr, cv2.COLOR_BGR2RGB)
        resized = cv2.resize(rgb, (target_w, target_h))
        if input_dtype == np.dtype(np.uint8):
            inp = resized.transpose(2, 0, 1)[None, ...].astype(np.uint8)
        else:
            inp = (resized.astype(np.float32) / 255.0).transpose(2, 0, 1)[None, ...].astype(input_dtype)

        raw_out = session.run(None, {input_name: inp})[0]
        elapsed_ms = (time.perf_counter() - start) * 1000.0

        final = self._decode_output(
            raw_out,
            image_width=w,
            image_height=h,
            conf=conf,
            iou=iou,
            input_width=target_w,
            input_height=target_h,
        )
        return DetectionResult(
            model_id=self.model_spec().model_id,
            image_width=w,
            image_height=h,
            detections=final,
            inference_ms=elapsed_ms,
        )
