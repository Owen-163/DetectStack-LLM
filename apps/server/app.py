# app.py
import os
import sys
_SERVER_DIR = os.path.dirname(os.path.abspath(__file__))
_REPO_ROOT = os.path.dirname(os.path.dirname(_SERVER_DIR))
for _p in (_SERVER_DIR, _REPO_ROOT):
    if _p not in sys.path:
        sys.path.insert(0, _p)
import base64
import io
import json
import asyncio
import cv2
import numpy as np
from fastapi import FastAPI, UploadFile, File, Form, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, FileResponse, JSONResponse, StreamingResponse, Response
from fastapi.staticfiles import StaticFiles
from starlette.background import BackgroundTask
import tempfile
from pydantic import BaseModel, field_validator
from typing import List, Optional
import uvicorn
from fpdf import FPDF
from concurrent.futures import ThreadPoolExecutor
try:
    import edge_tts
except ImportError:
    edge_tts = None

# fpdf2 >= 2.8 兼容修复：multi_cell 默认 new_x=RIGHT，连续多行文本会把 x 推到页面右边界，
# 下一段直接抛 FPDFException: Not enough horizontal space。统一改为每段写完回到左边距。
_orig_multi_cell = FPDF.multi_cell


def _multi_cell_lmargin(self, *args, **kwargs):
    kwargs.setdefault("new_x", "LMARGIN")
    kwargs.setdefault("new_y", "NEXT")
    return _orig_multi_cell(self, *args, **kwargs)


FPDF.multi_cell = _multi_cell_lmargin

from detector import ProfileModelMismatchError, detect_result, get_detector, perform_detection
from functools import partial
from agent import analyze_structured, generate_advice_stream as _advice_stream, get_provider
from utils import draw_detections
from core.contracts.models import Detection, DetectionResult
from core.detectors import list_detectors
from core.profiles import list_profiles, load_profile
from core.providers import list_providers
from core.providers.base import ProviderUnavailableError
from core.rules import RuleEvaluator
import config

# This server-local facade only receives observations from the running detector.
# Keep the legacy three-argument call signature for existing integrations.
generate_advice_stream = partial(_advice_stream, server_detection=True)

executor = ThreadPoolExecutor(max_workers=16)

_PDF_FONT_REGULAR_CANDIDATES = (
    "C:/Windows/Fonts/msyh.ttc",
    "C:/Windows/Fonts/msyh.ttf",
    "C:/Windows/Fonts/simhei.ttf",
    "C:/Windows/Fonts/simsun.ttc",
    "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
    "/usr/share/fonts/truetype/wqy/wqy-microhei.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/truetype/arphic/uming.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
    "/System/Library/Fonts/PingFang.ttc",
    "/System/Library/Fonts/STHeiti Medium.ttc",
    "/Library/Fonts/Arial Unicode.ttf",
)

_PDF_FONT_BOLD_CANDIDATES = (
    "C:/Windows/Fonts/msyhbd.ttc",
    "C:/Windows/Fonts/msyhbd.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/noto-cjk/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
)


def _resolve_pdf_fonts() -> tuple[str | None, str | None]:
    """Locate cross-platform Unicode/CJK font files with env var overrides."""
    env_reg = os.environ.get("PDF_FONT_REGULAR", "").strip()
    env_bold = os.environ.get("PDF_FONT_BOLD", "").strip()
    reg = env_reg if env_reg and os.path.isfile(env_reg) else None
    bold = env_bold if env_bold and os.path.isfile(env_bold) else None
    if reg is None:
        for cand in _PDF_FONT_REGULAR_CANDIDATES:
            if os.path.isfile(cand):
                reg = cand
                break
    if bold is None:
        for cand in _PDF_FONT_BOLD_CANDIDATES:
            if os.path.isfile(cand):
                bold = cand
                break
    return reg, bold


def _latin1_safe(value) -> str:
    if isinstance(value, str):
        if all(ord(ch) < 256 for ch in value):
            return value
        ascii_only = "".join(ch for ch in value if ord(ch) < 128)
        cleaned = " ".join(ascii_only.split())
        return cleaned if cleaned else "[non-ASCII omitted; install CJK font]"
    return value


def _configure_pdf_font(pdf: FPDF) -> tuple[str, bool]:
    """Return font family and whether report text can be rendered in CJK."""
    from fontTools.ttLib import TTFont

    def has_cjk(path):
        if not path:
            return False
        try:
            with TTFont(path, fontNumber=0, lazy=True) as font:
                cmap = font.getBestCmap() or {}
                return all(ord(c) in cmap for c in "报告检测")
        except Exception:
            return False

    reg, bold = _resolve_pdf_fonts()
    if has_cjk(reg):
        pdf.add_font("report_font", "", reg)
        pdf.add_font("report_font", "B", bold if has_cjk(bold) else reg)
        return "report_font", True

    orig_cell = pdf.cell
    orig_multi_cell = pdf.multi_cell

    def _safe_cell(*args, **kwargs):
        args_list = list(args)
        if len(args_list) >= 3:
            args_list[2] = _latin1_safe(args_list[2])
        if "text" in kwargs:
            kwargs["text"] = _latin1_safe(kwargs["text"])
        if "txt" in kwargs:
            kwargs["txt"] = _latin1_safe(kwargs["txt"])
        return orig_cell(*args_list, **kwargs)

    def _safe_multi_cell(*args, **kwargs):
        args_list = list(args)
        if len(args_list) >= 3:
            args_list[2] = _latin1_safe(args_list[2])
        if "text" in kwargs:
            kwargs["text"] = _latin1_safe(kwargs["text"])
        if "txt" in kwargs:
            kwargs["txt"] = _latin1_safe(kwargs["txt"])
        return orig_multi_cell(*args_list, **kwargs)

    pdf.cell = _safe_cell
    pdf.multi_cell = _safe_multi_cell
    return "helvetica", False


_FALLBACK_PDF_SECTIONS = [
    "Overview",
    "Root Cause Analysis",
    "Risk Assessment",
    "Recommended Actions",
    "Prevention & Maintenance",
    "Differential Notes",
    "Safety & Review Notes",
]


def get_report_sections(profile=None, ascii_fallback: bool = False) -> list[str]:
    if ascii_fallback:
        ids = getattr(profile or config.PROFILE, "report_sections", None)
        return list(ids) if ids and all(s.isascii() for s in ids) else list(_FALLBACK_PDF_SECTIONS)
    prof = profile or config.PROFILE
    if getattr(prof, "report_sections", None):
        return list(prof.report_sections)
    return list(_FALLBACK_PDF_SECTIONS)


def _rule_statuses(decision, detections):
    """Use the evaluator's IDs, including labels with no applicable rule."""
    normal_ids = set(decision.normal_detection_ids)
    abnormal_ids = set(decision.abnormal_detection_ids)
    return {
        det.id: "abnormal" if det.id in abnormal_ids else ("normal" if det.id in normal_ids else "unknown")
        for det in detections
    }


def _report_groups(rows, profile, model_id="pdf-export"):
    """Partition each report observation using the same rules as the API."""
    detections = [
        Detection(id=f"det_{i + 1:03d}", class_id=i, class_name=str(row.get("class", "")),
                  confidence=float(row.get("confidence", 0.0)), bbox=(0.0, 0.0, 0.0, 0.0))
        for i, row in enumerate(rows)
    ]
    decision = RuleEvaluator.evaluate(DetectionResult(
        model_id=model_id, image_width=0, image_height=0, detections=detections, inference_ms=0.0,
    ), profile)
    statuses = _rule_statuses(decision, detections)
    groups = {"normal": [], "abnormal": [], "unknown": []}
    for row, det in zip(rows, detections):
        groups[statuses[det.id]].append(row)
    return decision, groups


def _video_rule_groups(stats, profile):
    # A video contains repeated observations. Evaluate each distinct detected
    # class once, then weight its status by the actual count, not class count.
    rows = []
    for name, raw_count in stats.items():
        try:
            count = int(raw_count)
        except (TypeError, ValueError, OverflowError):
            continue
        if count > 0:
            rows.append({"class": name, "count": count})
    return _report_groups(rows, profile, model_id="video-aggregated")


def _class_status(cls_name, profile):
    _, groups = _video_rule_groups({cls_name: 1}, profile)
    return next(status for status, rows in groups.items() if rows)


def _count_text(normal, abnormal, unknown, unicode_ok):
    if unicode_ok:
        return f"异常 {abnormal}, 正常 {normal}, 中性/待定 {unknown}"
    return f"Abnormal: {abnormal}, Normal: {normal}, Unknown: {unknown}"


def _class_display(cls_name: str) -> str:
    return config.CLASS_CN.get(cls_name, cls_name)

_WEB_ROOT = os.path.join(_REPO_ROOT, "apps", "web")
_IMAGES_DIR = os.path.join(_WEB_ROOT, "images")
_INDEX_HTML = os.path.join(_WEB_ROOT, "index.html")
_SAMPLES_DIR = os.path.join(_REPO_ROOT, "examples", "cucumber", "samples")
_SAMPLE_EXTS = (".jpg", ".jpeg", ".png")
app = FastAPI(title="DetectStack-LLM - Object Detection & LLM Analysis Demo")
app.add_middleware(
    CORSMiddleware,
    allow_origins=config.CORS_ALLOW_ORIGINS,
    allow_origin_regex=config.CORS_ALLOW_ORIGIN_REGEX,
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)
if os.path.isdir(_IMAGES_DIR):
    app.mount("/images", StaticFiles(directory=_IMAGES_DIR), name="images")


@app.get("/api/v1/profiles")
async def v1_profiles():
    """List available domain profiles, registered detector backends, and LLM providers."""
    entries = []
    for pid in list_profiles():
        prof = load_profile(pid)
        entries.append(
            {
                "id": prof.profile_id,
                "name": prof.name,
                "description": prof.description,
                "class_count": len(prof.class_names),
                "normal_classes": sorted(prof.normal_classes),
                "analysis_language": prof.analysis_language,
                "active": prof.profile_id == config.PROFILE.profile_id,
            }
        )
    return {
        "active_profile": config.PROFILE.profile_id,
        "available_detectors": list_detectors(),
        "available_providers": list_providers(),
        "profiles": entries,
    }


@app.get("/api/v1/samples")
async def v1_samples():
    """List curated demo sample images bundled under examples/cucumber/samples/."""
    if not os.path.isdir(_SAMPLES_DIR):
        return {"samples": []}
    files = sorted(
        fn
        for fn in os.listdir(_SAMPLES_DIR)
        if fn.lower().endswith(_SAMPLE_EXTS) and os.path.isfile(os.path.join(_SAMPLES_DIR, fn))
    )
    return {"samples": [{"name": fn, "url": f"/api/v1/samples/{fn}"} for fn in files]}


