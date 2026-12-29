# DetectStack-LLM

**Co-authors** · [MDM · LXY · ZJH](NOTICE)

**What did the detector find? Does it need attention? What should someone check next?**

DetectStack-LLM is an open-source framework for building visual inspection apps. Keep your object detector, define deterministic inspection rules in YAML, and [connect a compatible LLM, VLM, or fine-tuned model](docs/provider-integration.md#bring-your-own-fine-tuned-model) to turn raw bounding boxes into checklists, explanations, and PDF reports across Web, Android, Desktop, and Edge devices.

[中文文档](README_CN.md) · [Quick Start](docs/quickstart.md) · [Architecture](docs/architecture.md) · [Custom Detector](docs/model-integration.md) · [Custom LLM / Fine-Tuned Models](docs/provider-integration.md) · [Domain Profiles](docs/profile-guide.md)

![License](https://img.shields.io/badge/License-Apache--2.0-blue.svg)
![Python](https://img.shields.io/badge/Python-3.10%2B-3776AB.svg)
![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84.svg)
![ONNX](https://img.shields.io/badge/Runtime-ONNX%20%7C%20Optional%20Ultralytics-005CED.svg)
![Docker](https://img.shields.io/badge/Docker-Zero%20API%20Key%20Demo-2496ED.svg)

<p align="center">
  <img src="assets/demos/overview_demo.gif" alt="Reference multi-terminal app built on DetectStack-LLM" width="820" />
  <br />
  <em>Reference multi-terminal application built on DetectStack-LLM (Web, Desktop, Android). No private model weights or training data are bundled.</em>
</p>

---

## Why DetectStack-LLM?

Most vision repos stop at bounding boxes and raw class IDs. DetectStack-LLM separates **detection**, **rules**, and **reasoning** into inspectable, swappable layers:

- **Model-Agnostic Detection (`core/detectors/`)**: Swap between pure **ONNX Runtime** (MIT-licensed runtime, Apache-2.0 framework adapter, no PyTorch required), optional **Ultralytics** (YOLOv8–v11, RT-DETR, YOLO-World), `MockDetector`, or register your own `BaseDetector` subclass via `register_detector()` (Grounding DINO, MMDetection, TensorRT, remote HTTP).
- **Deterministic Rules (`core/rules/`)**: `RuleEvaluator` classifies observations (`normal` / `abnormal` / `unknown`) independently of the LLM, so the supplied profiles classify empty detections as unknown rather than healthy or OK.
- **Pluggable LLM / VLM / Fine-Tuned Model Interface (`core/providers/`)**: Connect **OpenAI-compatible APIs** (DeepSeek, OpenAI, Qwen), **self-hosted fine-tuned endpoints** (**vLLM / SGLang / LLaMA-Factory API** with `AI_EXTRA_BODY`), **local Ollama**, optional **VLM vision inputs**, zero-key `MockProvider`, or custom `register_provider()` adapters.
- **YAML Domain Profiles (`profiles/`)**: Switch classes, colors, severities, deterministic rules, and prompt templates with `DOMAIN_PROFILE` — zero core code edits required.
- **Four-Terminal Monorepo**: FastAPI server + Web workbench, Android Compose app (with runtime `.onnx` + `labels.txt` import), PyQt5 desktop workstation, and PC/Raspberry Pi edge capture scripts.

---

## Quick Start

### Option A: Docker Compose (Zero API Key, Zero Weights)

```bash
docker compose up -d
```

Open **http://localhost:7860** (click **加载示例图** / Load Sample to test immediately) or explore the interactive API docs at **http://localhost:7860/docs**. Default settings use `DETECTOR_BACKEND=mock` and `LLM_PROVIDER=mock`. A first build may take several minutes and needs network access for dependencies. The Web UI currently loads public CDN assets; a zero-key demo is not a fully air-gapped browser demo.

### Option B: Python SDK (Embed Directly in Your App)

From the checked-out repository, run `pip install -e .` before the example below.

```python
import numpy as np
from core.contracts import AnalysisRequest
from core.detectors import create_detector
from core.profiles import load_profile
from core.providers import create_provider
from core.rules import RuleEvaluator

profile = load_profile("industrial_defect")
detector = create_detector(backend="mock", profile=profile)
provider = create_provider(provider="mock")

det_res = detector.detect(np.zeros((480, 640, 3), dtype=np.uint8), conf=0.5)
rule = RuleEvaluator.evaluate(det_res, profile)
analysis = provider.analyze(
    AnalysisRequest(
        detection_result=det_res,
        rule_decision=rule,
        profile_id=profile.profile_id,
        profile_name=profile.name,
        class_display_names=profile.class_display_names,
        normal_classes=profile.normal_classes,
        language=profile.analysis_language,
    )
)
print(rule.status, analysis.summary)
```

Run the runnable version in [examples/generic_detection/run_generic_profile.py](examples/generic_detection/run_generic_profile.py).

### Option C: Local Server & HTTP API

```bash
pip install -e .
cp .env.example .env
python apps/server/app.py
```

Inspect an image (optionally passing `profile` and a follow-up `question`) or list available profiles and backends:

```bash
curl -X POST http://localhost:7860/api/v1/inspect \
  -F "image=@examples/cucumber/samples/leaf_blight_1.jpg" \
  -F "profile=cucumber_disease" \
  -F "question=Which features should be checked next?" \
  -F "mode=quick"

curl http://localhost:7860/api/v1/profiles
```

---

## Architecture & Four-Terminal Matrix

```mermaid
flowchart LR
    subgraph Edge["Edge Layer (edge/)"]
        PC["PC / USB Camera\nlive_camera.py"]
        RPi["Raspberry Pi / SBC\ndetect_auto.py"]
    end

    subgraph Core["DetectStack-LLM Core (core/)"]
        Det["BaseDetector\nONNX | Ultralytics* | Mock | Custom"]
        Prof["Domain Profiles\nprofiles/*.yaml"]
        Rule["RuleEvaluator\nnormal / abnormal / unknown"]
        LLM["BaseLLMProvider\nOpenAI-Compat | vLLM | Ollama | Mock"]
    end

    subgraph Apps["Multi-Terminal Apps (apps/)"]
        Srv["FastAPI Server\n/api/v1/inspect & Legacy Routes"]
        Web["Web Workbench\napps/web/"]
        And["Android App (Compose)\nRuntime ONNX + Manual LAN"]
        Desk["Desktop Workstation\napps/desktop/ (PyQt5*)"]
    end

    Edge -->|frames / images| Det
    Det --> Rule
    Prof --> Det
    Prof --> Rule
    Prof --> LLM
    Rule --> LLM
    Core --> Srv
    Srv <-->|REST / SSE / PDF| Web
    Srv <-->|Manual LAN HTTP/SSE| And
    Core --> Desk
```

> `*` Optional strong-copyleft adapters (`ultralytics` AGPL-3.0, `PyQt5` GPL-3.0) are isolated from the Apache-2.0 core. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

| Capability | Web (`apps/web/`) | Android (`apps/android/`) | Desktop (`apps/desktop/`) | Edge (`edge/`) |
|---|:---:|:---:|:---:|:---:|
| Single-image detection | ✓ | ✓ | ✓ | — |
| Batch / folder detection | ✓ | — | ✓ | — |
| Video frame detection | ✓ | ✓ | ✓ | — |
| Live camera detection | ✓ | ✓ (CameraX) | ✓ | ✓ |
| On-device offline inference | via local server | ✓ (runtime `.onnx` import) | ✓ | ✓ |
| LLM / VLM analysis | ✓ (via server; streaming supported) | ✓ (manual LAN server; streaming supported) | ✓ (text analysis) | — |
| PDF report export | ✓ | ✓ (local PDF) | — | — |
| History & trend dashboard | ✓ (profile-scoped) | ✓ (empty on fresh install) | — | — |
| Auto-capture on target | — | — | — | ✓ (optional prefilter) |

<details>
<summary>Repository layout</summary>

- `core/` — Model-agnostic contracts, YAML profile loader, `RuleEvaluator`, detector & LLM provider plugins
- `profiles/` — 6 built-in YAML domain profiles (`cucumber_disease`, `generic_coco`, `industrial_defect`, `safety_ppe`, `drone_patrol`, `custom_template`)
- `apps/server/` — FastAPI backend (`/api/v1/inspect`, `/api/v1/profiles`, `/api/v1/samples`, and legacy Web/Android routes)
- `apps/web/` — Zero-build single-page Web workbench (adapts dynamically to the active profile)
- `apps/android/` — Kotlin + Jetpack Compose Android client (`com.detectstack.llm`, runtime `.onnx` + `labels.txt` import, manual LAN config)
- `apps/desktop/` — Optional PyQt5 local workstation
- `edge/` — Generalized PC USB camera & Raspberry Pi capture/detection scripts
- `models/` — ONNX export tool (`export_onnx.py`), open-source weight downloader (`download_model.py`), and model card template (no weights committed)
- `examples/` — Reference cucumber samples, generic profile switcher, and `BaseDetector` custom example
- `docs/` — Quickstart, architecture, model/provider integration, and profile guides
- `tests/` — Automated unit, profile, API, link-check, and sanitization-guard tests

</details>

---

## Plug In Your Own Model, LLM & Domain Profile

1. **Choose or copy a profile** under [profiles/](profiles/) (e.g., `industrial_defect`, `safety_ppe`, `generic_coco`, or `custom_template`) and set `DOMAIN_PROFILE`.
2. **Attach your detector** (`DETECTOR_BACKEND=onnx` with `MODEL_PATH=models/best.onnx`, optional `ultralytics`, or `register_detector()`). Export `.pt → .onnx` with `models/export_onnx.py`, or grab public pretrained checkpoints from [models/README.md](models/README.md).
3. **Connect your LLM / VLM / fine-tuned model** in `.env`:

```env
DOMAIN_PROFILE=industrial_defect
DETECTOR_BACKEND=onnx
MODEL_PATH=models/best.onnx

LLM_PROVIDER=openai_compatible
AI_BASE_URL=http://localhost:8000/v1
AI_API_KEY=your_key_or_EMPTY
AI_MODEL=your-finetuned-model
AI_SUPPORTS_VISION=false
```

Guides: [Custom Detector](docs/model-integration.md) · [Custom LLM / Fine-Tuned Models](docs/provider-integration.md) · [Domain Profiles](docs/profile-guide.md).

---

## What Can You Build?

Pair any trained detector with a domain YAML profile and an LLM familiar with your field:

| Application | What the detector finds | How the interpretation model helps |
| --- | --- | --- |
| Manufacturing | Cracks, dents, or scratches on parts | List what to remeasure and document for each defect type and severity |
| Crop protection | Leaf spots or signs of pest damage | Compare similar symptoms and suggest which parts to inspect next |
| Construction safety | Workers missing helmets or high-visibility vests | Summarize footage for human review and draft a shift briefing |
| Power line inspection | Damaged insulators or debris in drone imagery | Draft a work order with points for the field crew to verify |
| Warehousing | Crushed cartons, wet packaging, or leaning pallets | Prepare a receiving checklist and draft a damage report |
| Retail | Shelf gaps or missing price tags | Separate locations needing restocking from those needing price checks |
| Road maintenance | Potholes, cracks, or faded markings | Group findings by damage type and list measurements to take on site |
| Wildlife monitoring | Animals in camera trap images | Summarize candidate species and flag low-confidence records for review |

---

## Built-In Reference Example (`cucumber_disease` Profile)

Our first end-to-end application on this stack is an agricultural leaf inspection workflow ([cucumber_disease.yaml](profiles/cucumber_disease.yaml), with 10 sample photos under [examples/cucumber/samples/](examples/cucumber/samples/)): a detector locates candidate lesions, `RuleEvaluator` assigns `normal` / `abnormal` / `unknown`, and the LLM answers follow-up questions and generates a structured 7-section PDF report. Private model weights and training data are excluded.

<details>
<summary>View reference screenshots (Web / Demo Dashboard / Edge Frame)</summary>

| Web Workbench | Staged Demo Dashboard (180d) | Edge + PiP Reference Frame |
|:---:|:---:|:---:|
| ![Web Home](assets/demos/web_home.png) | ![Dashboard 180d](assets/demos/web_dashboard_180d.png) | ![Drone PiP](assets/demos/edge_drone_demo.png) |

</details>

---

## Roadmap & Visual Agents Proposal

The framework currently handles single-pass **detection → rules → explanation**. A natural next step we want to explore is **closing the follow-up loop with visual agents**: looking up prior inspections for the same asset or plot, scheduling a re-inspection with human approval, and comparing before/after records into a reviewable summary.

**This workflow is a proposal and is not yet built in.** See [ROADMAP.md](ROADMAP.md) for current engineering milestones, [open an issue](https://github.com/Owen-163/DetectStack-LLM/issues) to share your field workflow, or read [CONTRIBUTING.md](CONTRIBUTING.md) to contribute code, profiles, or examples.

---

## Deployment Safety

This is a reference framework, not an authenticated multi-tenant production service out of the box. Use a trusted local network for demos; before exposing it beyond that network, deploy behind authenticated access control and HTTPS, impose request/upload/rate limits, and review provider costs and image-data handling. CORS is not authentication. Docker Compose exposes the host port on loopback by default (`APP_BIND_ADDRESS=127.0.0.1`); changing `APP_PORT` changes the host mapping only. For trusted LAN Android access configure the host bind explicitly. Direct Python startup listens on all interfaces; protect it with a firewall or reverse proxy. See [SECURITY.md](SECURITY.md).

## License & Governance

- Framework core, profiles, server, web UI, Android client, and ONNX runtime adapter are licensed under **Apache-2.0** (see [LICENSE](LICENSE)).
- Third-party dependencies (including fpdf2 LGPL-3.0, optional `ultralytics` AGPL-3.0 and `PyQt5` GPL-3.0/commercial) and separate model/data asset rights are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
