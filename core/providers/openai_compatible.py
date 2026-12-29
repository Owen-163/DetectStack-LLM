"""OpenAI-compatible provider supporting cloud APIs, vLLM, SGLang, LLaMA-Factory, and optional VLM."""

from __future__ import annotations

from collections.abc import Iterator
import json
from typing import Any

from core.contracts.models import AnalysisRequest, AnalysisResult, ProviderCapabilities
from core.providers.base import BaseLLMProvider, ProviderUnavailableError


def _source_warning(request: AnalysisRequest) -> str:
    if not request.detection_result.is_mock:
        return ""
    return ("[MOCK INPUT] Detection boxes and scores are synthetic demo data, not real observations."
            if (request.language or "").lower().startswith("en")
            else "[模拟检测] 检测框和置信度为演示数据，不代表真实图像观测。")


def _build_prompt(request: AnalysisRequest) -> str:
    warning = _source_warning(request)
    prefix = warning + "\n" if warning else ""
    if request.detection_result.detections:
        items = [
            f"{request.class_display_names.get(d.class_name, d.class_name)} (confidence={d.confidence:.2f}, id={d.id})"
            for d in request.detection_result.detections
        ]
        det_summary = ", ".join(items)
    else:
        det_summary = "No targets detected."

    detail_hint = (
        "Keep each section concise (1-2 sentences)."
        if request.mode == "quick"
        else "Provide clear, thorough explanations for each section."
    )
    if request.prompt_template:
        return prefix + request.prompt_template.format(
            detections=det_summary,
            status=request.rule_decision.status,
            severity=request.rule_decision.severity,
            question=request.user_question or "",
            detail_hint=detail_hint,
        )

    return prefix + (
        f"You are an expert visual inspection assistant for '{request.profile_name}'.\n"
        f"Deterministic status: {request.rule_decision.status} (severity: {request.rule_decision.severity}).\n"
        f"Detections: {det_summary}\n"
        f"User question: {request.user_question or 'Provide structured analysis and recommendations.'}\n\n"
        "Respond strictly using 7 numbered lines ('1. Title: Content'):\n"
        "1. Overview\n2. Possible Causes\n3. Risk Assessment\n4. Action Plan\n"
        "5. Prevention & Maintenance\n6. Similar Cases Distinction\n7. Safety & Review Notes\n\n"
        f"{detail_hint}"
    )


class OpenAICompatibleProvider(BaseLLMProvider):
    """Connects to OpenAI, DeepSeek, Qwen, vLLM, SGLang, or custom fine-tuned model servers."""

    def __init__(
        self,
        api_key: str = "",
        base_url: str = "",
        model: str = "",
        supports_vision: bool = False,
        extra_body_json: str = "",
        provider_label: str = "openai_compatible",
    ) -> None:
        self.api_key = api_key
        self.base_url = base_url
        self.model = model
        self.supports_vision = supports_vision
        self.provider_label = provider_label
        self.extra_body: dict[str, Any] = {}
        if extra_body_json:
            try:
                parsed = json.loads(extra_body_json)
            except json.JSONDecodeError as exc:
                raise ValueError("AI_EXTRA_BODY must be a JSON object.") from exc
            if not isinstance(parsed, dict):
                raise ValueError("AI_EXTRA_BODY must be a JSON object.")
            self.extra_body = parsed

    def capabilities(self) -> ProviderCapabilities:
        return ProviderCapabilities(
            provider_name=self.provider_label,
            model_name=self.model or "unconfigured",
            supports_vision=self.supports_vision,
            supports_streaming=True,
            supports_json_schema=False,
            is_mock=False,
        )

    def _get_client(self):
        from openai import OpenAI

        kwargs: dict[str, Any] = {"api_key": self.api_key or "EMPTY"}
        if self.base_url:
            kwargs["base_url"] = self.base_url
        return OpenAI(**kwargs)

    def _messages(self, request: AnalysisRequest) -> list[dict[str, Any]]:
        prompt = _build_prompt(request)
        if self.supports_vision and request.image_base64:
            return [
                {
                    "role": "user",
                    "content": [
                        {"type": "text", "text": prompt},
                        {
                            "type": "image_url",
                            "image_url": {"url": f"data:image/jpeg;base64,{request.image_base64}"},
                        },
                    ],
                }
            ]
        return [{"role": "user", "content": prompt}]

    def analyze(self, request: AnalysisRequest) -> AnalysisResult:
        warning = _source_warning(request)
        source_limits = [warning] if warning else []
        max_tokens = 2000 if request.mode == "quick" else 4000
        kwargs: dict[str, Any] = {
            "model": self.model,
            "messages": self._messages(request),
            "temperature": 0.5,
            "max_tokens": max_tokens,
        }
        if self.extra_body:
            kwargs["extra_body"] = self.extra_body

        try:
            resp = self._get_client().chat.completions.create(**kwargs)
            text = resp.choices[0].message.content or ""
            if not text.strip():
                raise ProviderUnavailableError("No analysis received.")
            return AnalysisResult(
                status=request.rule_decision.status,
                summary=request.rule_decision.summary,
                text=text,
                limitations=source_limits,
                provider_name=self.provider_label,
                model_name=self.model,
                is_mock=False,
            )
        except Exception as e:
            return AnalysisResult(
                status=request.rule_decision.status,
                summary=request.rule_decision.summary,
                text=f"LLM request failed: {type(e).__name__}",
                limitations=source_limits + ["Check the provider endpoint, model ID and credentials."],
                error_code="PROVIDER_UNAVAILABLE",
                provider_name=self.provider_label,
                model_name=self.model,
                is_mock=False,
            )

    def stream(self, request: AnalysisRequest) -> Iterator[tuple[str, str]]:
        """Keep the legacy string-error contract for SDK callers."""
        try:
            yield from self.stream_checked(request)
        except ProviderUnavailableError as exc:
            yield "", str(exc)

    def stream_checked(self, request: AnalysisRequest) -> Iterator[tuple[str, str]]:
        max_tokens = 2000 if request.mode == "quick" else 4000
        kwargs: dict[str, Any] = {
            "model": self.model,
            "messages": self._messages(request),
            "temperature": 0.5,
            "max_tokens": max_tokens,
            "stream": True,
        }
        if self.extra_body:
            kwargs["extra_body"] = self.extra_body

        try:
            stream = self._get_client().chat.completions.create(**kwargs)
            reasoning = ""
            content = ""
            last_r = 0
            last_c = 0
            for chunk in stream:
                if not chunk.choices:
                    continue
                delta = chunk.choices[0].delta
                rc = getattr(delta, "reasoning_content", None)
                if rc:
                    reasoning += rc
                    if len(reasoning) - last_r >= 30:
                        last_r = len(reasoning)
                        yield reasoning, ""
                if delta.content:
                    content += delta.content
                    if len(content) - last_c >= 20:
                        last_c = len(content)
                        yield "", content
            if not content.strip():
                raise ProviderUnavailableError("LLM streaming failed: empty response.")
            yield reasoning, content
        except ProviderUnavailableError:
            raise
        except Exception as e:
            raise ProviderUnavailableError(f"LLM streaming failed: {type(e).__name__}") from None
