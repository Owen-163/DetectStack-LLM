# Roadmap

- [x] Model-agnostic `BaseDetector` + `ONNXDetector` + optional `UltralyticsDetector` + `MockDetector`
- [x] `BaseLLMProvider` + `OpenAICompatibleProvider` (supports vLLM/SGLang/custom fine-tuned models & optional VLM) + `OllamaProvider` + `MockProvider`
- [x] Deterministic `RuleEvaluator` + 6 YAML domain profiles
- [x] Standardized `POST /api/v1/inspect` API + `Dockerfile` / `compose.yaml`
- [x] Sanitized Android client (`com.detectstack.llm`) with runtime `.onnx` + `labels.txt` import
- [ ] Upgrade Android `onnxruntime-android` & CameraX dependencies for full 16 KB page-size alignment
- [ ] Migrate `apps/desktop/` from PyQt5 (GPL-3.0) to PySide6 (LGPL)
- [ ] Add native RT-DETR / Grounding DINO / TensorRT reference adapters
- [ ] Add multi-frame object tracking (`track_id`) and reproducible latency benchmark scripts
- [ ] Localize Web frontend assets for 100% air-gapped offline browser usage
- [ ] Publish Python package to PyPI (`pip install detectstack-llm`)
