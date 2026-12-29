# Quick Start Guide

## 1. Zero-Key Demo via Docker Compose

```bash
docker compose up -d
```

Visit `http://localhost:7860`. Default settings use `DETECTOR_BACKEND=mock` and `LLM_PROVIDER=mock` so you can explore the full UI, API, and PDF export without weights or API keys. The first build requires dependency downloads; the Web UI still uses public CDN resources. Use this demo on a trusted local network; see [Security Policy](../SECURITY.md) before exposing it publicly.

## 2. Local Python Environment

```bash
pip install -e .
cp .env.example .env
python apps/server/app.py
```

## 3. Connecting Real Models

No private `best.pt` weights are bundled in this repo. Use the helper script or browse curated open-source pretrained links in [models/README.md](../models/README.md):

```bash
# Download official COCO 80-class yolo11n.pt + verify + generate models/labels/coco80.txt
python models/download_model.py --model yolo11n

# Optional: export to ONNX for pure ONNX Runtime and Android
pip install -e ".[ultralytics]"
pip install onnx onnxslim
python models/export_onnx.py --weights models/yolo11n.pt --imgsz 640
```

- **Web / Server (`.env`)**: set `DOMAIN_PROFILE=generic_coco`, `DETECTOR_BACKEND=onnx`, and `MODEL_PATH=models/yolo11n.onnx` (or `DETECTOR_BACKEND=ultralytics` + `MODEL_PATH=models/yolo11n.pt`).
- **Edge CLI** *(Edge scripts read CLI flags, not `.env`)*:
  ```bash
  python edge/pc/live_camera.py --backend onnx --model models/yolo11n.onnx --profile generic_coco --camera 0
  python edge/raspberry_pi/detect_auto.py --backend onnx --model models/yolo11n.onnx --profile generic_coco --camera 0
  ```
- **Android**: import `models/yolo11n.onnx` and [`models/labels/coco80.txt`](../models/labels/coco80.txt) under **Profile → Settings → Local Detection Model**.
- **Local Ollama**: start Ollama, pull a model (e.g., `qwen2.5:7b`), set `LLM_PROVIDER=ollama` and `AI_MODEL=qwen2.5:7b`.
- **Cloud or self-hosted vLLM / SGLang fine-tuned LLM**: set `LLM_PROVIDER=openai_compatible`, `AI_BASE_URL`, `AI_API_KEY`, and `AI_MODEL`.
