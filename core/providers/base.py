"""Abstract LLM/VLM provider interface for pluggable reasoning & custom fine-tuned models."""

from __future__ import annotations

from abc import ABC, abstractmethod
from collections.abc import Iterator

from core.contracts.models import AnalysisRequest, AnalysisResult, ProviderCapabilities


class ProviderUnavailableError(RuntimeError):
    """Upstream analysis is unavailable; do not expose response bodies or credentials."""


class BaseLLMProvider(ABC):
    """Implement this class to attach any cloud API, vLLM/SGLang fine-tuned model, or local HF LoRA."""

    @abstractmethod
    def capabilities(self) -> ProviderCapabilities:
        """Declare supported features (vision, streaming, JSON schema, mock)."""

    @abstractmethod
    def analyze(self, request: AnalysisRequest) -> AnalysisResult:
        """Run synchronous structured analysis."""

    @abstractmethod
    def stream(self, request: AnalysisRequest) -> Iterator[tuple[str, str]]:
        """Yield incremental `(thinking_text, content_text)` tuples."""

    def stream_checked(self, request: AnalysisRequest) -> Iterator[tuple[str, str]]:
        """Streaming API with an explicit failure path; custom legacy providers still work."""
        yield from self.stream(request)
