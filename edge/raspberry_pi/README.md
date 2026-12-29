# Edge Deployment (Raspberry Pi / Single-Board Computers)

Scripts under this directory support headless camera capture, exposure tuning, and continuous detection on Raspberry Pi or similar Linux SBCs.

## Usage

```bash
# Continuous auto-capture using your ONNX model (real confidence values)
python edge/raspberry_pi/detect_auto.py \
  --backend onnx \
  --model models/best.onnx \
  --profile cucumber_disease \
  --enable-hsv-prefilter

# Capture a single tuned frame
python edge/raspberry_pi/camera_capture.py --camera 0 --exposure 200 --out test.jpg

# Optional SSH helper: first verify and provision the Pi host key in your
# known_hosts through an independent trusted channel. Unknown hosts are refused.
pip install -e ".[edge-ssh]"
export PI_HOST='your-pi-host'
export PI_USER=pi
export PI_KEY_PATH=~/.ssh/id_ed25519
python edge/raspberry_pi/pi_ssh.py "uname -a"
```
