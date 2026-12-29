"""Minimal example showing how to plug in ANY custom object detector (RT-DETR, Grounding DINO, MMDetection, HTTP)."""

from __future__ import annotations

import numpy as np
from core.contracts import Detection, DetectionResult, ModelSpec
from core.detectors import BaseDetector


class CustomDetectorExample(BaseDetector):
    """Replace `detect()` with calls to your preferred detection framework or remote service."""

    def model_spec(self) -> ModelSpec:
        return ModelSpec(
            model_id="my-custom-detector-v1",
            backend="custom",
            input_width=640,
            input_height=640,
            output_format="custom_xyxy",
            classes=["defect", "ok"],
        )

    def is_ready(self) -> bool:
        return True

    def detect(
        self,
        image_bgr: np.ndarray,
        conf: float = 0.5,
        iou: float = 0.45,
    ) -> DetectionResult:
        h, w = image_bgr.shape[:2]
        # Replace this placeholder with RT-DETR / Grounding DINO / MMDetection / TensorRT inference.
        sample = Detection(
            id="det_custom_001",
            class_id=0,
            class_name="defect",
            confidence=0.88,
            bbox=(w * 0.25, h * 0.25, w * 0.75, h * 0.75),
        )
        return DetectionResult(
            model_id=self.model_spec().model_id,
            image_width=w,
            image_height=h,
            detections=[sample] if sample.confidence >= conf else [],
            inference_ms=2.0,
            is_mock=True,  # This example deliberately emits a synthetic observation.
        )
