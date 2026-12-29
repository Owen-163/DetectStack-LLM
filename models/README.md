# Models Directory

No private fine-tuned weights (such as our project's `best.pt` / `best.onnx`) or AGPL-licensed model weights are bundled in this repository. Use [`download_model.py`](download_model.py) or the official links below to grab a public pretrained checkpoint.

## Public Open-Source Pretrained Weights

### 1. Out-of-the-Box YOLO-Format Weights (COCO 80 Classes — matches `profiles/generic_coco.yaml` & `labels/coco80.txt`)

| Model | Direct Download | Format | Upstream License | Notes |
|---|---|---|---|---|
| **YOLO11n** | [yolo11n.pt](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11n.pt) | `.pt` (exportable to `.onnx`) | **AGPL-3.0** / Enterprise | Fastest starter; works with `DETECTOR_BACKEND=ultralytics` or after ONNX export with `ONNXDetector` & Android |
| **YOLO11s** | [yolo11s.pt](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11s.pt) | `.pt` | **AGPL-3.0** / Enterprise | Higher accuracy COCO 80-class checkpoint |
| **YOLOv8n** | [yolov8n.pt](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolov8n.pt) | `.pt` | **AGPL-3.0** / Enterprise | Lightweight YOLOv8 COCO 80-class checkpoint |
| **YOLOv8s** | [yolov8s.pt](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolov8s.pt) | `.pt` | **AGPL-3.0** / Enterprise | Balanced YOLOv8 COCO 80-class checkpoint |
| All Releases | [Ultralytics Assets Releases](https://github.com/ultralytics/assets/releases) | `.pt` | **AGPL-3.0** / Enterprise | Official Ultralytics release archive |

### 2. Permissive-License Open-Source Object Detectors (Verify Per-Model License)

| Project | Official Repo / Download | Upstream License | Integration Path |
|---|---|---|---|
| **YOLOX** | [Megvii-BaseDetection/YOLOX Releases](https://github.com/Megvii-BaseDetection/YOLOX/releases) (e.g., [yolox_s.onnx](https://github.com/Megvii-BaseDetection/YOLOX/releases/download/0.1.1rc0/yolox_s.onnx)) | **Apache-2.0** | Official `.onnx` weights; adapt output head via `BaseDetector` |
| **RT-DETR / RT-DETRv2** | [lyuwenyu/RT-DETR](https://github.com/lyuwenyu/RT-DETR) · [PekingU/rtdetr_r50vd (HF)](https://huggingface.co/PekingU/rtdetr_r50vd) | **Apache-2.0** | Real-time Transformer detector; adapt via `BaseDetector` |
| **RF-DETR** | [roboflow/rf-detr](https://github.com/roboflow/rf-detr) | **Nano / Small / Medium / Large: Apache-2.0**; **Atto / Femto / Pico / XL / 2XL: PML 1.0** | Check exact model size license before commercial use; adapt via `BaseDetector` |
| **MIT YOLO** | [WongKinYiu/YOLO](https://github.com/WongKinYiu/YOLO) | **MIT** | Permissive YOLO reimplementation; adapt via `BaseDetector` |

### 3. Active Community Hubs (Replacing Archived ONNX Model Zoo)

> Note: The legacy `github.com/onnx/models` repository is archived and stopped LFS model downloads on July 1, 2025. Use active hubs below instead:

- **[Hugging Face ONNX Object Detection Models](https://huggingface.co/models?pipeline_tag=object-detection&library=onnx)** — Active repository of downloadable `.onnx` object detection checkpoints.
- **[Hugging Face Object Detection Models](https://huggingface.co/models?pipeline_tag=object-detection)** — Search community checkpoints by task (agriculture, PPE safety, PCB defect, aerial patrol) and verify each model card's license.
- **[Roboflow Universe](https://universe.roboflow.com/)** — Public datasets and pretrained models for vertical fine-tuning.

---

## Helper Script (Recommended): `download_model.py`

```bash
# List available public models and licenses
python models/download_model.py --list

# Download yolo11n.pt, verify integrity, generate models/labels/coco80.txt, and print next steps
python models/download_model.py --model yolo11n

# Download and export to ONNX in one command (requires optional deps below)
python models/download_model.py --model yolo11n --export-onnx --imgsz 640
```

`download_model.py` never overwrites existing weights, label files, or `.env` unless `--force` is passed.

---

## 1-Minute Real-Model Quickstart (`generic_coco`)

### 1. Install Optional Export Dependencies (if using `.pt` or exporting `.onnx`)

```bash
pip install -e ".[ultralytics]"
pip install onnx onnxslim
```

### 2. Download & Export `yolo11n`

```bash
python models/download_model.py --model yolo11n
python models/export_onnx.py --weights models/yolo11n.pt --imgsz 640
```

*(Alternatively download [yolo11n.pt](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11n.pt) directly into `models/`.)*

### 3. Start Any Terminal

- **Web / FastAPI Server** (via `.env`):
  ```env
  DOMAIN_PROFILE=generic_coco
  DETECTOR_BACKEND=onnx
  MODEL_PATH=models/yolo11n.onnx
  ```
  Then run `python apps/server/app.py`. *(Or use `DETECTOR_BACKEND=ultralytics` and `MODEL_PATH=models/yolo11n.pt`.)*
- **Desktop Workstation**: set `DOMAIN_PROFILE=generic_coco` in `.env` before starting, then run `python apps/desktop/gui.py`, click **选择模型**, and select `models/yolo11n.onnx` or `models/yolo11n.pt`.
- **PC / USB Camera Edge** *(CLI flags — Edge scripts do NOT read `.env`)*:
  ```bash
  python edge/pc/live_camera.py --backend onnx --model models/yolo11n.onnx --profile generic_coco --camera 0
  ```
- **Raspberry Pi Edge** *(CLI flags — Edge scripts do NOT read `.env`)*:
  ```bash
  python edge/raspberry_pi/detect_auto.py --backend onnx --model models/yolo11n.onnx --profile generic_coco --camera 0
  ```
- **Android Offline Inference**:
  1. Copy `models/yolo11n.onnx` and [`models/labels/coco80.txt`](labels/coco80.txt) to the phone.
  2. Open **Profile → Settings → Local Detection Model**.
  3. Tap **Import `.onnx`** and **Import Labels**, then switch to **Local Model**.

---

## Compatibility & License Notes

- **Output tensor format**: The built-in `ONNXDetector` natively decodes standard anchor-free YOLO-style tensors shaped `[1, 4 + C, N]` or `[1, N, 4 + C]` (`cx, cy, w, h + class_scores`, configurable via `output_layout`). Other output heads (YOLOX, RT-DETR, RF-DETR, MMDetection, PaddleDetection) integrate cleanly by subclassing `BaseDetector` — see [examples/custom_detector/custom_detector_example.py](../examples/custom_detector/custom_detector_example.py) and [docs/model-integration.md](../docs/model-integration.md).
- **Upstream licenses**: Exporting an **AGPL-3.0** `.pt` checkpoint (such as Ultralytics YOLO weights) to `.onnx` does **not** automatically remove the original model's license obligations. Verify the exact upstream license of any checkpoint before commercial redistribution.
