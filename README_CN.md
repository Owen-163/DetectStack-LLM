# DetectStack-LLM

**共同作者** · [MDM · LXY · ZJH](NOTICE)

**检测到了什么？是否异常？下一步该查什么？**

DetectStack-LLM 是一个开源视觉检测应用框架。你可以沿用任意目标检测模型，用 YAML 规则做确定性判定，再接入[云端或自部署微调大模型 / 多模态模型](docs/provider-integration.md#bring-your-own-fine-tuned-model)，把原始检测框转化为结构化分析、追问解答和 PDF 报告，覆盖 Web、Android、桌面端与边缘设备。

[English README](README.md) · [快速开始](docs/quickstart.md) · [系统架构](docs/architecture.md) · [接入自定义检测模型](docs/model-integration.md) · [接入微调大模型](docs/provider-integration.md) · [领域配置指南](docs/profile-guide.md)

![License](https://img.shields.io/badge/License-Apache--2.0-blue.svg)
![Python](https://img.shields.io/badge/Python-3.10%2B-3776AB.svg)
![Android](https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84.svg)
![ONNX](https://img.shields.io/badge/Runtime-ONNX%20%7C%20Optional%20Ultralytics-005CED.svg)
![Docker](https://img.shields.io/badge/Docker-Zero%20API%20Key%20Demo-2496ED.svg)

<p align="center">
  <img src="assets/demos/overview_demo.gif" alt="基于 DetectStack-LLM 构建的多端参考应用演示" width="820" />
  <br />
  <em>基于 DetectStack-LLM 构建的多端参考应用演示（Web / 桌面端 / Android）。仓库不含私有模型权重或训练数据。</em>
</p>

---

## 核心特性

多数视觉项目停留在“画框 + 英文标签”。DetectStack-LLM 将 **检测事实、业务规则、大模型解读** 拆分为可独立检验、可插拔的三层：

- **模型无关检测层 (`core/detectors/`)**：内置纯 **ONNX Runtime**（MIT 协议运行时、Apache-2.0 框架适配器，无需 PyTorch）、可选 **Ultralytics**（YOLOv8–v11 / RT-DETR / YOLO-World）、`MockDetector`，并支持通过 `register_detector()` 运行时注册自定义检测器（可接 Grounding DINO / MMDetection / TensorRT / HTTP 服务）。
- **确定性规则层 (`core/rules/`)**：`RuleEvaluator` 独立于大模型输出 `normal` / `abnormal` / `unknown` 状态，内置领域配置将“未检测到目标”判为未知，而非健康/合格。
- **可插拔大模型 / 微调模型层 (`core/providers/`)**：支持 **OpenAI 兼容 API**（DeepSeek / OpenAI / Qwen）、**自部署微调模型**（**vLLM / SGLang / LLaMA-Factory API**，支持 `AI_EXTRA_BODY`）、**本地 Ollama**、可选 **VLM 原图输入**、零密钥 `MockProvider`，以及 `register_provider()` 运行时扩展。
- **YAML 领域配置 (`profiles/`)**：通过 `DOMAIN_PROFILE` 一键切换类别、配色、严重度、判定规则与 Prompt 模板，无需改核心代码。
- **四端参考应用**：FastAPI 服务端 + Web 工作台、Android Compose 客户端（支持运行时导入 `.onnx` + `labels.txt`）、PyQt5 桌面工作站、PC 与树莓派边缘采集脚本。

---

## 快速上手

### 方式 A：Docker Compose 一键体验（零 API Key、零权重）

```bash
docker compose up -d
```

打开 **http://localhost:7860**（可点击 **「加载示例图」** 一键体验），交互式 API 文档位于 **http://localhost:7860/docs**。默认启用 `DETECTOR_BACKEND=mock` 与 `LLM_PROVIDER=mock`。首次构建可能需要几分钟并联网安装依赖；网页仍加载公共 CDN 资源，零密钥体验不等于完全断网。

### 方式 B：Python SDK 直接嵌入业务代码

在已检出的仓库目录先执行 `pip install -e .`，再运行以下示例。

```python
import numpy as np
from core.contracts import AnalysisRequest
from core.detectors import create_detector
from core.profiles import load_profile
from core.providers import create_provider
from core.rules import RuleEvaluator

profile = load_profile("industrial_defect")
detector = create_detector(backend="mock", profile=profile)
provider = create_provider(provider="mock")

det_res = detector.detect(np.zeros((480, 640, 3), dtype=np.uint8), conf=0.5)
rule = RuleEvaluator.evaluate(det_res, profile)
analysis = provider.analyze(
    AnalysisRequest(
        detection_result=det_res,
        rule_decision=rule,
        profile_id=profile.profile_id,
        profile_name=profile.name,
        class_display_names=profile.class_display_names,
        normal_classes=profile.normal_classes,
        language=profile.analysis_language,
    )
)
print(rule.status, analysis.summary)
```

完整可运行示例见 [examples/generic_detection/run_generic_profile.py](examples/generic_detection/run_generic_profile.py)。

### 方式 C：本地 Python 服务与标准化 API

```bash
pip install -e .
cp .env.example .env
python apps/server/app.py
```

调用 `/api/v1/inspect`（支持传入 `profile` 切换领域与 `question` 追问）或查看所有已注册配置与后端：

```bash
curl -X POST http://localhost:7860/api/v1/inspect \
  -F "image=@examples/cucumber/samples/leaf_blight_1.jpg" \
  -F "profile=cucumber_disease" \
  -F "question=还需要重点复核哪些特征？" \
  -F "mode=quick"

curl http://localhost:7860/api/v1/profiles
```

---

## 系统架构与四端能力矩阵

```mermaid
flowchart LR
    subgraph Edge["边缘采集层 (edge/)"]
        PC["PC / USB 摄像头\nlive_camera.py"]
        RPi["树莓派 / 边缘设备\ndetect_auto.py"]
    end

    subgraph Core["DetectStack-LLM 核心层 (core/)"]
        Det["BaseDetector\nONNX | Ultralytics* | Mock | Custom"]
        Prof["领域配置\nprofiles/*.yaml"]
        Rule["RuleEvaluator\nnormal / abnormal / unknown"]
        LLM["BaseLLMProvider\nOpenAI-Compat | vLLM | Ollama | Mock"]
    end

    subgraph Apps["多端应用层 (apps/)"]
        Srv["FastAPI 服务端\n/api/v1/inspect & 兼容接口"]
        Web["Web 工作台\napps/web/"]
        And["Android 客户端\n运行时 ONNX + 手动局域网"]
        Desk["桌面工作站\napps/desktop/ (PyQt5*)"]
    end

    Edge -->|图像 / 视频流| Det
    Det --> Rule
    Prof --> Det
    Prof --> Rule
    Prof --> LLM
    Rule --> LLM
    Core --> Srv
    Srv <-->|REST / SSE / PDF| Web
    Srv <-->|手动局域网 HTTP/SSE| And
    Core --> Desk
```

> `*` 可选强 Copyleft 适配层（`ultralytics` AGPL-3.0、`PyQt5` GPL-3.0）与 Apache-2.0 核心完全隔离，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

| 能力 | Web (`apps/web/`) | Android (`apps/android/`) | Desktop (`apps/desktop/`) | Edge (`edge/`) |
|---|:---:|:---:|:---:|:---:|
| 单图检测 | ✓ | ✓ | ✓ | — |
| 批量 / 文件夹检测 | ✓ | — | ✓ | — |
| 视频抽帧检测 | ✓ | ✓ | ✓ | — |
| 实时摄像头检测 | ✓ | ✓ (CameraX) | ✓ | ✓ |
| 端侧离线推理 | 经由本地服务端 | ✓ (运行时导入 `.onnx`) | ✓ | ✓ |
| 大模型 / VLM 解读 | ✓（服务端支持流式） | ✓（手动局域网服务端，支持流式） | ✓（文本解读） | — |
| PDF 报告导出 | ✓ | ✓ (本地 PDF) | — | — |
| 历史记录与趋势看板 | ✓ (按 Profile 隔离) | ✓ (全新安装为空) | — | — |
| 目标触发自动抓拍 | — | — | — | ✓ (支持可选预过滤) |

<details>
<summary>查看完整仓库目录结构</summary>

- `core/` — 模型无关数据契约、YAML 配置加载器、`RuleEvaluator`、检测器与大模型插件接口
- `profiles/` — 6 份内置领域 YAML 模板（`cucumber_disease`、`generic_coco`、`industrial_defect`、`safety_ppe`、`drone_patrol`、`custom_template`）
- `apps/server/` — FastAPI 后端（`/api/v1/inspect`、`/api/v1/profiles`、`/api/v1/samples` 与 Web/Android 兼容路由）
- `apps/web/` — 零构建单页 Web 工作台（随当前 Profile 自动适配展示内容）
- `apps/android/` — Kotlin + Jetpack Compose 客户端（`com.detectstack.llm`，支持运行时导入 `.onnx` + `labels.txt`）
- `apps/desktop/` — 可选 PyQt5 本地桌面工作站
- `edge/` — 通用 PC USB 摄像头与树莓派采集/检测脚本
- `models/` — ONNX 导出工具（`export_onnx.py`）、开源预训练权重下载脚本（`download_model.py`）与模型说明模板
- `examples/` — 黄瓜示例图片、通用 Profile 切换示例及自定义 `BaseDetector` 示例
- `docs/` — 快速开始、系统架构、模型接入、大模型接入与领域配置指南
- `tests/` — 单元测试、接口测试、文档链接校验与开源脱敏守卫

</details>

---

## 接入你自己的模型、大模型与领域配置

1. **选择或新建领域配置**：在 [profiles/](profiles/) 中选择内置模板（如 `industrial_defect`、`safety_ppe`、`generic_coco`）或复制 `custom_template.yaml`，通过 `DOMAIN_PROFILE` 指定。
2. **接入检测模型**：配置 `DETECTOR_BACKEND=onnx` 与 `MODEL_PATH=models/best.onnx`（或使用 `ultralytics` / `register_detector()`）。可用 `models/export_onnx.py` 导出 ONNX，或在 [models/README.md](models/README.md) 获取开源预训练权重。
3. **接入云端或微调大模型**：在 `.env` 中配置任意 OpenAI 兼容服务端或本地 Ollama：

```env
DOMAIN_PROFILE=industrial_defect
DETECTOR_BACKEND=onnx
MODEL_PATH=models/best.onnx

LLM_PROVIDER=openai_compatible
AI_BASE_URL=http://localhost:8000/v1
AI_API_KEY=your_key_or_EMPTY
AI_MODEL=your-finetuned-model
AI_SUPPORTS_VISION=false
```

详细文档：[接入自定义检测模型](docs/model-integration.md) · [接入微调大模型](docs/provider-integration.md) · [领域配置指南](docs/profile-guide.md)。

---

## 可以用它做什么？

替换检测模型与对应的领域配置，即可复用到各类视觉巡检与分析场景：

| 应用场景 | 从图像或视频中识别 | 让解读模型帮你做什么 |
| --- | --- | --- |
| 工业质检 | 零件表面的裂纹、凹陷、划痕 | 按缺陷类别和严重程度，列出质检员需要复测和记录的项目 |
| 农业植保 | 作物叶片上的病斑、虫害迹象 | 解释不同病害的相似之处，提示还需要补拍哪些部位 |
| 工地安全 | 疑似未佩戴安全帽或反光背心的作业人员 | 汇总需要人工核实的画面，起草班前安全提醒 |
| 电力巡检 | 无人机影像中的绝缘子破损、线路异物 | 把异常整理成巡检工单草稿，列出现场复核要点 |
| 仓储物流 | 纸箱破损、包装受潮、托盘倾斜 | 为收货员生成验货清单，起草货损记录 |
| 零售运营 | 货架空位、缺失的价签 | 分别列出需要补货和核对价签的位置 |
| 道路养护 | 路面坑洞、裂缝、标线磨损 | 按病害类型整理巡查记录，提示需要现场测量的项目 |
| 生态监测 | 红外相机拍到的野生动物 | 汇总候选物种，标出需要专家复核的低置信度记录 |

---

## 内置参考示例（`cucumber_disease` 配置）

仓库内置了一个农业叶片诊断流程作为端到端参考示例（配置见 [profiles/cucumber_disease.yaml](profiles/cucumber_disease.yaml)，样例图片位于 [examples/cucumber/samples/](examples/cucumber/samples/)）：检测器标出疑似病斑，`RuleEvaluator` 判定 `normal` / `abnormal` / `unknown`，大模型解答追问并生成 7 模块 PDF 报告。私有模型权重与训练数据未纳入仓库。

<details>
<summary>展开查看参考界面截图（Web 工作台 / 示例看板 / 边缘画中画）</summary>

| Web 工作台 | 180 天示例数据看板 | 边缘端参考帧 |
|:---:|:---:|:---:|
| ![Web 首页](assets/demos/web_home.png) | ![仪表盘](assets/demos/web_dashboard_180d.png) | ![无人机示例](assets/demos/edge_drone_demo.png) |

</details>

---

## 路线图与视觉 Agent 构想

当前框架已完成单次 **“检测 → 规则判定 → 模型解读”** 链路。下一步我们希望探索用 **视觉 Agent 打通复查闭环**：自动检索同一设备或地块的过往记录、经人工确认后安排复查提醒，并在新图像回传后对比前后变化生成复核摘要。

**这部分目前只是构想，尚未内置在当前代码中。** 现有工程里程碑见 [ROADMAP.md](ROADMAP.md)，欢迎在 [Issues](https://github.com/Owen-163/DetectStack-LLM/issues) 分享你的业务流程，或按 [CONTRIBUTING.md](CONTRIBUTING.md) 提交代码、配置模板与示例。

---

## 部署安全边界

本项目是参考框架，默认 HTTP API 不具备开箱即用的多租户身份认证与授权。仅在可信本地网络体验；公网部署前配置经过身份验证的 HTTPS 反向代理、防火墙、请求与上传限额，以及模型服务费用与图片传输控制。CORS 不能替代身份认证。Docker Compose 默认仅绑定宿主机本地回环地址（`APP_BIND_ADDRESS=127.0.0.1`），`APP_PORT` 只修改宿主映射端口。需要可信局域网 Android 接入时显式配置绑定地址；直接 Python 启动监听所有接口，须有防火墙或反向代理保护。详见 [SECURITY.md](SECURITY.md)。

## 开源协议与合规说明

- `core/`、`profiles/`、`apps/server/`、`apps/web/`、`apps/android/` 与 ONNX 适配器代码采用 **Apache-2.0** 协议（见 [LICENSE](LICENSE)），ONNX Runtime 本身为 MIT。
- 默认 PDF 依赖 `fpdf2`（LGPL-3.0）、可选依赖 `ultralytics`（AGPL-3.0）与 `PyQt5`（GPL-3.0 / 商业授权）的独立许可边界及素材来源、公共 CDN 说明详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
