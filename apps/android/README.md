# DetectStack-LLM Android 客户端（脱敏源码说明）

本目录为脱敏后的 Kotlin + Jetpack Compose Android 工程源码（包名 `com.detectstack.llm`，应用名 `DetectStack-LLM`），保留 CameraX 实时检测、ONNX Runtime 可插拔本地推理、局域网服务端通信（SSE 流式分析）、历史统计与本地 PDF 报告导出骨架。

## 1. 通信方式（局域网电脑服务端）

- 默认**不内置**任何服务器地址、**不回连**原服务、**不自动扫描局域网**。
- 使用联调功能时，请确保手机与运行后端服务的电脑处于同一局域网，并在 App 内打开 **「我的 → 设置」** 手动输入电脑地址（例如 `http://192.168.1.100:7860`）。

仅填写主机地址和端口，不带 API 路径。HTTP 地址省略端口时使用 7860，HTTPS 地址省略端口时使用 443。

## 2. 本地检测模型接口（不含私有权重）

开源版本**不内置**任何私有模型权重。`core/detection/LocalDetectorEngine.kt` 与 `YOLODetector.kt` 已提供完整可插拔 ONNX Runtime 推理接口，支持以下两种方式接入标准 YOLO 格式 `.onnx` 模型：

1. **运行时导入（推荐，无需重新编译 APK）**：
   - 进入 **「我的 → 设置 → 本地模型管理」**，通过系统文件选择器导入您的 `.onnx` 模型文件及可选的 `labels.txt`（每行一个类别名）。
   - 在 **「我的 → 选择检测模型」** 切换为 **「本地模型」** 后，检测页将自动调用本地 ONNX Runtime 执行离线推理。
2. **构建时预置**：
   - 将您拥有授权的 `.onnx` 文件放入 `app/src/main/assets/models/best.onnx` 后重新构建即可自动加载。可在同目录放置配套的 UTF-8 `labels.txt`（每行一个类别）；未提供标签时使用 `class_0` 等编号，不猜测类别。

本地模型使用 FP32 输入 `[1,3,640,640]` 和单个 FP32 输出 `[1,4+C,N]` 或 `[1,N,4+C]`，要求候选框数量 N 大于通道数 4+C，不含 NMS。请先导入模型，再导入按类别索引排序的 UTF-8 标签。更换模型会清除旧标签，未配标签的导入模型显示 `class_0` 等编号。标签数量一致不保证顺序正确，请按模型说明核对。叶片病害统计只适用于示例类别。

> 未导入或未预置模型时，应用不会崩溃，会给出清晰的本地模型缺失提示，并支持随时切换回局域网服务端模式。

## 3. 本地构建

使用 Android Studio 打开本目录，或在安装 Gradle 8.2、JDK 17 与 Android SDK 34 的环境中运行：

```bash
gradle :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```

*注：本源码交付目录已排除 `local.properties`、`build/`、`.gradle/`、`.idea/`、旧 APK 与签名密钥库。*
