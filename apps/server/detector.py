"""Detector adapter facade delegating to core.detectors."""

from __future__ import annotations

import numpy as np
import config
from core.contracts.models import DetectionResult
from core.detectors import BaseDetector, create_detector
from core.profiles import DomainProfile

_detector: BaseDetector | None = None


class ProfileModelMismatchError(ValueError):
    """Raised when a requested domain profile does not match the loaded fixed-weight detector."""


def reset_detector() -> None:
    """Clear the cached detector instance so it is recreated on next use."""
    global _detector
    _detector = None


def get_detector() -> BaseDetector:
    global _detector
    if _detector is None:
        _detector = create_detector(
            backend=config.DETECTOR_BACKEND,
            model_path=config.MODEL_PATH,
            profile=config.PROFILE,
            device=config.DEVICE,
            half=config.HALF,
        )
    return _detector


# Backward-compatible alias for legacy callers.
get_model = get_detector


def set_detector_model(
    model_path: str,
    backend: str = "auto",
    device: str | None = None,
    half: bool | None = None,
    output_layout: str = "auto",
) -> BaseDetector:
    """Replace the active detector with a newly configured model."""
    global _detector
    target_device = config.DEVICE if device is None else device
    target_half = config.HALF if half is None else bool(half)
    det = create_detector(
        backend=backend,
        model_path=model_path,
        profile=config.PROFILE,
        device=target_device,
        half=target_half,
        output_layout=output_layout,
    )
    det.prepare()
    config.MODEL_PATH = model_path
    config.DETECTOR_BACKEND = backend
    config.DEVICE = target_device
    config.HALF = target_half
    _detector = det
    return det


def _resolve_detector_for_profile(profile: DomainProfile | None) -> BaseDetector:
    det = get_detector()
    if profile is None or profile.profile_id == config.PROFILE.profile_id:
        return det

    spec = det.model_spec()
    if spec.backend == "mock":
        return create_detector(backend="mock", profile=profile)

    if spec.classes and list(spec.classes) != list(profile.class_names):
        raise ProfileModelMismatchError(
            f"Active detector '{spec.model_id}' ({spec.backend}) is configured for profile "
            f"'{config.PROFILE.profile_id}' and cannot inspect '{profile.profile_id}'."
        )
    return det


def detect_result(
    image_bgr: np.ndarray,
    conf: float | None = None,
    iou: float | None = None,
    device: str | None = None,
    half: bool | None = None,
    profile: DomainProfile | None = None,
) -> DetectionResult:
    det = _resolve_detector_for_profile(profile)
    if device is not None and hasattr(det, "device") and det.device != device:
        det.device = device
        if hasattr(det, "_session") and det._session is not None:
            det._session = None
    if half is not None and hasattr(det, "half"):
        det.half = bool(half)
    default_conf = (
        profile.confidence_threshold
        if profile is not None and profile.profile_id != config.PROFILE.profile_id
        else config.DEFAULT_CONF
    )
    default_iou = (
        profile.iou_threshold
        if profile is not None and profile.profile_id != config.PROFILE.profile_id
        else config.DEFAULT_IOU
    )
    return det.detect(
        image_bgr=image_bgr,
        conf=default_conf if conf is None else conf,
        iou=default_iou if iou is None else iou,
    )


def perform_detection(image: np.ndarray, conf=None, iou=None, device=None, half=None):
    """Legacy tuple signature `(detections_list, inference_ms)` used by existing Web/Android/Desktop routes."""
    res = detect_result(image, conf=conf, iou=iou, device=device, half=half)
    return [d.to_legacy_dict() for d in res.detections], res.inference_ms
