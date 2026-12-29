"""LLM/VLM provider factory."""

from __future__ import annotations

from typing import Callable
from core.providers.base import BaseLLMProvider
from core.providers.mock_provider import MockProvider
from core.providers.ollama_provider import OllamaProvider
from core.providers.openai_compatible import OpenAICompatibleProvider

_BUILTIN_PROVIDERS = ("mock", "ollama", "openai_compatible")
_RESERVED_PROVIDERS = {"auto"} | set(_BUILTIN_PROVIDERS)
_CUSTOM_PROVIDERS: dict[str, Callable[..., BaseLLMProvider]] = {}


def register_provider(name: str, factory: Callable[..., BaseLLMProvider]) -> None:
    """Register a custom LLM/VLM provider factory at runtime."""
    key = (name or "").strip().lower()
    if not key:
        raise ValueError("Provider name must be a non-empty string.")
    if key in _RESERVED_PROVIDERS:
        raise ValueError(f"Cannot override built-in/reserved provider name '{key}'.")
    if not callable(factory):
        raise ValueError("Provider factory must be callable.")
    _CUSTOM_PROVIDERS[key] = factory


def unregister_provider(name: str) -> None:
    """Remove a previously registered custom provider if present."""
    key = (name or "").strip().lower()
    _CUSTOM_PROVIDERS.pop(key, None)


def list_providers() -> list[str]:
    """Return sorted built-in and custom registered provider names."""
    return sorted(set(_BUILTIN_PROVIDERS) | set(_CUSTOM_PROVIDERS))


def create_provider(
    provider: str = "auto",
    api_key: str = "",
    base_url: str = "",
    model: str = "",
    supports_vision: bool = False,
    extra_body_json: str = "",
) -> BaseLLMProvider:
    name = (provider or "auto").strip().lower()

    if name == "mock":
        return MockProvider()

    if name == "ollama":
        return OllamaProvider(
            model=model or "qwen2.5:7b",
            base_url=base_url or "http://localhost:11434/v1",
            supports_vision=supports_vision,
        )

    if name == "openai_compatible":
        if not model.strip():
            raise ValueError("AI_MODEL is required when LLM_PROVIDER=openai_compatible.")
        if not api_key and not base_url:
            raise ValueError(
                "AI_API_KEY or AI_BASE_URL is required when LLM_PROVIDER=openai_compatible."
            )
        return OpenAICompatibleProvider(
            api_key=api_key,
            base_url=base_url,
            model=model,
            supports_vision=supports_vision,
            extra_body_json=extra_body_json,
        )

    if name in _CUSTOM_PROVIDERS:
        return _CUSTOM_PROVIDERS[name](
            api_key=api_key,
            base_url=base_url,
            model=model,
            supports_vision=supports_vision,
            extra_body_json=extra_body_json,
        )

    if name == "auto":
        # Auto mode: use OpenAI-compatible only when explicitly configured; else safe MockProvider
        if (api_key or base_url) and model:
            return OpenAICompatibleProvider(
                api_key=api_key,
                base_url=base_url,
                model=model,
                supports_vision=supports_vision,
                extra_body_json=extra_body_json,
            )
        return MockProvider()

    available = ", ".join(["auto"] + list_providers())
    raise ValueError(
        f"Unsupported LLM provider: '{provider}'. Expected one of: {available}."
    )
