# Security Policy

## Reporting a Vulnerability

Do **not** open a public GitHub issue for security vulnerabilities. Please report potential security issues privately to the repository maintainers with reproduction steps, affected component paths, and suggested mitigation.

## Security Boundaries & Recommendations

- **Deployment boundary**: The reference HTTP API does not implement multi-tenant authentication or authorization. Do not expose the demo directly to the public internet. Use an authenticated HTTPS reverse proxy/firewall, request limits and provider spend controls. CORS restricts browser cross-origin reads; it is not an access-control or rate-limiting mechanism.

- **No Secrets in Client Code**: All LLM API keys and private service endpoints live exclusively in backend environment variables (`.env`), never in `apps/web/` or `apps/android/`.
- **Untrusted Model Weights**: PyTorch `.pt` files use pickle deserialization and may execute arbitrary code if untrusted. Never allow anonymous users to upload `.pt` weights to a public server; prefer validated `.onnx` models from trusted sources.
- **Image Privacy**: By default, `OpenAICompatibleProvider` only sends structured detection metadata (labels, confidence, deterministic status) to the LLM—not raw images. Raw images are sent only when `AI_SUPPORTS_VISION=true` and `include_image_for_vlm=true` are explicitly enabled.
- **LAN Access**: The Android client does **not** auto-scan local subnets or auto-connect to any hardcoded server address. Users manually configure their PC server URL inside Settings.
- **SSH Edge Tool**: `edge/raspberry_pi/pi_ssh.py` requires environment variables (`PI_HOST`, `PI_USER`, `PI_KEY_PATH` / `PI_PASS`) and enforces `RejectPolicy()` host-key verification.


The server enforces configurable per-request upload guardrails after multipart parsing: `MAX_IMAGE_BYTES` (20 MiB), `MAX_BATCH_FILES` (32), `MAX_BATCH_BYTES` (100 MiB), and `MAX_VIDEO_BYTES` (256 MiB). These are not a substitute for a reverse proxy limiting HTTP bodies, decoded image size, concurrency and rate; the application is not a public multi-tenant service by itself.