@app.get("/api/v1/samples/{filename}")
async def v1_sample_file(filename: str):
    """Serve a single curated demo sample image safely."""
    safe_name = os.path.basename(filename)
    if (
        "/" in filename
        or "\\" in filename
        or "\x00" in filename
        or safe_name != filename
        or not safe_name.lower().endswith(_SAMPLE_EXTS)
    ):
        return JSONResponse(status_code=404, content={"error": "Sample not found", "code": "SAMPLE_NOT_FOUND"})
    full_path = os.path.join(_SAMPLES_DIR, safe_name)
    if not os.path.isfile(full_path):
        return JSONResponse(status_code=404, content={"error": "Sample not found", "code": "SAMPLE_NOT_FOUND"})
    return FileResponse(full_path)


@app.get("/api/health")
async def health():
    try:
        det = get_detector()
    except (ValueError, FileNotFoundError) as exc:
        return JSONResponse(status_code=503, content={
            "status": "error", "code": "MODEL_NOT_CONFIGURED", "message": str(exc), "profile": config.PROFILE.profile_id
        })
    try:
        prov = get_provider()
    except ValueError as exc:
        return JSONResponse(status_code=503, content={
            "status": "error", "code": "PROVIDER_NOT_CONFIGURED", "message": str(exc), "profile": config.PROFILE.profile_id
        })
    spec = det.model_spec()
    caps = prov.capabilities()
    return {
        "status": "ok",
        "schema_version": "1.0",
        "service": "detectstack_llm",
        "app_env": config.APP_ENV,
        "profile": config.PROFILE.profile_id,
        "profile_name": config.PROFILE.name,
        "normal_classes": sorted(config.NORMAL_CLASSES),
        "no_detection_status": config.PROFILE.no_detection_status,
        "report_title": config.PROFILE.report_title,
        "report_sections": get_report_sections(config.PROFILE),
        "analysis_language": config.PROFILE.analysis_language,
        "detector_backend": spec.backend,
        "detector_ready": det.is_ready(),
        "detector_loaded": det.is_loaded(),
        "model_configured": bool(config.MODEL_PATH and os.path.exists(config.MODEL_PATH)),
        "model_file_exists": bool(config.MODEL_PATH and os.path.exists(config.MODEL_PATH)),
        "provider_name": caps.provider_name,
        "provider_capabilities": caps.to_dict(),
        "llm_configured": not caps.is_mock,
        "mock_mode": caps.is_mock or spec.backend == "mock",
        "ai_model": caps.model_name,
        "default_conf": config.DEFAULT_CONF,
        "default_iou": config.DEFAULT_IOU,
        "classes": config.CLASS_CN,
    }


class MediaLimitError(Exception):
    def __init__(self, code):
        self.code = code


@app.exception_handler(MediaLimitError)
async def _media_limit_response(request, exc):
    return JSONResponse(status_code=413, content={"code": exc.code, "error": "Upload exceeds the configured limit"})


async def _read_image(upload, *, remaining=None):
    limit = config.MAX_IMAGE_BYTES if remaining is None else min(config.MAX_IMAGE_BYTES, remaining)
    code = "BATCH_TOO_LARGE" if limit < config.MAX_IMAGE_BYTES else "IMAGE_TOO_LARGE"
    if upload.size is not None and upload.size > limit:
        raise MediaLimitError(code)
    data = await upload.read(limit + 1)
    if len(data) > limit:
        raise MediaLimitError(code)
    return data


def _remove_temp(path):
    try:
        os.unlink(path)
    except FileNotFoundError:
        pass


async def _spool_video(upload):
    if upload.size is not None and upload.size > config.MAX_VIDEO_BYTES:
        raise MediaLimitError("VIDEO_TOO_LARGE")
    path = None
    try:
        with tempfile.NamedTemporaryFile(suffix=".mp4", delete=False) as tmp:
            path = tmp.name
            count = 0
            while chunk := await upload.read(1024 * 1024):
                count += len(chunk)
                if count > config.MAX_VIDEO_BYTES:
                    raise MediaLimitError("VIDEO_TOO_LARGE")
                tmp.write(chunk)
        return path
    except BaseException:
        if path is not None:
            _remove_temp(path)
        raise


def _decode_image(contents: bytes):
    if not contents:
        return None
    try:
        return cv2.imdecode(np.frombuffer(contents, np.uint8), cv2.IMREAD_COLOR)
    except cv2.error:
        return None


@app.post("/api/v1/inspect")
async def v1_inspect(
    image: UploadFile = File(...),
    conf: float = Form(None, ge=0.0, le=1.0),
    iou: float = Form(None, ge=0.0, le=1.0),
    mode: str = Form("quick"),
    question: str = Form(""),
    profile: Optional[str] = Form(None),
    include_image_for_vlm: bool = Form(False),
):
    """Standardized model-agnostic detection + rule evaluation + LLM/VLM inspection API."""
    target_profile = config.PROFILE
    if profile and profile.strip():
        try:
            target_profile = load_profile(profile.strip())
        except FileNotFoundError:
            return JSONResponse(
                status_code=404,
                content={"error": f"Profile not found: {profile.strip()}", "code": "PROFILE_NOT_FOUND"},
            )

    contents = await _read_image(image)
    loop = asyncio.get_running_loop()

    def _sync_inspect():
        img_bgr = _decode_image(contents)
        if img_bgr is None:
            return {"error": "Invalid image file", "code": "INVALID_IMAGE"}

        try:
            det_res = detect_result(img_bgr, conf=conf, iou=iou, profile=target_profile)
        except ProfileModelMismatchError as exc:
            return JSONResponse(
                status_code=409,
                content={"error": str(exc), "code": "PROFILE_MODEL_MISMATCH"},
            )
        except (ValueError, FileNotFoundError) as exc:
            return JSONResponse(
                status_code=503,
                content={"error": str(exc), "code": "MODEL_NOT_CONFIGURED"},
            )

        img_b64 = None
        if include_image_for_vlm and config.AI_SUPPORTS_VISION:
            _, buf = cv2.imencode(".jpg", img_bgr)
            img_b64 = base64.b64encode(buf).decode("utf-8")

        try:
            rule_dict, analysis = analyze_structured(
                det_res,
                user_question=question,
                mode="quick" if mode == "quick" else "detailed",
                image_b64=img_b64,
                profile=target_profile,
            )
        except ValueError as exc:
            return JSONResponse(
                status_code=503,
                content={"error": str(exc), "code": "PROVIDER_NOT_CONFIGURED"},
            )
        return {
            "schema_version": "1.0",
            "profile": target_profile.profile_id,
            "detection_result": det_res.to_dict(),
            "rule_decision": rule_dict,
            "analysis": analysis.to_dict(),
        }

    return await loop.run_in_executor(executor, _sync_inspect)


@app.get("/favicon.ico")
async def favicon():
    return Response(content=b"", media_type="image/x-icon")


@app.get("/", response_class=HTMLResponse)
async def index():
    return FileResponse(_INDEX_HTML, headers={"Cache-Control": "no-cache, no-store, must-revalidate", "Pragma": "no-cache", "Expires": "0"})


async def _diagnose_single(contents: bytes, conf: float, mode: str, filename: str = ""):
    """Core diagnosis logic for a single image."""
    loop = asyncio.get_event_loop()

    def _sync_work():
        img_bgr = _decode_image(contents)
        if img_bgr is None:
            return None

        try:
            detections, time_ms = perform_detection(img_bgr, conf=conf, iou=config.DEFAULT_IOU)
        except FileNotFoundError as _e:
            return {"error": str(_e), "filename": filename, "code": "MODEL_NOT_CONFIGURED"}
        result_img = draw_detections(img_bgr.copy(), detections)

        _, orig_buf = cv2.imencode('.jpg', img_bgr)
        orig_b64 = base64.b64encode(orig_buf).decode('utf-8')

        _, buf = cv2.imencode('.jpg', result_img)
        img_b64 = base64.b64encode(buf).decode('utf-8')

        mode_key = "quick" if mode == "quick" else "detailed"
        thinking = ""
        advice = ""
        try:
            for think_chunk, content_chunk in generate_advice_stream(detections, "", mode=mode_key):
                if think_chunk:
                    thinking = think_chunk
                if content_chunk:
                    advice = content_chunk
        except ProviderUnavailableError:
            return JSONResponse(status_code=503, content={"error": "Analysis provider unavailable", "code": "PROVIDER_UNAVAILABLE", "filename": filename})
        except ValueError as exc:
            return JSONResponse(
                status_code=503,
                content={"error": str(exc), "code": "PROVIDER_NOT_CONFIGURED", "filename": filename},
            )

        return {
            "filename": filename,
            "original_image": orig_b64,
            "image": img_b64,
            "detections": [{"class": d["class"], "confidence": round(d["confidence"], 3)} for d in detections],
            "time_ms": round(time_ms, 1),
            "thinking": thinking,
            "advice": advice
        }

    result = await loop.run_in_executor(executor, _sync_work)
    if result is None:
        return {"error": "无法读取图片", "filename": filename}
    return result


@app.post("/api/detect")
async def detect_only(
    image: UploadFile = File(...),
    conf: float = Form(0.9, ge=0.0, le=1.0)
):
    """Fast YOLO-only detection (no AI advice), for real-time camera use."""
    try:
        contents = await _read_image(image)
        loop = asyncio.get_running_loop()

        def _work():
            img_bgr = _decode_image(contents)
            if img_bgr is None:
                return None
            try:
                detections, time_ms = perform_detection(img_bgr, conf=conf, iou=config.DEFAULT_IOU)
            except FileNotFoundError as _e:
                return {"error": str(_e), "code": "MODEL_NOT_CONFIGURED"}
            h, w = img_bgr.shape[:2]
            return {
                "detections": [
                    {
                        "class": d["class"],
                        "confidence": round(d["confidence"], 3),
                        "box": [int(d["box"][0]), int(d["box"][1]), int(d["box"][2]), int(d["box"][3])]
                    } for d in detections
                ],
                "time_ms": round(time_ms, 1),
                "width": w,
                "height": h
            }

        result = await loop.run_in_executor(executor, _work)
        if result is None:
            return {"error": "无法读取图片"}
        return result
    except MediaLimitError:
        raise
    except Exception as e:
        return {"error": str(e)}


@app.post("/api/diagnose")
async def diagnose(
    image: UploadFile = File(...),
    conf: float = Form(0.9, ge=0.0, le=1.0),
    mode: str = Form("quick")
):
    try:
        contents = await _read_image(image)
        return await _diagnose_single(contents, conf, mode, image.filename or "")
    except MediaLimitError:
        raise
    except Exception as e:
        return {"error": str(e)}


