# Model & Custom Detector Integration

DetectStack-LLM supports any object detector that produces pixel bounding boxes `(x1, y1, x2, y2)`, class ID/name, and confidence score.

> **Pretrained Weights**: Our private `best.pt` weights are not bundled. See [models/README.md](../models/README.md) for curated download links to public open-source COCO and vertical-domain weights (including Apache-2.0/MIT alternatives).

## Option 1: Export compatible YOLO `.pt` to ONNX

```bash
python models/export_onnx.py --weights path/to/your_model.pt --imgsz 640 --simplify
```

The built-in ONNX detector decodes supported YOLO-style output heads only. Verify the input format and label order. RT-DETR, YOLOX and other incompatible heads need their own `BaseDetector` adapter; exporting to ONNX alone does not make them compatible.

Set `.env`:

```env
DETECTOR_BACKEND=onnx
MODEL_PATH=models/best.onnx
```

## Option 2: Implement `BaseDetector`

Subclass `core.detectors.BaseDetector` (see [examples/custom_detector/custom_detector_example.py](../examples/custom_detector/custom_detector_example.py)):

- `model_spec() -> ModelSpec`: declare input dimensions, normalization, color format, and class list.
- `is_ready() -> bool`: report whether the runtime is initialized.
- `detect(image_bgr, conf, iou) -> DetectionResult`: return standardized `Detection` objects.

This interface enables developers to implement adapters for **RT-DETR**, **RF-DETR**, **Grounding DINO**, **MMDetection**, **PaddleDetection**, **TensorRT**, or remote inference microservices.

To register a custom backend at runtime without modifying `core/detectors/registry.py`, call `register_detector`:

```python
from core.detectors import list_detectors, register_detector

register_detector("my_detector", lambda model_path, profile, **kwargs: MyDetector(model_path))
print(list_detectors())  # includes "my_detector"
```

## Option 3: Android On-Device ONNX Import

No recompilation is required to swap models on Android:
1. Open the app → **Profile → Settings → Local Detection Model**.
2. Tap **Import `.onnx`** and select your YOLO-format ONNX model.
3. Tap **Import Labels** and choose a UTF-8 `.txt` file with one class name per line.
4. Switch detection mode to **Local Model**.
