# AGENTS.md — Coding Agent & Audit Guide

This file helps coding agents (e.g., Codex) inspect, test, and extend **DetectStack-LLM** safely.

## Architecture Invariants
- Keep `core/` free of mandatory `ultralytics` (AGPL-3.0) or `PyQt5` (GPL-3.0) imports.
- Never hardcode API keys, tokens, LAN IPs, private model names, personal names, or `.pt`/`.onnx` weights in source control.
- Keep `apps/android/` package name as `com.detectstack.llm`, with default empty server URL (manual LAN entry only, no automatic subnet scanning).
- Preserve `POST /api/v1/inspect` and legacy Web/Android routes in `apps/server/app.py`.

## Verification Commands

```bash
# 1. Run all unit, profile, provider, API, and sanitization-guard tests
python -m unittest discover -s tests -v

# 2. Syntax check all Python files
python -m compileall -q core apps/server apps/desktop edge models examples tests

# 3. Verify generic profile switching without weights or API keys
python examples/generic_detection/run_generic_profile.py

# 4. Check inline web scripts and history with Node.js
node tests/web_history.cjs

# 5. From apps/android with JDK 17, Gradle 8.2 and Android SDK 34
gradle :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:lintDebug
```

## Cross-client checks

- Empty observations in the supplied profiles are unknown. Keep that distinction in history, video summaries, and PDF exports. Detection confidence is not a measured accuracy or a severity.
- Replacing an imported Android model invalidates the previous class list. Test with a matching label file and with no labels. Keep generic objects out of the leaf-disease statistics.
- A compiled Android instrumentation suite still needs an emulator or device for execution. Never commit local SDK settings, build outputs, model files or signing material.

## Codex Review Checklist
1. Check `tests/test_sanitization_guard.py` passes with 0 sensitive hits and no bundled weights/keystores/certs.
2. Check all `profiles/*.yaml` files load cleanly and map `normal_classes`/`abnormal_classes` properly.
3. Check `core/detectors/` and `core/providers/` stay decoupled from domain-specific strings.
4. Check `THIRD_PARTY_NOTICES.md` accurately reflects license boundaries.
5. Verify no broken relative links in `README.md`, `README_CN.md`, `llms.txt`, and `docs/*.md`.
