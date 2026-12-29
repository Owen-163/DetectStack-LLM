# Architecture & API Protocol

## 1. Layered Design

1. **`core/contracts/`** defines standardized dataclasses (`Detection`, `DetectionResult`, `ModelSpec`, `RuleDecision`, `AnalysisRequest`, `AnalysisResult`, `ProviderCapabilities`).
2. **`core/profiles/`** loads `profiles/*.yaml` domain configurations (class names, colors, severities, deterministic rules, prompt template, report headers).
3. **`core/rules/`** evaluates detections deterministically (`normal`, `abnormal`, or `unknown`) before calling any LLM.
4. **`core/detectors/`** abstracts object detection behind `BaseDetector`. Default core supports `ONNXDetector` (pure `onnxruntime`) and `MockDetector`; `UltralyticsDetector` is lazily imported only when explicitly requested.
5. **`core/providers/`** abstracts LLM/VLM reasoning behind `BaseLLMProvider` (`OpenAICompatibleProvider`, `OllamaProvider`, `MockProvider`).

## 2. Server Endpoints (`apps/server/app.py`)

| Endpoint | Method | Purpose |
|---|---|---|
| `/api/v1/inspect` | POST | Standardized JSON pipeline: `detection_result` + `rule_decision` + `analysis` (accepts optional `profile` form field) |
| `/api/v1/profiles` | GET | List available domain profiles, registered detector backends, and LLM providers |
| `/api/v1/samples` | GET | List curated demo sample images bundled under `examples/cucumber/samples/` |
| `/api/v1/samples/{filename}` | GET | Serve a curated demo sample image (safe basename-only lookup) |
| `/api/health` | GET | Service health, active profile, detector backend, provider capabilities, `mock_mode` |
| `/docs` | GET | Interactive OpenAPI (Swagger UI) documentation |
| `/` | GET | Web workbench (`apps/web/index.html`) |
| `/api/detect` | POST | Fast detection-only endpoint for live camera frames |
| `/api/diagnose` | POST | Legacy single-image detection + analysis |
| `/api/diagnose-stream` | POST | SSE streaming detection + analysis (`detection`, `thinking`, `advice_chunk`, `advice_done`, `done`) |
| `/api/batch-diagnose` | POST | Batch multi-image diagnosis |
| `/api/video-detect` | POST | Video frame-by-frame detection and statistics |
| `/api/export-pdf` | POST | Single-image PDF report export |
| `/api/batch-export-pdf` | POST | Batch PDF report export |
| `/api/video-export-pdf` | POST | Video PDF report export |
| `/api/video-advice` | POST | LLM recommendation from aggregated video statistics |
| `/api/tts` | POST | Optional Edge-TTS speech synthesis |

## 3. Android LAN Communication

The Android client (`apps/android/`) communicates with `apps/server/` over LAN using a user-entered server URL in **Settings** (no automatic subnet scanning, no hardcoded private IP). It also supports fully offline on-device detection via `LocalDetectorEngine` once the user imports an `.onnx` model.

CORS policy separates local demos from production deployments via `APP_ENV`:
- `APP_ENV=local` (default): automatically permits `localhost` / `127.0.0.1` origins when `CORS_ALLOW_ORIGINS` is unset.
- `APP_ENV=production`: blocks cross-origin requests by default (same-origin only) and disallows wildcard `*` in `CORS_ALLOW_ORIGINS`; configure explicit comma-separated origins (e.g., `https://app.example.com`).