@app.post("/api/diagnose-stream")
async def diagnose_stream(
    image: UploadFile = File(...),
    conf: float = Form(0.9, ge=0.0, le=1.0),
    mode: str = Form("quick")
):
    """Streaming diagnosis with real-time thinking process."""
    try:
        contents = await _read_image(image)
        img_bgr = _decode_image(contents)
        if img_bgr is None:
            async def error_gen():
                yield f"data: {json.dumps({'type': 'error', 'content': '无法读取图片'})}\n\n"
            return StreamingResponse(error_gen(), media_type="text/event-stream")

        mode_key = "quick" if mode == "quick" else "detailed"
        loop = asyncio.get_running_loop()

        # Run detection in thread pool
        def do_detection():
            return perform_detection(img_bgr, conf=conf, iou=config.DEFAULT_IOU)

        detections, time_ms = await loop.run_in_executor(executor, do_detection)
        result_img = draw_detections(img_bgr.copy(), detections)

        # 压缩原图和结果图到 400px，确保手机秒传
        def compress_img(img, max_dim=400, quality=50):
            h, w = img.shape[:2]
            scale = max_dim / max(h, w) if max(h, w) > max_dim else 1.0
            if scale < 1.0:
                img = cv2.resize(img, (max(1, int(w * scale)), max(1, int(h * scale))), interpolation=cv2.INTER_AREA)
            _, buf = cv2.imencode('.jpg', img, [cv2.IMWRITE_JPEG_QUALITY, quality])
            return base64.b64encode(buf).decode('utf-8')

        img_b64 = compress_img(result_img)

        detection_data = {
            "type": "detection",
            "filename": image.filename or "",
            "image": img_b64,
            "detections": [{"class": d["class"], "confidence": round(d["confidence"], 3)} for d in detections],
            "time_ms": round(time_ms, 1),
            "ai_model": config.AI_MODEL
        }

        # AI generator
        ai_gen = generate_advice_stream(detections, "", mode=mode_key)

        def get_next():
            try:
                return next(ai_gen)
            except StopIteration:
                return None

        async def stream_generator():
            # Send detection results immediately
            yield f"data: {json.dumps(detection_data)}\n\n"
            await asyncio.sleep(0.5)  # 等手机端先显示检测结果

            prev_thinking = ""
            prev_content = ""
            thinking_done = False

            while True:
                try:
                    result = await loop.run_in_executor(executor, get_next)
                except ProviderUnavailableError:
                    yield "data: " + json.dumps({"type": "error", "code": "PROVIDER_UNAVAILABLE", "content": "模型解读暂不可用，检测结果仍可查看"}) + "\n\n"
                    return
                except Exception:
                    yield "data: " + json.dumps({"type": "error", "content": "模型解读中断，请重试"}) + "\n\n"
                    return
                if result is None:
                    break
                think_chunk, content_chunk = result

                if content_chunk:
                    if not thinking_done:
                        thinking_done = True
                        if prev_thinking:
                            yield f"data: {json.dumps({'type': 'thinking', 'content': prev_thinking, 'done': True})}\n\n"
                    if content_chunk != prev_content:
                        new_part = content_chunk[len(prev_content):]
                        if new_part:
                            yield f"data: {json.dumps({'type': 'advice_chunk', 'content': new_part})}\n\n"
                        prev_content = content_chunk
                elif think_chunk and not thinking_done:
                    if think_chunk != prev_thinking:
                        prev_thinking = think_chunk
                        yield f"data: {json.dumps({'type': 'thinking', 'content': think_chunk, 'done': False})}\n\n"
                        await asyncio.sleep(0.3)  # 让手机端逐句显示思考过程

            yield f"data: {json.dumps({'type': 'advice_done', 'content': prev_content})}\n\n"
            await asyncio.sleep(0.3)
            yield f"data: {json.dumps({'type': 'done'})}\n\n"

        return StreamingResponse(stream_generator(), media_type="text/event-stream")
    except MediaLimitError:
        raise
    except Exception as e:
        async def error_gen(message=str(e)):
            yield f"data: {json.dumps({'type': 'error', 'content': message})}\n\n"
        return StreamingResponse(error_gen(), media_type="text/event-stream")


@app.post("/api/batch-diagnose")
async def batch_diagnose(
    images: List[UploadFile] = File(...),
    conf: float = Form(0.9, ge=0.0, le=1.0),
    mode: str = Form("quick")
):
    loop = asyncio.get_event_loop()

    if len(images) > config.MAX_BATCH_FILES:
        raise MediaLimitError("TOO_MANY_IMAGES")
    files_data = []
    remaining = config.MAX_BATCH_BYTES
    for img in images:
        data = await _read_image(img, remaining=remaining)
        files_data.append(data)
        remaining -= len(data)
    filenames = [img.filename or f"image_{i}" for i, img in enumerate(images)]

    # Step 2: Keep image order while processing off the event loop.
    def detect_all():
        results = []
        for contents in files_data:
            img_bgr = _decode_image(contents)
            if img_bgr is None:
                results.append(None)
                continue
            try:
                detections, time_ms = perform_detection(img_bgr, conf=conf, iou=config.DEFAULT_IOU)
            except FileNotFoundError as _e:
                return {"error": str(_e), "code": "MODEL_NOT_CONFIGURED"}
            result_img = draw_detections(img_bgr.copy(), detections)
            _, orig_buf = cv2.imencode('.jpg', img_bgr)
            _, buf = cv2.imencode('.jpg', result_img)
            results.append({
                "detections": detections,
                "time_ms": time_ms,
                "orig_b64": base64.b64encode(orig_buf).decode(),
                "img_b64": base64.b64encode(buf).decode()
            })
        return results

    det_results = await loop.run_in_executor(executor, detect_all)

    if isinstance(det_results, dict):
        return {"results": [dict(det_results, filename=name) for name in filenames]}

    # Reuse advice only when all model observations agree.
    def get_disease_key(dets):
        return tuple((d["class"], float(d["confidence"]), tuple(d.get("box") or ())) for d in dets)

    groups = {}  # key -> [indices]
    for i, res in enumerate(det_results):
        if res is None:
            continue
        key = get_disease_key(res["detections"])
        groups.setdefault(key, []).append(i)

    # Generate AI advice for each unique group (much fewer API calls)
    advice_cache = {}
    mode_key = "quick" if mode == "quick" else "detailed"

    def gen_advice_for_group(key, sample_detections):
        thinking = ""
        advice = ""
        for think_chunk, content_chunk in generate_advice_stream(sample_detections, "", mode=mode_key):
            if think_chunk:
                thinking = think_chunk
            if content_chunk:
                advice = content_chunk
        return thinking, advice

    # Run AI calls in parallel for each group
    group_keys = list(groups.keys())
    group_dets = [det_results[groups[k][0]]["detections"] for k in group_keys]
    try:
        ai_results = await asyncio.gather(*[
            loop.run_in_executor(executor, gen_advice_for_group, k, d)
            for k, d in zip(group_keys, group_dets)
        ])
    except ProviderUnavailableError:
        return JSONResponse(status_code=503, content={"error": "Analysis provider unavailable", "code": "PROVIDER_UNAVAILABLE"})
    except ValueError as exc:
        return JSONResponse(
            status_code=503,
            content={"error": str(exc), "code": "PROVIDER_NOT_CONFIGURED"},
        )
    for k, (thinking, advice) in zip(group_keys, ai_results):
        advice_cache[k] = {"thinking": thinking, "advice": advice}

    # Step 4: Assemble final results
    final_results = []
    for i, fname in enumerate(filenames):
        res = det_results[i]
        if res is None:
            final_results.append({"error": "无法读取图片", "filename": fname})
            continue
        key = get_disease_key(res["detections"])
        ai = advice_cache.get(key, {"thinking": "", "advice": ""})
        final_results.append({
            "filename": fname,
            "original_image": res["orig_b64"],
            "image": res["img_b64"],
            "detections": [{"class": d["class"], "confidence": round(d["confidence"], 3)} for d in res["detections"]],
            "time_ms": round(res["time_ms"], 1),
            "thinking": ai["thinking"],
            "advice": ai["advice"]
        })

    return {"results": final_results}


