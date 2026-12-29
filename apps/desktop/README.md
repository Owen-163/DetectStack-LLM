# DetectStack-LLM Desktop Workstation

Local desktop inspection workstation built with PyQt5 supporting single image, folder batch, video, and webcam inputs with class filtering and optional LLM recommendations.

> **License Note**: `PyQt5` is licensed under **GPL-3.0** (or commercial license from Riverbank Computing). This desktop app is maintained as an optional standalone workstation; migrating to `PySide6` (LGPL) is tracked in [ROADMAP.md](../../ROADMAP.md).

## Run Locally

### Default Mode (ONNX Runtime / Mock, no PyTorch required)

```bash
pip install -r apps/desktop/requirements.txt
python apps/desktop/gui.py
```

Detection is local. To request one AI recommendation for the current result, click **为当前结果生成 AI 建议**. Video and camera frames do not automatically call a provider. The configured provider receives detection results, not the raw frame.

### Optional Ultralytics `.pt` Support

If you want to load `.pt` weights directly in the desktop workstation (note `ultralytics` is licensed under **AGPL-3.0**):

```bash
pip install "torch>=2.1.0" "ultralytics>=8.3.0"
```
