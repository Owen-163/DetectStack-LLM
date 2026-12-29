"""LLM provider facade delegating to core.providers and core.rules."""

from __future__ import annotations

from collections.abc import Iterator
import config
from core.contracts.models import AnalysisRequest, AnalysisResult, Detection, DetectionResult
from core.profiles import DomainProfile
from core.providers.base import ProviderUnavailableError
from core.providers import BaseLLMProvider, create_provider
from core.rules import RuleEvaluator

_provider: BaseLLMProvider | None = None


def reset_provider() -> None:
    """Clear the cached LLM provider instance so it is recreated on next use."""
    global _provider
    _provider = None


def get_provider() -> BaseLLMProvider:
    global _provider
    if _provider is None:
        _provider = create_provider(
            provider=config.LLM_PROVIDER,
            api_key=config.AI_API_KEY,
            base_url=config.AI_BASE_URL,
            model=config.AI_MODEL,
            supports_vision=config.AI_SUPPORTS_VISION,
            extra_body_json=config.AI_EXTRA_BODY,
        )
    return _provider


def _legacy_to_request(detections: list[dict], user_question: str = "", mode: str = "quick", image_b64: str | None = None, server_detection: bool = False) -> AnalysisRequest:
    det_objs = [
        Detection(
            id=f"det_{i + 1:03d}",
            class_id=i,
            class_name=str(d.get("class", "unknown")),
            confidence=float(d.get("confidence", 0.0)),
            bbox=tuple(float(v) for v in d.get("box", [0, 0, 0, 0]))[:4],  # type: ignore[arg-type]
        )
        for i, d in enumerate(detections or [])
    ]
    # Client-supplied observations must not borrow the active detector's provenance.
    source = "client-observations"
    is_mock = False
    if server_detection:
        from detector import get_detector
        spec = get_detector().model_spec()
        source, is_mock = spec.model_id, spec.backend == "mock"
    res = DetectionResult(
        model_id=source,
        is_mock=is_mock,
        image_width=0,
        image_height=0,
        detections=det_objs,
        inference_ms=0.0,
    )
    decision = RuleEvaluator.evaluate(res, config.PROFILE)
    return AnalysisRequest(
        detection_result=res,
        rule_decision=decision,
        profile_id=config.PROFILE.profile_id,
        profile_name=config.PROFILE.name,
        class_display_names=config.CLASS_CN,
        normal_classes=config.NORMAL_CLASSES,
        mode="quick" if mode == "quick" else "detailed",
        user_question=user_question,
        prompt_template=str(config.PROFILE.prompts.get("template", "")),
        image_base64=image_b64,
        language=config.PROFILE.analysis_language,
    )


def analyze_structured(
    det_result: DetectionResult,
    user_question: str = "",
    mode: str = "quick",
    image_b64: str | None = None,
    profile: DomainProfile | None = None,
) -> tuple[dict, AnalysisResult]:
    active_profile = profile or config.PROFILE
    decision = RuleEvaluator.evaluate(det_result, active_profile)
    req = AnalysisRequest(
        detection_result=det_result,
        rule_decision=decision,
        profile_id=active_profile.profile_id,
        profile_name=active_profile.name,
        class_display_names=active_profile.class_display_names,
        normal_classes=active_profile.normal_classes,
        mode="quick" if mode == "quick" else "detailed",
        user_question=user_question,
        prompt_template=str(active_profile.prompts.get("template", "")),
        image_base64=image_b64,
        language=active_profile.analysis_language,
    )
    analysis = get_provider().analyze(req)
    return decision.to_dict(), analysis


def generate_advice(detections, user_question="", mode="quick") -> str:
    req = _legacy_to_request(detections, user_question=user_question, mode=mode)
    result = get_provider().analyze(req)
    if getattr(result, "error_code", None):
        raise ProviderUnavailableError("Analysis provider unavailable")
    return result.text


def generate_advice_stream(detections, user_question="", mode="quick", *, server_detection=False) -> Iterator[tuple[str, str]]:
    req = _legacy_to_request(detections, user_question=user_question, mode=mode, server_detection=server_detection)
    yield from get_provider().stream_checked(req)