def build_video_analysis(
    stats: dict[str, int],
    class_confs: dict[str, list[float]],
    abnormal_timeline: dict[str, list[float]],
    frame_idx: int,
    interval: int,
    fps: float,
    width: int,
    height: int,
    duration: float,
    profile=None,
) -> tuple[dict, str, dict[str, dict], list[dict]]:
    """Build domain-agnostic video analysis using RuleEvaluator and real confidence stats."""
    prof = profile or config.PROFILE
    is_en = str(prof.analysis_language).lower().startswith("en")
    display_names = prof.class_display_names
    descriptions = prof.class_descriptions

    confidence_stats: dict[str, dict] = {}
    agg_detections: list[Detection] = []
    det_counter = 0
    for cls_name, count in stats.items():
        if count <= 0:
            continue
        vals = [float(v) for v in class_confs.get(cls_name, [])]
        max_conf = max(vals) if vals else 0.0
        mean_conf = (sum(vals) / len(vals)) if vals else 0.0
        confidence_stats[cls_name] = {
            "count": int(count),
            "max": round(max_conf, 4),
            "mean": round(mean_conf, 4),
        }
        det_counter += 1
        agg_detections.append(
            Detection(
                id=f"vid_{det_counter:03d}",
                class_id=det_counter - 1,
                class_name=cls_name,
                confidence=max_conf,
                bbox=(0.0, 0.0, 0.0, 0.0),
            )
        )

    agg_result = DetectionResult(
        model_id="video-aggregated",
        image_width=int(width),
        image_height=int(height),
        detections=agg_detections,
        inference_ms=0.0,
    )
    decision = RuleEvaluator.evaluate(agg_result, prof)
    decision_dict = decision.to_dict()

    statuses = _rule_statuses(decision, agg_detections)
    class_statuses = {d.class_name: statuses[d.id] for d in agg_detections}
    abnormal_stats = {name: int(stats[name]) for name, status in class_statuses.items() if status == "abnormal"}
    normal_count = sum(int(stats[name]) for name, status in class_statuses.items() if status == "normal")
    unknown_count = sum(int(stats[name]) for name, status in class_statuses.items() if status == "unknown")
    abnormal_count = sum(abnormal_stats.values())
    total_detections = normal_count + abnormal_count + unknown_count
    sampled_frames = len(range(0, frame_idx, max(1, interval)))

    lines: list[str] = []
    if is_en:
        lines.append("[Video Summary]")
        lines.append(
            f"Profile: {prof.name} ({prof.profile_id}) | Duration: {duration:.1f}s | "
            f"Frames: {frame_idx} ({sampled_frames} sampled) | Resolution: {width}x{height} | FPS: {fps:.1f}"
        )
        lines.append("")
        lines.append("[Rule Evaluation]")
        if total_detections == 0:
            lines.append(
                f"Deterministic Status: {decision.status} "
                f"(No detections found; human_review={decision.requires_human_review})."
            )
            lines.append(_count_text(0, 0, 0, False))
            lines.append(
                f"No targets were detected in sampled frames. Per profile rules "
                f"(no_detection={prof.no_detection_status}), absence of detections is NOT treated as 100% normal."
            )
        else:
            normal_rate = (normal_count / total_detections) * 100.0
            lines.append(
                f"Deterministic Status: {decision.status} (Severity: {decision.severity}) | "
                f"Total detections: {total_detections} | Normal share: {normal_rate:.1f}%"
            )
            lines.append(
                _count_text(normal_count, abnormal_count, unknown_count, False)
            )
            if abnormal_stats:
                lines.append("")
                lines.append("[Abnormal Detection Details]")
                for cls_name, count in sorted(abnormal_stats.items(), key=lambda x: -x[1]):
                    label = display_names.get(cls_name, cls_name)
                    desc = descriptions.get(cls_name, "")
                    cstat = confidence_stats.get(cls_name, {"max": 0.0, "mean": 0.0})
                    pct = (count / total_detections) * 100.0
                    ts_list = abnormal_timeline.get(cls_name, [])
                    span = (ts_list[-1] - ts_list[0]) if len(ts_list) > 1 else 0.0
                    lines.append(
                        f"- {label} ({cls_name}): count={count} ({pct:.1f}%), "
                        f"max_conf={cstat['max']:.3f}, mean_conf={cstat['mean']:.3f}, span={span:.1f}s"
                    )
                    if desc:
                        lines.append(f"  Note: {desc}")
            elif decision.status == "normal":
                lines.append("All detected targets matched normal classes defined in the active profile.")
            if unknown_count:
                lines.append("Some observations have no applicable status rule. Human review required.")
    else:
        lines.append("【视频基本信息】")
        lines.append(
            f"当前配置：{prof.name}（{prof.profile_id}）| 时长 {duration:.1f} 秒 | "
            f"总帧数 {frame_idx}（采样检测 {sampled_frames} 帧）| 分辨率 {width}x{height} | 帧率 {fps:.1f} FPS"
        )
        lines.append("")
        lines.append("【规则评估结论】")
        if total_detections == 0:
            lines.append(f"确定性规则判定：{decision.status}（未检测到任何目标，需人工复核）")
            lines.append(_count_text(0, 0, 0, True))
            lines.append(
                f"采样帧中未检测到目标。依据当前配置规则（no_detection={prof.no_detection_status}），"
                "未检出目标不等同于 100% 正常，请人工复核画面质量、置信度阈值与模型匹配度。"
            )
        else:
            normal_rate = (normal_count / total_detections) * 100.0
            lines.append(
                f"确定性规则判定：{decision.status}（风险级别：{decision.severity}）| "
                f"累计检出 {total_detections} 个目标 | 正常类别占比：{normal_rate:.1f}%"
            )
            lines.append(
                _count_text(normal_count, abnormal_count, unknown_count, True)
            )
            lines.append("")
            if abnormal_stats:
                lines.append("【异常目标检测详情】")
                lines.append(f"共发现 {len(abnormal_stats)} 类异常目标，累计检出 {sum(abnormal_stats.values())} 次。")
                for cls_name, count in sorted(abnormal_stats.items(), key=lambda x: -x[1]):
                    label = display_names.get(cls_name, cls_name)
                    desc = descriptions.get(cls_name, "")
                    cstat = confidence_stats.get(cls_name, {"max": 0.0, "mean": 0.0})
                    pct = (count / total_detections) * 100.0
                    ts_list = abnormal_timeline.get(cls_name, [])
                    first_ts = ts_list[0] if ts_list else 0.0
                    last_ts = ts_list[-1] if ts_list else 0.0
                    span = (last_ts - first_ts) if len(ts_list) > 1 else 0.0
                    lines.append(f"- {label}（{cls_name}）")
                    lines.append(
                        f"  检出次数：{count} 次（占比 {pct:.1f}%）| "
                        f"最高置信度：{cstat['max']:.3f} | 平均置信度：{cstat['mean']:.3f}"
                    )
                    lines.append(
                        f"  出现时段：{first_ts:.1f}s - {last_ts:.1f}s（持续 {span:.1f}s）"
                    )
                    if desc:
                        lines.append(f"  类别说明：{desc}")
            elif decision.status == "normal":
                lines.append("本次采样帧中检出的目标均属于当前配置定义的正常类别，建议结合现场情况保持定期巡查。")
            if unknown_count:
                lines.append("部分检测目标无明确状态规则，归为中性/待定，需人工复核。")

    det_for_ai = [
        {
            "class": cls_name,
            "confidence": confidence_stats[cls_name]["max"],
            "mean_confidence": confidence_stats[cls_name]["mean"],
            "count": count,
        }
        for cls_name, count in sorted(abnormal_stats.items(), key=lambda x: -x[1])
    ]
    return decision_dict, "\n".join(lines), confidence_stats, det_for_ai


