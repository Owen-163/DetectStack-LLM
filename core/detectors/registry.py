"""Detector backend factory."""

from __future__ import annotations

import os
from typing import Callable
from core.detectors.base import BaseDetector
from core.detectors.mock_detector import MockDetector
from core.detectors.onnx_detector import ONNXDetector
from core.detectors.ultralytics_detector import UltralyticsDetector
from core.profiles.loader import DomainProfile

_BUILTIN_DETECTORS = ("mock", "onnx", "ultralytics")
_RESERVED_DETECTORS = {"auto"} | set(_BUILTIN_DETECTORS)
_CUSTOM_DETECTORS: dict[str, Callable[..., BaseDetector]] = {}


def register_detector(name: str, factory: Callable[..., BaseDetector]) -> None:
    """Register a custom detector backend factory at runtime."""
    key = (name or "").strip().lower()
    if not key:
        raise ValueError("Detector backend name must be a non-empty string.")
    if key in _RESERVED_DETECTORS:
        raise ValueError(f"Cannot override built-in/reserved detector backend '{key}'.")
    if not callable(factory):
        raise ValueError("Detector factory must be callable.")
    _CUSTOM_DETECTORS[key] = factory


def unregister_detector(name: str) -> None:
    """Remove a previously registered custom detector backend if present."""
    key = (name or "").strip().lower()
    _CUSTOM_DETECTORS.pop(key, None)


def list_detectors() -> list[str]:
    """Return sorted built-in and custom registered detector backend names."""
    return sorted(set(_BUILTIN_DETECTORS) | set(_CUSTOM_DETECTORS))


def create_detector(
    backend: str = "auto",
    model_path: str = "",
    profile: DomainProfile | None = None,
    device: str = "cpu",
    half: bool = False,
    output_layout: str = "auto",
) -> BaseDetector:
    backend = (backend or "auto").strip().lower()
    model_path = (model_path or "").strip()
    classes = profile.class_names if profile else []

    if backend == "mock":
        return MockDetector(class_names=classes)

    if backend == "onnx":
        if not model_path:
            raise FileNotFoundError("MODEL_PATH is required when DETECTOR_BACKEND=onnx.")
        if not os.path.isfile(model_path):
            raise FileNotFoundError(f"Configured ONNX model not found: '{model_path}'")
        return ONNXDetector(
            model_path=model_path,
            class_names=classes,
            device=device,
            output_layout=output_layout,
        )

    if backend == "ultralytics":
        if not model_path:
            raise FileNotFoundError("MODEL_PATH is required when DETECTOR_BACKEND=ultralytics.")
        if not os.path.isfile(model_path):
            raise FileNotFoundError(f"Configured Ultralytics model not found: '{model_path}'")
        return UltralyticsDetector(
            model_path=model_path,
            class_names=classes,
            device=device,
            half=half,
        )

    if backend == "auto":
        if model_path:
            if not os.path.isfile(model_path):
                raise FileNotFoundError(
                    f"Configured MODEL_PATH does not exist: '{model_path}'. "
                    "Refusing to silently fall back to MockDetector."
                )
            ext = os.path.splitext(model_path)[1].lower()
            if ext == ".onnx":
                return ONNXDetector(
                    model_path=model_path,
                    class_names=classes,
                    device=device,
                    output_layout=output_layout,
                )
            return UltralyticsDetector(
                model_path=model_path,
                class_names=classes,
                device=device,
                half=half,
            )
        return MockDetector(class_names=classes)

    if backend in _CUSTOM_DETECTORS:
        return _CUSTOM_DETECTORS[backend](
            model_path=model_path,
            profile=profile,
            device=device,
            half=half,
            output_layout=output_layout,
        )

    available = ", ".join(["auto"] + list_detectors())
    raise ValueError(
        f"Unsupported detector backend: '{backend}'. "
        f"Expected one of: {available}."
    )
