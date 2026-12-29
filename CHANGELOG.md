# Changelog

## [Unreleased]

### Release audit hardening (candidate)
- Corrected detection evidence and profile rule evaluation, ONNX shape/box metadata and mixed Mock source labeling.
- Distinguish provider configuration and runtime failures; retain successful deterministic detections, with machine-readable AI failure status.
- Corrected video sample count, profile-aware PDF reporting and upload limits.
- Preserve Web history, disable stale export, and reflect the actual backend; Android local selection/SSE and media handling hardened (device build/run still requires validation).
- Restore Desktop user controls, on-demand analysis and resource cleanup; improve edge capture, package verification and Docker loopback defaults.
- Updated deployment, dependency and demo provenance disclosures.
- Fixed Android SDK 34 PDF-document cleanup compatibility; aligned service report and video statistics with the deterministic normal/abnormal/unknown rules, and declared Linux Qt runtime dependencies in CI; use exact declared PDF stream lengths in regression extraction to avoid flaky false failures.

### Added
- Runtime plugin registries: `register_detector()` / `unregister_detector()` / `list_detectors()` in `core/detectors/` and `register_provider()` / `unregister_provider()` / `list_providers()` in `core/providers/`.
- Server discovery and demo endpoints: `GET /api/v1/profiles`, `GET /api/v1/samples`, `GET /api/v1/samples/{filename}`, plus optional per-request `profile` parameter on `POST /api/v1/inspect`.
- Configurable `CORS_ALLOW_ORIGINS` middleware in `apps/server/` and documented in `.env.example`.
- Web workbench live runtime status bar (Profile / Detector / LLM / Mock badge), auto-synced confidence slider, and one-click sample image loader.
- English (`analysis_language: en`) output support in `RuleEvaluator` and `MockProvider`.
- Docker `HEALTHCHECK` and bundled sample images in `Dockerfile`.
- Automated doc link validator (`tests/test_docs_links.py`) and CI steps for `run_generic_profile.py` and `tests/web_history.cjs`.

### Fixed
- Cross-domain per-request `profile` override in `POST /api/v1/inspect`: `detect_result()` now resolves profile-matched `MockDetector` classes dynamically instead of sticking to the startup domain classes, and rejects incompatible fixed-weight detectors with HTTP `409 PROFILE_MODEL_MISMATCH`.
- Plugin registries: `register_detector()` and `register_provider()` now forbid overriding built-in names (`mock`, `onnx`, `ultralytics`, `ollama`, `openai_compatible`, `auto`), and `create_provider()` rejects unknown provider names or empty `openai_compatible` config instead of silently falling back to `MockProvider`.
- CORS policy split via `APP_ENV` (`local` vs `production`): local demos restrict implicit CORS to `localhost`/`127.0.0.1` instead of wildcard `*`, while `production` defaults to same-origin only and rejects wildcard `*`.
- Web workbench: isolated `#singleResultView` and `#batchResultView` inside `#results` (with a back-to-batch toggle) so batch diagnosis no longer destroys single-result DOM elements (`resultImg`); added expandable class list toggle for multi-class profiles like `generic_coco` (80 classes), honest status badges distinguishing `Mock` / `混合` / `待推理验证` / `已加载` (`detector_loaded`), removed duplicate `.info-card h3` CSS block, fixed stray closing `</div>`, and aligned `hydrateProfileFromServer()` with `window.DETECTSTACK_API_BASE`.
- Unified structured HTTP `503 PROVIDER_NOT_CONFIGURED` responses across `/api/health`, `/api/v1/inspect`, `/api/diagnose`, `/api/batch-diagnose`, and `/api/video-advice` when provider configuration raises `ValueError`.
- Includes cross-client fixes across Android, Web, Server, Desktop, LLM streaming, and headless Edge camera mode.

## [0.1.0] - 2026-12-29

### Added
- Initial open-source monorepo release of **DetectStack-LLM** (Dual-Plugin + Domain Profile architecture).
- Core contracts (`Detection`, `DetectionResult`, `ModelSpec`, `RuleDecision`, `AnalysisRequest`, `AnalysisResult`, `ProviderCapabilities`).
- Deterministic `RuleEvaluator` separating detection facts (`normal` / `abnormal` / `unknown`) from LLM explanations.
- Pluggable detectors: `ONNXDetector` (pure ONNX Runtime), optional `UltralyticsDetector` (lazy-loaded), and `MockDetector`.
- Pluggable LLM/VLM providers: `OpenAICompatibleProvider` (DeepSeek, OpenAI, Qwen, vLLM, SGLang, custom fine-tuned servers, optional vision input), `OllamaProvider`, and `MockProvider`.
- 6 YAML domain profiles under `profiles/` (`cucumber_disease`, `generic_coco`, `industrial_defect`, `safety_ppe`, `drone_patrol`, `custom_template`).
- FastAPI server with backward-compatible Web/Android routes plus standardized `POST /api/v1/inspect` endpoint.
- Docker Compose one-command startup (`DETECTOR_BACKEND=mock`, `LLM_PROVIDER=mock`, zero API key required).
- Sanitized Web workspace (`apps/web/`), Android Compose client with runtime `.onnx` + `labels.txt` import (`apps/android/`), PyQt5 desktop workstation (`apps/desktop/`), and PC/Raspberry Pi edge scripts (`edge/`).
- Automated unit, API, profile, and sanitization-guard test suite under `tests/`.
