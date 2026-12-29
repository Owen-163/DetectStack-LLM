"""Deterministic MockDetector enabling zero-weight onboarding and CI smoke tests."""

from __future__ import annotations

import numpy as np

from core.contracts.models import Detection, DetectionResult, ModelSpec
from core.detectors.base import BaseDetector


class MockDetector(BaseDetector):
    """Returns a clearly marked synthetic detection box for pipeline verification."""

    def __init__(self, class_names: list[str] | None = None) -> None:
        self.class_names = class_names or ["sample_object"]

    def model_spec(self) -> ModelSpec:
        return ModelSpec(
            model_id="mock-detector-v1",
            backend="mock",
            classes=list(self.class_names),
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
        label = self.class_names[0] if self.class_names else "sample_object"
        det = Detection(
            id="det_mock_001",
            class_id=0,
            class_name=label,
            confidence=0.92,
            bbox=(w * 0.2, h * 0.2, w * 0.8, h * 0.8),
        )
        return DetectionResult(
            model_id="mock-detector-v1",
            image_width=w,
            image_height=h,
            detections=[det] if 0.92 >= conf else [],
            inference_ms=1.5,
            is_mock=True,
        )