@app.post("/api/video-detect")
async def video_detect(
    video: UploadFile = File(...),
    conf: float = Form(0.9, ge=0.0, le=1.0),
    interval: int = Form(3, ge=1)
):
    """Real-time video detection with rule evaluation and AI analysis."""
    try:
        tmp_path = await _spool_video(video)

        async def stream_generator():
            cap = None
            try:
                cap = cv2.VideoCapture(tmp_path)
                if not cap.isOpened():
                    yield f"data: {json.dumps({'type': 'error', 'content': '无法打开视频文件'})}\n\n"
                    return

                fps = cap.get(cv2.CAP_PROP_FPS) or 30
                total_frames = int(cap.get(cv2.CAP_PROP_FRAME_COUNT))
                width = int(cap.get(cv2.CAP_PROP_FRAME_WIDTH))
                height = int(cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
                duration = total_frames / fps if fps > 0 else 0
                frame_interval = 1.0 / fps

                yield f"data: {json.dumps({'type': 'info', 'fps': round(fps, 1), 'total_frames': total_frames, 'width': width, 'height': height, 'duration': round(duration, 1)})}\n\n"

                frame_idx = 0
                stats = {}
                profile = config.PROFILE
                class_statuses = {}
                category_counts = {"normal": 0, "abnormal": 0, "unknown": 0}
                class_confs = {}
                keyframes = {}  # class -> {image, timestamp, confidence}
                abnormal_timeline = {}  # class -> [timestamps]

                while True:
                    ret, frame = cap.read()
                    if not ret:
                        break

                    if frame_idx % interval == 0:
                        detections, time_ms = await asyncio.to_thread(
                            perform_detection, frame, conf=conf, iou=config.DEFAULT_IOU
                        )
                        result_img = draw_detections(frame.copy(), detections)

                        _, buf = cv2.imencode('.jpg', result_img, [cv2.IMWRITE_JPEG_QUALITY, 70])
                        img_b64 = base64.b64encode(buf).decode()

                        det_list = [{"class": d["class"], "confidence": round(float(d["confidence"]), 4),
                                     "box": [round(float(v), 1) for v in d["box"]]} for d in detections]
                        for d in det_list:
                            cls_name = d["class"]
                            stats[cls_name] = stats.get(cls_name, 0) + 1
                            if cls_name not in class_statuses:
                                class_statuses[cls_name] = _class_status(cls_name, profile)
                            category_counts[class_statuses[cls_name]] += 1
                            class_confs.setdefault(cls_name, []).append(float(d["confidence"]))

                        timestamp = round(frame_idx / fps, 2) if fps > 0 else 0

                        for d in det_list:
                            if class_statuses[d["class"]] == "abnormal":
                                abnormal_timeline.setdefault(d["class"], []).append(timestamp)

                        for d in detections:
                            cls = d["class"]
                            if class_statuses[cls] != "abnormal":
                                continue
                            if cls not in keyframes or float(d["confidence"]) > keyframes[cls]["confidence"]:
                                keyframes[cls] = {
                                    "image": img_b64,
                                    "timestamp": timestamp,
                                    "confidence": round(float(d["confidence"]), 4)
                                }

                        progress = round((frame_idx / total_frames) * 100, 1) if total_frames > 0 else 0

                        yield f"data: {json.dumps({'type': 'frame', 'frame_idx': frame_idx, 'timestamp': timestamp, 'image': img_b64, 'detections': det_list, 'time_ms': round(time_ms, 1), 'progress': progress, 'stats': stats, 'category_counts': category_counts, 'class_statuses': class_statuses})}\n\n"

                        wait = frame_interval * interval
                        if wait > 0:
                            await asyncio.sleep(wait)

                    frame_idx += 1

                rule_decision, video_analysis, confidence_stats, det_for_ai = build_video_analysis(
                    stats=stats,
                    class_confs=class_confs,
                    abnormal_timeline=abnormal_timeline,
                    frame_idx=frame_idx,
                    interval=interval,
                    fps=fps,
                    width=width,
                    height=height,
                    duration=duration,
                    profile=profile,
                )

                thinking = ""
                advice = ""
                if det_for_ai:
                    def summarize():
                        thought = text = ""
                        for think_chunk, content_chunk in generate_advice_stream(det_for_ai, "", mode="quick"):
                            thought = think_chunk or thought
                            text = content_chunk or text
                        return thought, text

                    try:
                        thinking, advice = await asyncio.to_thread(summarize)
                    except (ProviderUnavailableError, ValueError):
                        # Detection succeeded; don't discard stats or pretend the explanation succeeded.
                        yield "data: " + json.dumps({"type": "warning", "code": "VIDEO_ADVICE_UNAVAILABLE", "content": "模型解读暂不可用，视频检测结果仍可查看"}) + "\n\n"
                    else:
                        yield f"data: {json.dumps({'type': 'ai_diagnosis', 'thinking': thinking, 'advice': advice, 'video_analysis': video_analysis, 'rule_decision': rule_decision, 'confidence_stats': confidence_stats, 'confidence_aggregation': 'max', 'category_counts': category_counts, 'class_statuses': class_statuses, 'keyframes': keyframes})}\n\n"

                yield f"data: {json.dumps({'type': 'done', 'analysis_status': ('complete' if advice else 'unavailable') if det_for_ai else 'not_requested', 'total_processed': frame_idx, 'stats': stats, 'category_counts': category_counts, 'class_statuses': class_statuses, 'confidence_stats': confidence_stats, 'confidence_aggregation': 'max', 'rule_decision': rule_decision, 'video_analysis': video_analysis, 'keyframes': {k: {'timestamp': v['timestamp'], 'confidence': v['confidence']} for k, v in keyframes.items()}})}\n\n"
            except Exception:
                yield "data: " + json.dumps({"type": "error", "content": "视频检测失败，请检查模型与视频格式"}) + "\n\n"
            finally:
                if cap is not None:
                    cap.release()
                _remove_temp(tmp_path)

        return StreamingResponse(stream_generator(), media_type="text/event-stream", background=BackgroundTask(_remove_temp, tmp_path))
    except MediaLimitError:
        raise
    except Exception as e:
        async def error_gen(message=str(e)):
            yield f"data: {json.dumps({'type': 'error', 'content': message})}\n\n"
        return StreamingResponse(error_gen(), media_type="text/event-stream")


def _report_profile(profile_id):
    if not profile_id:
        return config.PROFILE
    if profile_id not in list_profiles():
        raise HTTPException(status_code=404, detail="PROFILE_NOT_FOUND")
    return load_profile(profile_id)


class PDFRequest(BaseModel):
    profile: Optional[str] = None  # optional v1 profile; legacy clients default to the active domain
    image: str  # base64 encoded annotated image
    original_image: Optional[str] = ""  # base64 encoded original image
    detections: List[dict]
    time_ms: float
    thinking: Optional[str] = ""
    advice: str
    filename: Optional[str] = ""
    weather: Optional[dict] = None  # {location, temp, humid, light, wind}
    chart_images: Optional[dict] = None  # {doughnut, line, bar} base64 PNG
    history_stats: Optional[dict] = None  # {total, healthRate, diseaseCounts, recentTrend, riskDisease}

    @field_validator("detections")
    @classmethod
    def _accept_v1_classes(cls, rows):
        # v1 Detection uses class_name; existing clients send class.
        return [dict(d, **{"class": d["class_name"]}) if "class" not in d and "class_name" in d else d for d in rows]


def parse_advice_modules(advice_text: str, sections: list[str] | None = None, ascii_fallback: bool = False) -> list:
    import re
    sec_list = sections or get_report_sections(ascii_fallback=ascii_fallback)
    placeholder = "N/A" if ascii_fallback or str(config.PROFILE.analysis_language).lower().startswith("en") else "暂无数据"
    clean = re.sub(r'\*\*', '', advice_text or "")
    clean = re.sub(r'^#+\s*', '', clean, flags=re.MULTILINE)
    clean = re.sub(r'---+', '', clean).strip()
    if not clean:
        return [placeholder] * len(sec_list)

    # The numbering is the wire contract, not the provider's exact heading text.
    # Preserve holes so that missing/renamed headings cannot shift later sections.
    numbered = list(re.finditer(r"(?m)^[ \t]*(\d+)[.、)](?!\d)[ \t]*(?=\S)", clean))
    result = [placeholder] * len(sec_list)
    if not numbered:
        if result:
            result[0] = clean
        return result
    for idx, item in enumerate(numbered):
        pos = int(item.group(1)) - 1
        if 0 <= pos < len(result):
            end = numbered[idx + 1].start() if idx + 1 < len(numbered) else len(clean)
            body = clean[item.end():end].strip()
            heading = re.match(r"[^\n:：]{1,64}[:：]\s*", body)
            if heading:
                body = body[heading.end():].strip()
            result[pos] = body or placeholder
    return result


@app.post("/api/export-pdf")
def export_pdf(req: PDFRequest):
    profile = _report_profile(req.profile)
    from datetime import datetime
    from urllib.parse import quote

    pdf = FPDF()
    pdf.set_auto_page_break(auto=True, margin=20)
    font_family, unicode_ok = _configure_pdf_font(pdf)
    sections = get_report_sections(profile, ascii_fallback=not unicode_ok)
    modules = parse_advice_modules(req.advice, sections=sections, ascii_fallback=not unicode_ok)
    CLASS_CN = profile.class_display_names

    decision, groups = _report_groups(req.detections, profile)
    disease_dets = groups["abnormal"]
    healthy_dets = groups["normal"]
    unknown_dets = groups["unknown"]

    pdf.add_page()

    # ===== Title =====
    pdf.set_font(font_family, "B", 22)
    pdf.set_text_color(16, 185, 129)
    title_text = profile.report_title if unicode_ok else f"DetectStack-LLM Inspection Report ({profile.profile_id})"
    pdf.cell(0, 15, title_text, new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.set_font(font_family, "", 10)
    pdf.set_text_color(156, 163, 175)
    ts_label = "报告生成时间" if unicode_ok else "Generated at"
    pdf.cell(0, 8, f"{ts_label}: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(3)

    pdf.set_draw_color(16, 185, 129)
    pdf.set_line_width(0.8)
    pdf.line(20, pdf.get_y(), 190, pdf.get_y())
    pdf.ln(8)

    sec = 0

    # ===== 1. Weather =====
    if req.weather:
        sec += 1
        pdf.set_font(font_family, "B", 14)
        pdf.set_text_color(55, 65, 81)
        pdf.cell(0, 10, f"{sec}. 实时环境监测" if unicode_ok else f"{sec}. Environment Context", new_x="LMARGIN", new_y="NEXT")
        pdf.ln(2)

        w = req.weather
        cols = [
            ("所在地区" if unicode_ok else "Location", w.get("location", "--")),
            ("温度" if unicode_ok else "Temp", w.get("temp", "--")),
            ("湿度" if unicode_ok else "Humidity", w.get("humid", "--")),
            ("光照" if unicode_ok else "Light", w.get("light", "--")),
            ("风力" if unicode_ok else "Wind", w.get("wind", "--")),
        ]
        for label, val in cols:
            pdf.set_font(font_family, "B", 10)
            pdf.set_text_color(107, 114, 128)
            pdf.cell(30, 7, label + ":", align="R")
            pdf.set_font(font_family, "", 10)
            pdf.set_text_color(55, 65, 81)
            pdf.cell(0, 7, " " + str(val), new_x="LMARGIN", new_y="NEXT")
        pdf.ln(3)

    # ===== 2. Detection Results =====
    sec += 1
    pdf.set_font(font_family, "B", 14)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 10, f"{sec}. 检测结果" if unicode_ok else f"{sec}. Detection Results", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(2)

    disease_count, healthy_count, unknown_count = len(disease_dets), len(healthy_dets), len(unknown_dets)
    pdf.set_font(font_family, "", 11)
    pdf.set_text_color(75, 85, 99)
    if unicode_ok:
        pdf.cell(0, 8, f"推理耗时: {req.time_ms:.0f}ms | 状态: {decision.status} | 共检测 {len(req.detections)} 个目标", new_x="LMARGIN", new_y="NEXT")
    else:
        pdf.cell(0, 8, f"Inference: {req.time_ms:.0f}ms | Status: {decision.status} | Total: {len(req.detections)}", new_x="LMARGIN", new_y="NEXT")
    pdf.cell(0, 8, _count_text(healthy_count, disease_count, unknown_count, unicode_ok), new_x="LMARGIN", new_y="NEXT")
    pdf.ln(2)

    if req.detections:
        pdf.set_font(font_family, "B", 10)
        pdf.set_fill_color(240, 253, 244)
        pdf.cell(14 if not unicode_ok else 10, 8, "序号" if unicode_ok else "#", border=1, fill=True, align="C")
        pdf.cell(68 if not unicode_ok else 72, 8, "类别" if unicode_ok else "Class", border=1, fill=True, align="C")
        pdf.cell(48 if not unicode_ok else 50, 8, "置信度" if unicode_ok else "Confidence", border=1, fill=True, align="C")
        pdf.cell(40, 8, "置信等级" if unicode_ok else "Level", border=1, fill=True, align="C")
        pdf.ln()

        pdf.set_font(font_family, "", 10)
        for idx, d in enumerate(req.detections, 1):
            conf = float(d.get("confidence", 0))
            if unicode_ok:
                severity = "高" if conf >= 0.9 else ("中" if conf >= 0.7 else "低")
                cls_label = CLASS_CN.get(d.get("class", ""), d.get("class", "未知"))
            else:
                severity = "High" if conf >= 0.9 else ("Medium" if conf >= 0.7 else "Low")
                cls_label = str(d.get("class", "unknown"))
            pdf.cell(14 if not unicode_ok else 10, 8, str(idx), border=1, align="C")
            pdf.cell(68 if not unicode_ok else 72, 8, cls_label, border=1, align="C")
            pdf.cell(48 if not unicode_ok else 50, 8, f"{conf:.1%}", border=1, align="C")
            pdf.cell(40, 8, severity, border=1, align="C")
            pdf.ln()
    pdf.ln(2)

    if not req.detections:
        pdf.set_font(font_family, "", 9)
        pdf.set_text_color(107, 114, 128)
        if unicode_ok:
            pdf.multi_cell(0, 5, f"  规则判定 ({decision.status}): 未检测到目标。依据 no_detection={profile.no_detection_status}，不等同于正常，请人工复核。")
        else:
            pdf.multi_cell(0, 5, f"  Rule status ({decision.status}): No target detected (no_detection={profile.no_detection_status}). Human review required.")
    elif disease_count > 0:
        high_risk = [d for d in disease_dets if d.get("confidence", 0) >= 0.9]
        if high_risk:
            names = ", ".join((CLASS_CN.get(d["class"], d["class"]) if unicode_ok else str(d["class"])) for d in high_risk)
            pdf.set_font(font_family, "", 9)
            pdf.set_text_color(220, 50, 50)
            if unicode_ok:
                pdf.multi_cell(0, 5, f"  高置信度异常预警: 检测到 {len(high_risk)} 个高置信度异常目标 ({names})，建议及时复核与处理。")
            else:
                pdf.multi_cell(0, 5, f"  High-confidence alert: {len(high_risk)} abnormal detections ({names}). Review recommended.")
    elif decision.status == "normal":
        pdf.set_font(font_family, "", 9)
        pdf.set_text_color(34, 139, 34)
        if unicode_ok:
            pdf.multi_cell(0, 5, "  判定正常: 本次检出的目标均属于当前配置定义的正常类别。")
        else:
            pdf.multi_cell(0, 5, "  Status: All detected targets matched normal classes in the active profile.")
    if unknown_count:
        pdf.set_font(font_family, "", 9)
        pdf.set_text_color(107, 114, 128)
        pdf.multi_cell(0, 5, "部分目标无明确规则，归为中性/待定，需人工复核。" if unicode_ok
                       else "Some observations have no applicable status rule. Human review required.")
    pdf.ln(4)

    # ===== 3. Detection Images =====
    sec += 1
    if pdf.get_y() > 220:
        pdf.add_page()
    pdf.set_font(font_family, "B", 14)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 10, f"{sec}. 检测对比图" if unicode_ok else f"{sec}. Visual Comparison", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(2)

    has_original = bool(req.original_image)
    img_w = 80 if has_original else 170
    img_x1 = 20
    img_x2 = 110 if has_original else 20

    if has_original:
        pdf.set_font(font_family, "B", 10)
        pdf.set_text_color(107, 114, 128)
        pdf.cell(80, 6, "原图" if unicode_ok else "Original", align="C")
        pdf.set_xy(img_x2, pdf.get_y())
        pdf.cell(80, 6, "检测结果" if unicode_ok else "Annotated", align="C", new_x="LMARGIN", new_y="NEXT")
    else:
        pdf.set_font(font_family, "B", 10)
        pdf.set_text_color(107, 114, 128)
        pdf.cell(0, 6, "检测标注图" if unicode_ok else "Annotated Image", align="C", new_x="LMARGIN", new_y="NEXT")

    y_before = pdf.get_y()
    if has_original:
        try:
            pdf.image(io.BytesIO(base64.b64decode(req.original_image)), x=img_x1, w=img_w)
        except Exception:
            pdf.set_font(font_family, "", 10)
            pdf.set_xy(img_x1, y_before)
            pdf.cell(80, 8, "(原图加载失败)" if unicode_ok else "(Original image unavailable)", align="C")

    try:
        if has_original:
            pdf.set_xy(img_x2, y_before)
        pdf.image(io.BytesIO(base64.b64decode(req.image)), x=img_x2, w=img_w)
    except Exception:
        pdf.set_font(font_family, "", 10)
        pdf.cell(0, 8, "(标注图加载失败)", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(3)

    # Image caption - data-driven analysis
    pdf.set_font(font_family, "", 9)
    pdf.set_text_color(120, 130, 140)
    if disease_dets:
        parts = []
        for d in disease_dets:
            cls_cn = CLASS_CN.get(d.get("class", ""), d.get("class", ""))
            conf = d.get("confidence", 0)
            if conf >= 0.9:
                parts.append(f"{cls_cn}（置信度{conf:.1%}，识别确定性高）")
            elif conf >= 0.7:
                parts.append(f"{cls_cn}（置信度{conf:.1%}，识别确定性中等）")
            else:
                parts.append(f"{cls_cn}（置信度{conf:.1%}，建议进一步确认）")
        obs = "、".join(parts)
        if not unicode_ok:
            pdf.multi_cell(0, 5, f"Abnormal regions: {disease_count}; normal regions: {healthy_count}.")
        elif has_original:
            total_regions = len(req.detections)
            extra = f" 正常区域 {len(healthy_dets)} 个。" if healthy_dets else ""
            pdf.multi_cell(0, 5, f"  分析结论: 从对比图可以看出，共检测到 {total_regions} 个区域，其中异常区域 {len(disease_dets)} 个，分别为 {obs}。{extra}")
        else:
            pdf.multi_cell(0, 5, f"  分析结论: 从图中可以看出，共检测到 {len(disease_dets)} 个异常区域，分别为 {obs}。标注框标注了目标的具体位置与范围。")
    elif decision.status == "normal" and req.detections:
        pdf.multi_cell(0, 5, "  分析结论: 当前检测区域均判定为正常类别。" if unicode_ok
                       else "All detected regions matched normal classes.")
    elif not req.detections:
        pdf.multi_cell(0, 5, "未检测到目标，需人工复核。" if unicode_ok else "No targets detected. Human review required.")
    if unknown_count:
        pdf.multi_cell(0, 5, f"中性/待定区域 {unknown_count} 个，需人工复核。" if unicode_ok
                       else f"Unknown regions: {unknown_count}. Human review required.")
    pdf.ln(5)

    # ===== 4. Charts =====
    if req.chart_images:
        sec += 1
        if pdf.get_y() > 200:
            pdf.add_page()
        pdf.set_font(font_family, "B", 14)
        pdf.set_text_color(55, 65, 81)
        pdf.cell(0, 10, f"{sec}. 数据分析图表", new_x="LMARGIN", new_y="NEXT")
        pdf.ln(2)

        hs = req.history_stats or {}
        total_diag = hs.get("total", 0)
        health_rate = hs.get("healthRate", "0")
        disease_counts = hs.get("diseaseCounts", {})
        trend_data = hs.get("recentTrend", [])
        risk_disease = hs.get("riskDisease")
        risk_count = hs.get("riskCount", 0)

        if disease_counts:
            sorted_dc = sorted(disease_counts.items(), key=lambda x: x[1], reverse=True)
            top_name, top_count = sorted_dc[0]
            top_pct = (top_count / total_diag * 100) if total_diag > 0 else 0
            doughnut_desc = f"从分布图可以看出，在累计 {total_diag} 次记录中，{top_name}出现次数最多，共 {top_count} 次（占比{top_pct:.0f}%）。客户端记录的正常率约为{health_rate}%，未经本次规则复核。"
            if len(sorted_dc) > 1:
                second_name, second_count = sorted_dc[1]
                doughnut_desc += f"其次是{second_name}（{second_count}次）。"
        else:
            doughnut_desc = "当前暂无历史诊断数据，饼图显示为空。"

        if trend_data and len(trend_data) >= 2:
            counts_list = [t["count"] for t in trend_data]
            first_count = counts_list[0]
            last_count = counts_list[-1]
            max_count = max(counts_list)
            max_date = next((t["date"] for t in trend_data if t["count"] == max_count), "")
            if last_count > first_count:
                trend_desc = f"从趋势图可以看出，近7天检出次数呈上升趋势，从{trend_data[0]['date']}的{first_count}次增至{trend_data[-1]['date']}的{last_count}次。"
                if max_date:
                    trend_desc += f"其中{max_date}达到峰值（{max_count}次）。"
            elif last_count < first_count:
                trend_desc = f"从趋势图可以看出，近7天检出次数呈下降趋势，从{trend_data[0]['date']}的{first_count}次降至{trend_data[-1]['date']}的{last_count}次。"
            else:
                trend_desc = f"从趋势图可以看出，近7天检出次数整体平稳，日均约{sum(counts_list)/len(counts_list):.0f}次。"
            if risk_disease and risk_count > 0:
                trend_desc += f"客户端标记的关注类别为{risk_disease}（{risk_count}次）。"
        else:
            trend_desc = "当前近7天内记录不足，趋势图数据有限。"

        if disease_counts:
            sorted_dc = sorted(disease_counts.items(), key=lambda x: x[1], reverse=True)
            bar_parts = [f"{name}（{count}次）" for name, count in sorted_dc]
            bar_desc = f"历史记录类别频次：{'、'.join(bar_parts)}。历史汇总由客户端提供，不等同于本次规则判定。"
        else:
            bar_desc = "当前暂无历史诊断数据，柱状图显示为空。"

        chart_meta = {
            "doughnut": {"title": f"  {sec}.1 类别分布", "desc": doughnut_desc},
            "line": {"title": f"  {sec}.2 检测趋势分析", "desc": trend_desc},
            "bar": {"title": f"  {sec}.3 各类别数量对比", "desc": bar_desc},
        }

        for chart_key in ["doughnut", "line", "bar"]:
            chart_b64 = req.chart_images.get(chart_key)
            if not chart_b64:
                continue
            try:
                if pdf.get_y() > 200:
                    pdf.add_page()
                meta = chart_meta[chart_key]
                pdf.set_font(font_family, "B", 11)
                pdf.set_text_color(55, 65, 81)
                pdf.cell(0, 7, meta["title"], new_x="LMARGIN", new_y="NEXT")
                pdf.ln(1)

                pdf.image(io.BytesIO(base64.b64decode(chart_b64)), x=25, w=160)

                pdf.set_font(font_family, "", 9)
                pdf.set_text_color(120, 130, 140)
                pdf.multi_cell(0, 5, meta["desc"])
                pdf.ln(4)
            except Exception:
                pass

    # ===== 5. Expert Advice =====
    sec += 1
    if pdf.get_y() > 230:
        pdf.add_page()
    pdf.set_font(font_family, "B", 14)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 10, f"{sec}. 专家建议" if unicode_ok else f"{sec}. Analysis & Recommendations", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(1)

    det_diseases = [(CLASS_CN.get(d["class"], d["class"]) if unicode_ok else str(d["class"])) for d in disease_dets]
    if not req.detections:
        intro = (
            f"当前未检测到目标（status={decision.status}），请先人工复核输入图像与阈值配置。"
            if unicode_ok
            else f"No targets detected (status={decision.status}). Review image quality and thresholds manually."
        )
    elif det_diseases:
        intro = (
            f"以下建议针对本次检测到的{', '.join(det_diseases)}，供现场复核与处置参考。"
            if unicode_ok
            else f"Recommendations for detected abnormal classes: {', '.join(det_diseases)}."
        )
    elif decision.status == "unknown":
        intro = (
            "部分检测目标没有明确状态规则，以下建议供人工复核参考。"
            if unicode_ok else "Unknown observations require human review. The following notes are advisory."
        )
    else:
        intro = (
            "以下建议针对本次正常检测结果，提供日常巡查与维护参考。"
            if unicode_ok
            else "Routine monitoring notes for normal detection results."
        )
    pdf.set_font(font_family, "", 9)
    pdf.set_text_color(107, 114, 128)
    pdf.multi_cell(0, 5, intro)
    pdf.ln(3)

    for i, (name, text) in enumerate(zip(sections, modules)):
        if pdf.get_y() > 250:
            pdf.add_page()
        pdf.set_fill_color(240, 253, 244)
        pdf.set_font(font_family, "B", 11)
        pdf.set_text_color(16, 185, 129)
        pdf.cell(0, 8, f"  {sec}.{i + 1} {name}", fill=True, new_x="LMARGIN", new_y="NEXT")
        pdf.set_font(font_family, "", 10)
        pdf.set_text_color(75, 85, 99)
        pdf.multi_cell(0, 6, text)
        pdf.ln(3)

    pdf.ln(3)
    pdf.set_font(font_family, "", 9)
    pdf.set_text_color(107, 114, 128)
    tip_text = (
        "  温馨提示: 以上建议仅供参考，关键决策请结合现场人工复核与领域专家意见。"
        if unicode_ok
        else "  Note: Generated for reference only. Confirm critical decisions with human review."
    )
    pdf.multi_cell(0, 5, tip_text)

    pdf.ln(10)
    pdf.set_draw_color(200, 200, 200)
    pdf.set_line_width(0.3)
    pdf.line(20, pdf.get_y(), 190, pdf.get_y())
    pdf.ln(3)
    pdf.set_font(font_family, "", 8)
    pdf.set_text_color(156, 163, 175)
    footer_text = profile.report_footer if unicode_ok else "Generated by DetectStack-LLM (ASCII fallback; install a CJK font for localized PDF rendering)."
    pdf.cell(0, 6, footer_text, align="C")

    pdf_output = io.BytesIO()
    pdf_output.write(pdf.output())
    pdf_output.seek(0)

    filename = f"detectstack_report_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    cn_filename = f"DetectStack-LLM_Report_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    headers = {"Content-Disposition": f"attachment; filename={filename}; filename*=UTF-8''{quote(cn_filename)}"}
    if not unicode_ok:
        headers["X-PDF-Font-Fallback"] = "helvetica-ascii"

    return StreamingResponse(pdf_output, media_type="application/pdf", headers=headers)


class BatchPDFRequest(BaseModel):
    results: List[PDFRequest]


def _add_result_to_pdf(pdf: FPDF, req: PDFRequest, index: int, font_family: str = "report_font", unicode_ok: bool = True):
    """Add one detection/inspection result to the PDF."""
    profile = _report_profile(req.profile)
    sections = get_report_sections(profile, ascii_fallback=not unicode_ok)
    modules = parse_advice_modules(req.advice, sections=sections, ascii_fallback=not unicode_ok)
    CLASS_CN = profile.class_display_names

    if index > 0:
        pdf.add_page()

    title = (f"检测报告 #{index + 1}" if unicode_ok else f"Inspection Report #{index + 1}")
    if req.filename:
        title += f" - {req.filename}"
    pdf.set_font(font_family, "B", 18)
    pdf.set_text_color(16, 185, 129)
    pdf.cell(0, 12, title, new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(3)

    pdf.set_draw_color(16, 185, 129)
    pdf.set_line_width(0.5)
    pdf.line(30, pdf.get_y(), 180, pdf.get_y())
    pdf.ln(5)

    pdf.set_font(font_family, "B", 12)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 8, "1. 检测结果" if unicode_ok else "1. Detection Results", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(1)

    decision, groups = _report_groups(req.detections, profile)
    disease_count, healthy_count, unknown_count = (len(groups[k]) for k in ("abnormal", "normal", "unknown"))
    pdf.set_font(font_family, "", 10)
    pdf.set_text_color(75, 85, 99)
    if unicode_ok:
        pdf.cell(0, 7, f"推理耗时: {req.time_ms:.0f}ms | 状态: {decision.status} | 共检测 {len(req.detections)} 个目标", new_x="LMARGIN", new_y="NEXT")
    else:
        pdf.cell(0, 7, f"Inference: {req.time_ms:.0f}ms | Status: {decision.status} | Total: {len(req.detections)}", new_x="LMARGIN", new_y="NEXT")
    pdf.cell(0, 7, _count_text(healthy_count, disease_count, unknown_count, unicode_ok), new_x="LMARGIN", new_y="NEXT")
    if unknown_count:
        pdf.multi_cell(0, 5, "部分目标无明确规则，归为中性/待定，需人工复核。" if unicode_ok
                       else "Some observations have no applicable status rule. Human review required.")
    pdf.ln(1)

    if req.detections:
        pdf.set_font(font_family, "B", 9)
        pdf.set_fill_color(240, 253, 244)
        pdf.cell(10, 7, "序号" if unicode_ok else "#", border=1, fill=True, align="C")
        pdf.cell(50, 7, "类别" if unicode_ok else "Class", border=1, fill=True, align="C")
        pdf.cell(40, 7, "置信度" if unicode_ok else "Confidence", border=1, fill=True, align="C")
        pdf.cell(30, 7, "置信等级" if unicode_ok else "Level", border=1, fill=True, align="C")
        pdf.ln()
        pdf.set_font(font_family, "", 9)
        for idx, d in enumerate(req.detections, 1):
            conf = float(d.get("confidence", 0))
            if unicode_ok:
                severity = "高" if conf >= 0.9 else ("中" if conf >= 0.7 else "低")
                cls_label = CLASS_CN.get(d.get("class", ""), d.get("class", "未知"))
            else:
                severity = "High" if conf >= 0.9 else ("Medium" if conf >= 0.7 else "Low")
                cls_label = str(d.get("class", "unknown"))
            pdf.cell(10, 7, str(idx), border=1, align="C")
            pdf.cell(50, 7, cls_label, border=1, align="C")
            pdf.cell(40, 7, f"{conf:.1%}", border=1, align="C")
            pdf.cell(30, 7, severity, border=1, align="C")
            pdf.ln()
    else:
        pdf.set_font(font_family, "", 9)
        pdf.set_text_color(107, 114, 128)
        pdf.multi_cell(
            0,
            5,
            f"  规则判定 ({decision.status}): 未检测到目标，需人工复核。"
            if unicode_ok
            else f"  Rule status ({decision.status}): No target detected. Human review required.",
        )
    pdf.ln(3)

    pdf.set_font(font_family, "B", 12)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 8, "2. 检测对比图" if unicode_ok else "2. Visual Comparison", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(1)

    has_original = bool(req.original_image)
    img_w = 80 if has_original else 170
    img_x1 = 20
    img_x2 = 110 if has_original else 20

    if has_original:
        pdf.set_font(font_family, "B", 9)
        pdf.set_text_color(107, 114, 128)
        pdf.cell(80, 5, "原图" if unicode_ok else "Original", align="C")
        pdf.set_xy(img_x2, pdf.get_y())
        pdf.cell(80, 5, "检测结果" if unicode_ok else "Annotated", align="C", new_x="LMARGIN", new_y="NEXT")
    else:
        pdf.set_font(font_family, "B", 9)
        pdf.set_text_color(107, 114, 128)
        pdf.cell(0, 5, "检测标注图" if unicode_ok else "Annotated Image", align="C", new_x="LMARGIN", new_y="NEXT")

    y_before = pdf.get_y()
    if has_original:
        try:
            pdf.image(io.BytesIO(base64.b64decode(req.original_image)), x=img_x1, w=img_w)
        except Exception:
            pass

    try:
        if has_original:
            pdf.set_xy(img_x2, y_before)
        pdf.image(io.BytesIO(base64.b64decode(req.image)), x=img_x2, w=img_w)
    except Exception:
        pass

    pdf.ln(3)
    pdf.set_font(font_family, "B", 12)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 8, "3. 专家建议" if unicode_ok else "3. Recommendations", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(1)

    for i, (name, text) in enumerate(zip(sections, modules)):
        if pdf.get_y() > 255:
            pdf.add_page()
        pdf.set_fill_color(240, 253, 244)
        pdf.set_font(font_family, "B", 10)
        pdf.set_text_color(16, 185, 129)
        pdf.cell(0, 7, f"  3.{i + 1} {name}", fill=True, new_x="LMARGIN", new_y="NEXT")
        pdf.set_font(font_family, "", 9)
        pdf.set_text_color(75, 85, 99)
        pdf.multi_cell(0, 5, text)
        pdf.ln(2)


@app.post("/api/batch-export-pdf")
def batch_export_pdf(req: BatchPDFRequest):
    from datetime import datetime
    from urllib.parse import quote

    pdf = FPDF()
    pdf.set_auto_page_break(auto=True, margin=15)
    font_family, unicode_ok = _configure_pdf_font(pdf)

    pdf.add_page()
    pdf.ln(40)
    pdf.set_font(font_family, "B", 28)
    pdf.set_text_color(16, 185, 129)
    pdf.cell(0, 15, "DetectStack-LLM", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.set_font(font_family, "B", 18)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 12, "批量检测报告" if unicode_ok else "Batch Inspection Report", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(10)
    pdf.set_font(font_family, "", 12)
    pdf.set_text_color(107, 114, 128)
    pdf.cell(0, 8, f"共 {len(req.results)} 张图片" if unicode_ok else f"Images: {len(req.results)}", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.cell(0, 8, (f"生成时间: " if unicode_ok else "Generated at: ") + datetime.now().strftime('%Y-%m-%d %H:%M:%S'), new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(15)
    pdf.set_draw_color(16, 185, 129)
    pdf.set_line_width(0.8)
    pdf.line(60, pdf.get_y(), 150, pdf.get_y())

    for i, result in enumerate(req.results):
        _add_result_to_pdf(pdf, result, i, font_family=font_family, unicode_ok=unicode_ok)

    pdf.ln(8)
    pdf.set_draw_color(200, 200, 200)
    pdf.set_line_width(0.3)
    pdf.line(20, pdf.get_y(), 190, pdf.get_y())
    pdf.ln(3)
    pdf.set_font(font_family, "", 8)
    pdf.set_text_color(156, 163, 175)
    footer_text = "DetectStack-LLM | 请结合配置规则与人工复核。" if unicode_ok else "Generated by DetectStack-LLM. Verify decisions with human review."
    pdf.cell(0, 6, footer_text, align="C")

    pdf_output = io.BytesIO()
    pdf_output.write(pdf.output())
    pdf_output.seek(0)

    filename = f"detectstack_batch_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    cn_filename = f"DetectStack-LLM_Batch_Report_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    headers = {"Content-Disposition": f"attachment; filename={filename}; filename*=UTF-8''{quote(cn_filename)}"}
    if not unicode_ok:
        headers["X-PDF-Font-Fallback"] = "helvetica-ascii"

    return StreamingResponse(pdf_output, media_type="application/pdf", headers=headers)


class VideoPDFRequest(BaseModel):
    profile: Optional[str] = None
    filename: str
    duration: float
    total_frames: int
    stats: dict[str, int]
    keyframes: dict  # class -> {image: base64, timestamp, confidence}
    thinking: str = ""
    advice: str = ""
    video_analysis: str = ""


@app.post("/api/video-export-pdf")
def video_export_pdf(req: VideoPDFRequest):
    from datetime import datetime
    from urllib.parse import quote

    profile = _report_profile(req.profile)
    CLASS_CN = profile.class_display_names

    pdf = FPDF()
    pdf.set_auto_page_break(auto=True, margin=15)
    font_family, unicode_ok = _configure_pdf_font(pdf)
    sections = get_report_sections(profile, ascii_fallback=not unicode_ok)

    pdf.add_page()
    pdf.ln(30)
    pdf.set_font(font_family, "B", 28)
    pdf.set_text_color(16, 185, 129)
    pdf.cell(0, 15, "DetectStack-LLM", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.set_font(font_family, "B", 18)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 12, "视频检测报告" if unicode_ok else "Video Inspection Report", new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(10)
    pdf.set_font(font_family, "", 12)
    pdf.set_text_color(107, 114, 128)
    pdf.cell(0, 8, (f"视频文件: " if unicode_ok else "File: ") + req.filename, new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.cell(0, 8, (f"时长: {req.duration:.1f}s | 总帧数: {req.total_frames}" if unicode_ok else f"Duration: {req.duration:.1f}s | Frames: {req.total_frames}"), new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.cell(0, 8, (f"生成时间: " if unicode_ok else "Generated at: ") + datetime.now().strftime('%Y-%m-%d %H:%M:%S'), new_x="LMARGIN", new_y="NEXT", align="C")
    pdf.ln(10)
    pdf.set_draw_color(16, 185, 129)
    pdf.set_line_width(0.8)
    pdf.line(60, pdf.get_y(), 150, pdf.get_y())

    decision, groups = _video_rule_groups(req.stats, profile)
    health_count, abnormal_count, unknown_count = (sum(row["count"] for row in groups[k])
                                                  for k in ("normal", "abnormal", "unknown"))
    total_detections = health_count + abnormal_count + unknown_count
    health_rate = (health_count / total_detections * 100) if total_detections > 0 else None

    # Video Analysis page
    pdf.add_page()
    pdf.set_font(font_family, "B", 16)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 12, "1. 视频内容分析" if unicode_ok else "1. Video Analysis", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(3)

    pdf.set_font(font_family, "", 11)
    pdf.set_text_color(75, 85, 99)
    if req.video_analysis:
        # Older clients can submit a historical summary. Its content is evidence
        # supplied by the caller; the current rule decision below is authoritative.
        pdf.multi_cell(0, 7, "提交的分析文本（仅供参考，状态以以下规则评估为准）：" if unicode_ok
                       else "Submitted analysis notes (reference only; current status is evaluated below):")
        for line in req.video_analysis.split('\n'):
            pdf.multi_cell(0, 7, line)
            pdf.ln(1)
    elif not total_detections:
        pdf.multi_cell(
            0,
            7,
            f"规则判定 ({decision.status}): 未检测到目标，需人工复核。"
            if unicode_ok
            else f"Rule status ({decision.status}): No target detected. Human review required.",
        )
    else:
        pdf.multi_cell(0, 7, "视频分析完成。" if unicode_ok else "Video analysis completed.")
    pdf.ln(5)

    pdf.set_font(font_family, "B", 14)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 10, "风险评估" if unicode_ok else "Rule Evaluation", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(2)

    # A normal majority does not override a critical class. Evaluate facts, not shares.
    risk_level = f"{decision.status} / {decision.severity}"
    risk_color = {"critical": (239, 68, 68), "warning": (245, 158, 11),
                  "none": (16, 185, 129)}.get(decision.severity, (107, 114, 128))
    # RuleDecision IDs identify distinct video classes, not individual frames.
    # Report weighted counts below rather than its illustrative one-per-class summary.
    if not total_detections:
        risk_desc = "未检测到目标，需人工复核。" if unicode_ok else "No targets detected. Human review required."
    elif decision.requires_human_review:
        risk_desc = "异常或中性/待定目标需人工复核。" if unicode_ok else "Abnormal or unknown observations require human review."
    else:
        risk_desc = "检出目标均属于已定义的正常类别。" if unicode_ok else "All detected targets matched normal classes."

    pdf.set_font(font_family, "B", 12)
    pdf.set_text_color(*risk_color)
    pdf.cell(60, 8, (f"风险等级: " if unicode_ok else "Status: ") + risk_level)
    pdf.set_font(font_family, "", 10)
    pdf.set_text_color(75, 85, 99)
    pdf.ln()
    pdf.multi_cell(0, 6, risk_desc)
    pdf.ln(5)

    # Statistics section
    pdf.add_page()
    pdf.set_font(font_family, "B", 16)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(0, 12, "2. 检测统计" if unicode_ok else "2. Detection Statistics", new_x="LMARGIN", new_y="NEXT")
    pdf.ln(3)

    pdf.set_font(font_family, "", 11)
    pdf.set_text_color(75, 85, 99)
    pdf.cell(0, 8, (f"检测目标总数: {total_detections}" if unicode_ok else f"Total detections: {total_detections}"), new_x="LMARGIN", new_y="NEXT")
    pdf.cell(0, 8, (f"发现异常种类: {len(groups['abnormal'])}" if unicode_ok else f"Abnormal classes: {len(groups['abnormal'])}"), new_x="LMARGIN", new_y="NEXT")
    pdf.cell(0, 8, _count_text(health_count, abnormal_count, unknown_count, unicode_ok), new_x="LMARGIN", new_y="NEXT")
    pdf.ln(5)

    pdf.set_font(font_family, "B", 10)
    pdf.set_fill_color(16, 185, 129)
    pdf.set_text_color(255, 255, 255)
    pdf.cell(60, 8, "  类别" if unicode_ok else "  Class", fill=True)
    pdf.cell(40, 8, "  检出次数" if unicode_ok else "  Count", fill=True)
    pdf.cell(40, 8, "  占比" if unicode_ok else "  Share", fill=True)
    pdf.cell(40, 8, "  规则类别" if unicode_ok else "  Rule status", fill=True)
    pdf.ln()

    pdf.set_font(font_family, "", 10)
    pdf.set_text_color(55, 65, 81)
    class_statuses = {row["class"]: status for status, rows in groups.items() for row in rows}
    for cls, count in sorted(req.stats.items(), key=lambda x: -x[1]):
        if cls not in class_statuses:
            continue
        name = (CLASS_CN.get(cls, cls) if unicode_ok else str(cls))
        pct = f"{(count / total_detections * 100):.1f}%" if total_detections > 0 else "N/A"
        pdf.set_fill_color(245, 245, 245)
        pdf.cell(60, 7, f"  {name}", fill=True)
        pdf.cell(40, 7, f"  {count}", fill=True)
        pdf.cell(40, 7, f"  {pct}", fill=True)
        status = class_statuses[cls]
        label = {"normal": "正常", "abnormal": "异常", "unknown": "中性/待定"}[status] if unicode_ok else status
        pdf.cell(40, 7, f"  {label}", fill=True)
        pdf.ln()

    pdf.ln(5)
    pdf.set_font(font_family, "B", 11)
    pdf.set_text_color(55, 65, 81)
    pdf.cell(40, 8, "正常占比:" if unicode_ok else "Normal Share:")
    pdf.set_font(font_family, "", 11)
    if health_rate is None:
        pdf.cell(80, 8, " N/A (unknown)" if not unicode_ok else " 未知（未检测到目标）")
    else:
        bar_width = 100
        fill_width = int(bar_width * health_rate / 100)
        # The share is descriptive, not a severity threshold.
        pdf.set_fill_color(59, 130, 246)
        pdf.rect(pdf.get_x(), pdf.get_y() + 2, fill_width, 5, 'F')
        pdf.set_fill_color(229, 229, 229)
        pdf.rect(pdf.get_x() + fill_width, pdf.get_y() + 2, bar_width - fill_width, 5, 'F')
        pdf.cell(bar_width + 10, 8, f" {health_rate:.1f}%")
    pdf.ln(10)

    if req.keyframes:
        pdf.add_page()
        pdf.set_font(font_family, "B", 16)
        pdf.set_text_color(55, 65, 81)
        pdf.cell(0, 12, "3. 关键帧" if unicode_ok else "3. Keyframes", new_x="LMARGIN", new_y="NEXT")
        pdf.ln(3)
        for cls, kf in req.keyframes.items():
            name = (CLASS_CN.get(cls, cls) if unicode_ok else str(cls))
            ts = kf.get("timestamp", 0)
            m, s = int(ts // 60), int(ts % 60)
            pdf.set_font(font_family, "B", 12)
            pdf.set_text_color(55, 65, 81)
            status = class_statuses.get(cls, "unknown")
            pdf.cell(0, 8, f"{name} ({kf.get('confidence', 0):.1%} | {m:02d}:{s:02d} | {status})", new_x="LMARGIN", new_y="NEXT")
            pdf.ln(2)
            img_data = kf.get("image", "")
            if img_data:
                try:
                    pdf.image(io.BytesIO(base64.b64decode(img_data)), x=20, w=170)
                except Exception:
                    pass
            pdf.ln(5)

    if req.advice:
        pdf.add_page()
        pdf.set_font(font_family, "B", 16)
        pdf.set_text_color(55, 65, 81)
        sec_num = 4 if req.keyframes else 3
        pdf.cell(0, 12, f"{sec_num}. AI 分析建议" if unicode_ok else f"{sec_num}. AI Recommendations", new_x="LMARGIN", new_y="NEXT")
        pdf.ln(3)
        modules = parse_advice_modules(req.advice, sections=sections, ascii_fallback=not unicode_ok)
        for i, (name, content) in enumerate(zip(sections, modules)):
            pdf.set_font(font_family, "B", 11)
            pdf.set_text_color(16, 185, 129)
            pdf.cell(0, 8, f"{i + 1}. {name}", new_x="LMARGIN", new_y="NEXT")
            pdf.set_font(font_family, "", 10)
            pdf.set_text_color(55, 65, 81)
            pdf.multi_cell(0, 6, content)
            pdf.ln(3)

    pdf.ln(8)
    pdf.set_draw_color(200, 200, 200)
    pdf.set_line_width(0.3)
    pdf.line(20, pdf.get_y(), 190, pdf.get_y())
    pdf.ln(3)
    pdf.set_font(font_family, "", 8)
    pdf.set_text_color(156, 163, 175)
    footer_text = profile.report_footer if unicode_ok else "Generated by DetectStack-LLM (ASCII fallback; install a CJK font for localized PDF rendering)."
    pdf.cell(0, 6, footer_text, align="C")

    pdf_output = io.BytesIO()
    pdf_output.write(pdf.output())
    pdf_output.seek(0)

    filename = f"detectstack_video_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    cn_filename = f"DetectStack-LLM_Video_Report_{datetime.now().strftime('%Y%m%d_%H%M%S')}.pdf"
    headers = {"Content-Disposition": f"attachment; filename={filename}; filename*=UTF-8''{quote(cn_filename)}"}
    if not unicode_ok:
        headers["X-PDF-Font-Fallback"] = "helvetica-ascii"

    return StreamingResponse(pdf_output, media_type="application/pdf", headers=headers)


@app.post("/api/tts")
async def text_to_speech(
    text: str = Form(...),
    voice: str = Form("zh-CN-XiaoxiaoNeural")
):
    """Convert text to speech using Edge TTS."""
    if edge_tts is None:
        return {"error": "未安装 edge-tts，离线环境已禁用在线语音合成"}
    try:
        communicate = edge_tts.Communicate(text, voice)
        audio_data = b""
        async for chunk in communicate.stream():
            if chunk["type"] == "audio":
                audio_data += chunk["data"]

        return Response(
            content=audio_data,
            media_type="audio/mpeg",
            headers={"Content-Disposition": "attachment; filename=speech.mp3"}
        )
    except Exception as e:
        return {"error": str(e)}


class VideoAdviceRequest(BaseModel):
    stats: dict = {}
    class_confidences: dict[str, float] = {}
    detections: list[dict] = []
    video_analysis: str = ""
    mode: str = "quick"
    filename: str = ""


@app.post("/api/video-advice")
def video_advice(req: VideoAdviceRequest):
    """根据真实视频检测结果生成 AI 建议，不伪造置信度或正常类别。"""
    from agent import generate_advice
    if req.detections:
        dets = list(req.detections)
    elif req.stats:
        _, groups = _video_rule_groups(req.stats, config.PROFILE)
        abnormal_keys = [row["class"] for row in groups["abnormal"]]
        target_keys = abnormal_keys if abnormal_keys else [row["class"] for rows in groups.values() for row in rows]
        dets = [
            {"class": k, "confidence": float(req.class_confidences.get(k, 0.0))}
            for k in target_keys
        ]
    else:
        dets = []
    try:
        advice = generate_advice(dets, user_question=req.video_analysis, mode=req.mode)
    except ProviderUnavailableError:
        return JSONResponse(status_code=503, content={"error": "Analysis provider unavailable", "code": "PROVIDER_UNAVAILABLE"})
    except ValueError as exc:
        return JSONResponse(
            status_code=503,
            content={"error": str(exc), "code": "PROVIDER_NOT_CONFIGURED"},
        )
    return {"advice": advice}


if __name__ == "__main__":
    # 支持通过环境变量指定端口和 HTTPS 证书（平板摄像头需要 HTTPS 才能调用）
    _port = int(os.environ.get("APP_PORT", "7860"))
    _cert = os.environ.get("SSL_CERT")
    _key = os.environ.get("SSL_KEY")
    if _cert and _key:
        uvicorn.run(app, host="0.0.0.0", port=_port, ssl_certfile=_cert, ssl_keyfile=_key)
    else:
        uvicorn.run(app, host="0.0.0.0", port=_port)
