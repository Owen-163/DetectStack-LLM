"""Standardized data contracts shared across detectors, rules, LLM providers, and clients."""

from __future__ import annotations

from dataclasses import asdict, dataclass, field
import time
from typing import Any, Literal

InspectionStatus = Literal["normal", "abnormal", "unknown"]
SCHEMA_VERSION = "1.0"


@dataclass
class Detection:
    """Single detected object in image pixel coordinates (x1, y1, x2, y2)."""

    id: str
    class_id: int
    class_name: str
    confidence: float
    bbox: tuple[float, float, float, float]
    track_id: int | None = None

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)

    def to_legacy_dict(self) -> dict[str, Any]:
        """Legacy dict format compatible with existing Web and Android clients."""
        return {
            "class": self.class_name,
            "confidence": float(self.confidence),
            "box": [float(v) for v in self.bbox],
        }


@dataclass
class ModelSpec:
    """Explicit input/output specification for a detection model adapter."""

    model_id: str
    backend: str
    input_width: int = 640
    input_height: int = 640
    color_format: str = "RGB"
    normalization: str = "0_1"
    output_format: str = "yolo_xywh_scores"
    classes: list[str] = field(default_factory=list)

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class DetectionResult:
    """Model-agnostic output envelope produced by every BaseDetector implementation."""

    model_id: str
    image_width: int
    image_height: int
    detections: list[Detection]
    inference_ms: float
    schema_version: str = SCHEMA_VERSION
    timestamp: float = field(default_factory=time.time)
    is_mock: bool = False

    def to_dict(self) -> dict[str, Any]:
        return {
            "schema_version": self.schema_version,
            "model_id": self.model_id,
            "image_width": self.image_width,
            "image_height": self.image_height,
            "detections": [d.to_dict() for d in self.detections],
            "inference_ms": round(self.inference_ms, 2),
            "timestamp": self.timestamp,
            "is_mock": self.is_mock,
        }


@dataclass
class RuleDecision:
    """Deterministic business-state evaluation separating facts from LLM explanation."""

    status: InspectionStatus
    severity: Literal["none", "info", "warning", "critical"]
    abnormal_detection_ids: list[str] = field(default_factory=list)
    normal_detection_ids: list[str] = field(default_factory=list)
    summary: str = ""
    requires_human_review: bool = True

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class ProviderCapabilities:
    """Feature declaration for an LLM/VLM provider."""

    provider_name: str
    model_name: str
    supports_vision: bool = False
    supports_streaming: bool = True
    supports_json_schema: bool = False
    is_mock: bool = False

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


@dataclass
class AnalysisRequest:
    """Input contract passed to every BaseLLMProvider implementation."""

    detection_result: DetectionResult
    rule_decision: RuleDecision
    profile_id: str
    profile_name: str
    class_display_names: dict[str, str]
    normal_classes: set[str]
    mode: Literal["quick", "detailed"] = "quick"
    user_question: str = ""
    prompt_template: str = ""
    image_base64: str | None = None
    language: str = "zh"


@dataclass
class AnalysisResult:
    """Structured analysis output consumable by Web, Android, Desktop, and PDF reports."""

    status: InspectionStatus
    summary: str
    text: str
    thinking: str = ""
    findings: list[dict[str, Any]] = field(default_factory=list)
    limitations: list[str] = field(default_factory=list)
    requires_human_review: bool = True
    provider_name: str = ""
    model_name: str = ""
    is_mock: bool = False
    schema_version: str = SCHEMA_VERSION
    error_code: str | None = None

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)
