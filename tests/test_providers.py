import os
import sys
import unittest
from types import SimpleNamespace
from unittest.mock import patch

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from core.contracts import AnalysisRequest, Detection, DetectionResult
from core.profiles import load_profile
from core.providers import (
    MockProvider,
    OllamaProvider,
    OpenAICompatibleProvider,
    create_provider,
    list_providers,
    register_provider,
    unregister_provider,
)
from core.rules import RuleEvaluator


class TestProviders(unittest.TestCase):
    def _sample_request(self):
        profile = load_profile("industrial_defect")
        det_res = DetectionResult(
            model_id="mock",
            image_width=640,
            image_height=480,
            detections=[Detection("d1", 0, "scratch", 0.88, (10, 10, 100, 100))],
            inference_ms=1.0,
        )
        decision = RuleEvaluator.evaluate(det_res, profile)
        return AnalysisRequest(
            detection_result=det_res,
            rule_decision=decision,
            profile_id=profile.profile_id,
            profile_name=profile.name,
            class_display_names=profile.class_display_names,
            normal_classes=profile.normal_classes,
        )

    def test_mock_provider_analyze_and_stream(self):
        prov = create_provider("mock")
        self.assertIsInstance(prov, MockProvider)
        self.assertTrue(prov.capabilities().is_mock)

        req = self._sample_request()
        res = prov.analyze(req)
        self.assertTrue(res.is_mock)
        self.assertEqual(res.status, "abnormal")
        self.assertIn("MOCK", res.text)

        chunks = list(prov.stream(req))
        self.assertGreaterEqual(len(chunks), 1)
        self.assertIn("MOCK", chunks[-1][1])

    def test_combined_stream_delta_preserves_answer(self):
        provider = OpenAICompatibleProvider(model="example")
        delta = SimpleNamespace(reasoning_content="progress", content="final answer")
        with patch.object(provider, "_get_client") as client:
            client.return_value.chat.completions.create.return_value = [
                SimpleNamespace(choices=[SimpleNamespace(delta=delta)])
            ]
            chunks = list(provider.stream(self._sample_request()))
        self.assertEqual(chunks[-1][1], "final answer")

    def test_provider_errors_do_not_echo_private_details(self):
        provider = OpenAICompatibleProvider(model="example")
        with patch.object(provider, "_get_client", side_effect=ValueError("internal detail")):
            result = provider.analyze(self._sample_request())
            self.assertNotIn("internal detail", str(result))
            self.assertNotIn("internal detail", str(list(provider.stream(self._sample_request()))))
            self.assertTrue(result.limitations)

    def test_openai_compatible_and_ollama_capabilities(self):
        p1 = OpenAICompatibleProvider(base_url="http://localhost:8000/v1", model="custom-lora", supports_vision=True)
        c1 = p1.capabilities()
        self.assertFalse(c1.is_mock)
        self.assertTrue(c1.supports_vision)
        self.assertEqual(c1.model_name, "custom-lora")

        p2 = OllamaProvider(model="qwen2.5:7b")
        c2 = p2.capabilities()
        self.assertEqual(c2.provider_name, "ollama")
        self.assertEqual(c2.model_name, "qwen2.5:7b")

    def test_custom_provider_registration(self):
        name = "test_custom_provider"
        try:
            register_provider(name, lambda **kwargs: MockProvider())
            self.assertIn(name, list_providers())
            prov = create_provider(name)
            self.assertIsInstance(prov, MockProvider)
            for reserved in ("auto", "mock", "ollama", "openai_compatible"):
                with self.assertRaises(ValueError):
                    register_provider(reserved, lambda **kwargs: MockProvider())
        finally:
            unregister_provider(name)
        self.assertNotIn(name, list_providers())

        with self.assertRaises(ValueError):
            create_provider("nonexistent_provider")
        with self.assertRaises(ValueError):
            create_provider("openai_compatible", api_key="", base_url="")

    def test_mock_provider_english_language(self):
        req = self._sample_request()
        req.language = "en"
        prov = MockProvider()
        res = prov.analyze(req)
        self.assertIn("Overview:", res.text)
        self.assertIn("MOCK Example", res.text)
        chunks = list(prov.stream(req))
        self.assertIn("No real LLM provider configured", chunks[0][0])


if __name__ == "__main__":
    unittest.main()
