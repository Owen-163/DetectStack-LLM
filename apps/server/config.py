"""Server configuration backed by environment variables and core DomainProfile loader."""

from __future__ import annotations

import os
import sys

_SERVER_DIR = os.path.dirname(os.path.abspath(__file__))
_REPO_ROOT = os.path.dirname(os.path.dirname(_SERVER_DIR))
if _REPO_ROOT not in sys.path:
    sys.path.insert(0, _REPO_ROOT)


def _load_env_file() -> None:
    env_path = os.path.join(_REPO_ROOT, ".env")
    if not os.path.isfile(env_path):
        return
    with open(env_path, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            k = k.strip()
            v = v.strip().strip('"').strip("'")
            if k and k not in os.environ:
                os.environ[k] = v


_load_env_file()

from core.profiles import load_profile

REPO_ROOT = _REPO_ROOT
DOMAIN_PROFILE = os.environ.get("DOMAIN_PROFILE", "cucumber_disease").strip() or "cucumber_disease"
PROFILE = load_profile(DOMAIN_PROFILE)

DETECTOR_BACKEND = os.environ.get("DETECTOR_BACKEND", "auto").strip().lower() or "auto"
MODEL_PATH = os.environ.get("MODEL_PATH", "").strip()
if MODEL_PATH and not os.path.isabs(MODEL_PATH):
    MODEL_PATH = os.path.join(_REPO_ROOT, MODEL_PATH)

DEFAULT_CONF = float(os.environ.get("DEFAULT_CONF", str(PROFILE.confidence_threshold)))
DEFAULT_IOU = float(os.environ.get("DEFAULT_IOU", str(PROFILE.iou_threshold)))
DEVICE = os.environ.get("DEVICE", "cpu").strip() or "cpu"
HALF = os.environ.get("HALF", "false").strip().lower() in ("1", "true", "yes")

LLM_PROVIDER = os.environ.get("LLM_PROVIDER", "auto").strip().lower() or "auto"
AI_API_KEY = os.environ.get("AI_API_KEY", "").strip()
AI_BASE_URL = os.environ.get("AI_BASE_URL", "").strip()
AI_MODEL = os.environ.get("AI_MODEL", "").strip()
AI_SUPPORTS_VISION = os.environ.get("AI_SUPPORTS_VISION", "false").strip().lower() in ("1", "true", "yes")
AI_EXTRA_BODY = os.environ.get("AI_EXTRA_BODY", "").strip()

# Per-request guardrails after multipart parsing. Public deployments must also
# cap request bytes at the reverse proxy, and apply authentication/rate limits.
def _positive_limit(name, default):
    value = int(os.environ.get(name, str(default)))
    if value <= 0:
        raise ValueError(f"{name} must be a positive integer")
    return value


MAX_IMAGE_BYTES = _positive_limit("MAX_IMAGE_BYTES", 20 * 1024 * 1024)
MAX_BATCH_FILES = _positive_limit("MAX_BATCH_FILES", 32)
MAX_BATCH_BYTES = _positive_limit("MAX_BATCH_BYTES", 100 * 1024 * 1024)
MAX_VIDEO_BYTES = _positive_limit("MAX_VIDEO_BYTES", 256 * 1024 * 1024)


# Deployment mode ("local" | "production") and CORS policy
def resolve_cors_policy(app_env: str, raw_cors: str) -> tuple[list[str], str | None]:
    env_norm = (app_env or "local").strip().lower() or "local"
    if env_norm not in ("local", "production"):
        raise ValueError(f"Unsupported APP_ENV '{env_norm}'. Expected 'local' or 'production'.")
    cleaned = (raw_cors or "").strip()
    if cleaned:
        origins = [o.strip() for o in cleaned.split(",") if o.strip()]
        if env_norm == "production" and any("*" in o for o in origins):
            raise ValueError(
                "Wildcard '*' in CORS_ALLOW_ORIGINS is disallowed when APP_ENV=production. "
                "Specify explicit origins such as https://app.example.com."
            )
        return origins, None
    if env_norm == "local":
        return [], r"^https?://(localhost|127\.0\.0\.1)(:\d+)?$"
    return [], None


APP_ENV = os.environ.get("APP_ENV", "local").strip().lower() or "local"
CORS_ALLOW_ORIGINS, CORS_ALLOW_ORIGIN_REGEX = resolve_cors_policy(
    APP_ENV,
    os.environ.get("CORS_ALLOW_ORIGINS", ""),
)

CLASS_CN = PROFILE.class_display_names
COLOR_MAP = PROFILE.class_colors_bgr
NORMAL_CLASSES = PROFILE.normal_classes
