# Third-Party Notices & License Governance

DetectStack-LLM separates its Apache-2.0 core from optional strong-copyleft integrations. Review this matrix before redistributing bundled builds or commercializing derivative services. The license of the framework code is not a blanket license for each dependency, downloaded weight, or image/video asset.

| Component / Path | Primary License | Notes |
|---|---|---|
| `core/`, `profiles/`, `apps/server/`, `apps/web/`, `edge/` (when using `onnx` / `mock`) | **Apache-2.0** | No `ultralytics` or `PyQt5` required for core server, ONNX runtime, or Docker demo |
| `onnxruntime` | MIT | The framework’s adapter is Apache-2.0; the runtime itself is MIT-licensed. |
| `fpdf2` | LGPL-3.0-only (as installed in the audit environment) | Default PDF dependency. Preserve its license notices and satisfy applicable LGPL distribution requirements when shipping images or bundles. |
| `apps/android/` framework source | Apache-2.0 | Third-party Android libraries retain their own licenses (including MIT for ONNX Runtime Android); verify exact Gradle-resolved artifacts and notices before distributing an APK. |
| `core/detectors/ultralytics_detector.py`, `models/export_onnx.py` | **Optional AGPL-3.0** dependency | `ultralytics` is lazily imported only if installed and explicitly selected. Exporting `.pt` to `.onnx` does **not** automatically clear original model licensing |
| `apps/desktop/` (`gui.py`) | **GPL-3.0** optional dependency | Uses `PyQt5` (GPL-3.0 / commercial dual license). Migration to `PySide6` (LGPL) is tracked in `ROADMAP.md` |
| Web frontend public CDNs (`apps/web/index.html`) | MIT / Apache-2.0 / ISC / OFL | Tailwind CSS, Lucide Icons (ISC; includes Feather MIT), ECharts and Google Fonts retain their own licenses. Review exact versions and font-specific notices before bundling. |
| `examples/cucumber/samples/` | Reference sample assets | 10 sample leaf images illustrate the `cucumber_disease` profile. Project contributors confirm these are their own team-produced images. |
| `assets/demos/`, `apps/web/images/`, `apps/android/app/src/main/assets/` | Demo assets (separate rights) | Project contributors confirm the sample images, demonstration recordings and screenshots are team-produced. Review the incorporated third-party UI elements and complete privacy review before redistribution. |
| Proprietary fine-tuned LLMs / private detection weights | **Not included** | Kept outside this open-source repository; connect your own services via `BaseLLMProvider` / `BaseDetector` |


## Distribution verification

For published wheels, APKs or container images, generate dependency and asset inventories against the actual resolved versions, include applicable copyright/license notices and comply with any reciprocal obligations. Source-code licensing is distinct from the license obligations of combined distributions. See [fpdf2 license metadata](https://github.com/py-pdf/fpdf2/blob/master/pyproject.toml), [ONNX Runtime license](https://github.com/microsoft/onnxruntime/blob/main/LICENSE) and [Lucide license](https://github.com/lucide-icons/lucide/blob/main/LICENSE).
