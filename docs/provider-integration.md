# LLM / VLM & Custom Fine-Tuned Model Integration

Proprietary fine-tuned models and training corpora are intentionally excluded from this repository. Instead, DetectStack-LLM exposes a clean `BaseLLMProvider` interface so you can attach a reasoning model via a compatible interface or custom provider adapter.

## Bring your own fine-tuned model

**用自己的微调模型做解读。** 先将微调后的模型部署为兼容 OpenAI Chat Completions 的服务。把下方配置写入项目根目录的 `.env`，将 `AI_MODEL` 改为服务实际提供的模型名或已加载的 LoRA 别名。这里填写的是服务名下的模型标识，权重路径和 LoRA 加载由推理服务管理。

Serve your fine-tuned LLM or VLM behind an OpenAI-compatible Chat Completions endpoint. Set `AI_MODEL` to the served model ID or a loaded LoRA alias. The example uses a local endpoint without authentication and a mock detector so you can test interpretation before connecting a real detector.

```env
DOMAIN_PROFILE=cucumber_disease
DETECTOR_BACKEND=mock
LLM_PROVIDER=openai_compatible
AI_BASE_URL=http://127.0.0.1:8000/v1
AI_API_KEY=EMPTY
AI_MODEL=my-domain-lora
AI_SUPPORTS_VISION=false
```

从项目根目录启动或重启服务，再在另一个终端发送示例请求。这里仅模拟检测结果，解读请求会发往你配置的模型服务。

Start or restart the server with `python apps/server/app.py`. In another terminal, run this from the project root (use `curl.exe` in Windows PowerShell).

```bash
curl -sS http://localhost:7860/api/v1/inspect -F "image=@examples/cucumber/samples/black_rot_1.jpg" -F "question=What should the inspector check next?"
```

| 返回字段 / Field | 如何验证 / What to check |
|---|---|
| `detection_result` | 检测事实。本例由模拟检测器生成。 / Mock detections in this example. |
| `rule_decision.status` | 规则判定，独立于模型生成的文字。 / Status computed independently by the rule engine. |
| `analysis.model_name` | 应与服务提供的模型名一致。 / Should match the configured model ID. |
| `analysis.text` | 实际解读内容。 / Explanation text. |
| `analysis.error_code` | 若为 `PROVIDER_UNAVAILABLE`，检测与确定性规则仍有效，但本次模型解读未成功；不要将其计为成功解读。 / If `PROVIDER_UNAVAILABLE`, detection and deterministic rules remain valid, but interpretation did not succeed. |

验证后，换成自己的检测器和领域配置。文字解读默认只发送提示词，包括检测摘要、规则信息和问题。需要结合图片时，按下方第 4 项开启视觉输入。非兼容接口可按第 5 项实现适配器，并在 `core/providers/registry.py` 注册。

Once verified, select your detector and matching domain profile. The default request sends a text prompt with detection summaries, rule information, and the question. For image input, see option 4 below. For a custom protocol, implement option 5 and register the provider in `core/providers/registry.py`.

## Supported Modes

1. **Self-Hosted Fine-Tuned Models (vLLM / SGLang / LLaMA-Factory API)**:
   ```env
   LLM_PROVIDER=openai_compatible
   AI_BASE_URL=http://127.0.0.1:8000/v1
   AI_API_KEY=EMPTY
   AI_MODEL=my-domain-lora
   # Optional JSON forwarded to `extra_body`
   AI_EXTRA_BODY={}
   ```
2. **Cloud OpenAI-Compatible APIs (DeepSeek / OpenAI / Qwen / etc.)**:
   ```env
   LLM_PROVIDER=openai_compatible
   AI_BASE_URL=https://api.deepseek.com
   AI_API_KEY=your_api_key
   AI_MODEL=deepseek-chat
   ```
3. **Local Offline Ollama**:
   ```env
   LLM_PROVIDER=ollama
   AI_BASE_URL=http://localhost:11434/v1
   AI_MODEL=qwen2.5:7b
   ```
4. **Optional Multimodal VLM (Image + Detection Metadata)**:
   Set `AI_SUPPORTS_VISION=true` in `.env` and pass `include_image_for_vlm=true` when calling `POST /api/v1/inspect`. Raw images are **never** sent to external providers unless both flags are explicitly enabled.
5. **Custom Python Provider (`BaseLLMProvider`)**:
   Implement `capabilities()`, `analyze(request)`, and `stream(request)` in `core/providers/` to wrap HuggingFace `transformers` + PEFT/LoRA or private RPC services directly. You can register it dynamically without modifying core registry code:
   ```python
   from core.providers import list_providers, register_provider

   register_provider("my_provider", lambda **kwargs: MyCustomProvider(**kwargs))
   print(list_providers())  # includes "my_provider"
   ```
