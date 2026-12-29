"""Local Ollama provider wrapper (OpenAI-compatible endpoint, no API key required)."""

from __future__ import annotations

from core.providers.openai_compatible import OpenAICompatibleProvider


class OllamaProvider(OpenAICompatibleProvider):
    """Connects directly to a local Ollama server (`http://localhost:11434/v1`)."""

    def __init__(
        self,
        model: str = "qwen2.5:7b",
        base_url: str = "http://localhost:11434/v1",
        supports_vision: bool = False,
    ) -> None:
        super().__init__(
            api_key="ollama",
            base_url=base_url or "http://localhost:11434/v1",
            model=model or "qwen2.5:7b",
            supports_vision=supports_vision,
            provider_label="ollama",
        )
