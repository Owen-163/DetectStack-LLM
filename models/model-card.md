# Model Card Template

Use this template to document any detection model attached to DetectStack-LLM.

- **Model ID**: `<your-model-name>`
- **Architecture / Backend**: `onnx` | `ultralytics` (YOLOv8–v11 / RT-DETR) | `custom`
- **Input Spec**: `640×640 RGB`, normalized `[0, 1]`
- **Output Tensor Spec**: `[1, 4 + numClasses, numBoxes]` or `[1, numBoxes, 4 + numClasses]`
- **Classes**: `<list class names in index order>`
- **Dataset Source & License**: `<describe source and usage rights>`
- **Intended Use**: `<target visual inspection task>`
- **Known Limitations**: `<lighting, occlusion, domain shift, false-positive edge cases>`
- **License**: `<e.g., Apache-2.0 / MIT / AGPL-3.0 / Proprietary>`
