"""Abstract detector interface for model-agnostic object detection."""

from __future__ import annotations

from abc import ABC, abstractmethod
import numpy as np

from core.contracts.models import DetectionResult, ModelSpec


class BaseDetector(ABC):
    """All object detection adapters (ONNX, Ultralytics, RT-DETR, MMDetection, custom) implement this."""

    @abstractmethod
    def model_spec(self) -> ModelSpec:
        """Return input/output tensor metadata and class mapping."""

    @abstractmethod
    def is_ready(self) -> bool:
        """Return True if the adapter configuration/artifacts are available."""

    def is_loaded(self) -> bool:
        """Return True if the underlying runtime session/weights are loaded in memory."""
        return self.is_ready()

    def prepare(self) -> None:
        """Validate a new backend before replacing an active detector."""
        if not self.is_ready():
            raise RuntimeError("Detector unavailable")

    @abstractmethod
    def detect(
        self,
        image_bgr: np.ndarray,
        conf: float = 0.5,
        iou: float = 0.45,
    ) -> DetectionResult:
        """Run object detection on an OpenCV BGR numpy array."""
