"""Optional Ultralytics adapter (YOLOv8-v11, RT-DETR, YOLO-World).

NOTE: The `ultralytics` package is licensed under AGPL-3.0 (or commercial Enterprise license).
This adapter is loaded lazily only when DETECTOR_BACKEND=ultralytics is explicitly selected.
See THIRD_PARTY_NOTICES.md for license governance details.
"""

from __future__ import annotations

import os
import time
import numpy as np

from core.contracts.models import Detection, DetectionResult, ModelSpec
from core.detectors.base import BaseDetector


class UltralyticsDetector(BaseDetector):
    """Lazy wrapper around `ultralytics.YOLO` / `RT-DETR` weights."""

    def __init__(
        self,
        model_path: str,
        class_names: list[str] | None = None,
        device: str = "cpu",
        half: bool = False,
        input_size: int = 640,
    ) -> None:
        self.model_path = model_path
        self.class_names = class_names or []
        self.device = device
        self.half = half
        self.input_size = input_size
        self._model = None

    def model_spec(self) -> ModelSpec:
        return ModelSpec(
            model_id=os.path.basename(self.model_path) if self.model_path else "ultralytics-unconfigured",
            backend="ultralytics",
            input_width=self.input_size,
            input_height=self.input_size,
            color_format="BGR",
            normalization="internal",
            output_format="ultralytics_boxes",
            classes=list(self.class_names),
        )

    def prepare(self) -> None:
        self._ensure_model()

    def is_ready(self) -> bool:
        return bool(self.model_path and os.path.isfile(self.model_path))

    def is_loaded(self) -> bool:
        return self._model is not None

    def _ensure_model(self):
        if self._model is not None:
            return self._model
        if not self.is_ready():
            raise FileNotFoundError(
                f"Ultralytics weight not found at '{self.model_path}'. Set MODEL_PATH in .env."
            )
        from ultralytics import YOLO

        self._model = YOLO(self.model_path)
        return self._model

    def detect(
        self,
        image_bgr: np.ndarray,
        conf: float = 0.5,
        iou: float = 0.45,
    ) -> DetectionResult:
        model = self._ensure_model()
        h, w = image_bgr.shape[:2]
        start = time.perf_counter()
        results = model.predict(
            source=image_bgr,
            conf=conf,
            iou=iou,
            device=self.device,
            half=self.half,
            verbose=False,
        )
        elapsed_ms = (time.perf_counter() - start) * 1000.0

        detections: list[Detection] = []
        if results and results[0].boxes is not None:
            for idx, box in enumerate(results[0].boxes):
                cid = int(box.cls[0].cpu().item())
                score = float(box.conf[0].cpu().item())
                xyxy = box.xyxy[0].cpu().numpy()
                cname = str(results[0].names.get(cid, f"class_{cid}"))
                detections.append(
                    Detection(
                        id=f"det_{idx + 1:03d}",
                        class_id=cid,
                        class_name=cname,
                        confidence=score,
                        bbox=(float(xyxy[0]), float(xyxy[1]), float(xyxy[2]), float(xyxy[3])),
                    )
                )

        return DetectionResult(
            model_id=self.model_spec().model_id,
            image_width=w,
            image_height=h,
            detections=detections,
            inference_ms=elapsed_ms,
        )
