"""DetectStack-LLM core: model-agnostic object detection + LLM inspection framework."""

from core.contracts import (
    AnalysisRequest,
    AnalysisResult,
    Detection,
    DetectionResult,
    InspectionStatus,
    ModelSpec,
    ProviderCapabilities,
    RuleDecision,
)
from core.profiles import DomainProfile, load_profile
from core.rules import RuleEvaluator

__version__ = "0.1.0"

__all__ = [
    "__version__",
    "AnalysisRequest",
    "AnalysisResult",
    "Detection",
    "DetectionResult",
    "DomainProfile",
    "InspectionStatus",
    "ModelSpec",
    "ProviderCapabilities",
    "RuleDecision",
    "RuleEvaluator",
    "load_profile",
]
