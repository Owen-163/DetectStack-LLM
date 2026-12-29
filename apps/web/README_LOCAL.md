# DetectStack-LLM Web 示例骨架（本地运行说明）

本目录是脱敏后的通用目标检测与大模型协同分析 Web 示例骨架，保留了原有单图/批量/视频检测、摄像头输入、流式分析展示、历史统计图表与 PDF 报告导出界面。

## 本地启动方式

在仓库根目录执行：

```bash
pip install -e .
python apps/server/app.py
```

启动后访问：`http://localhost:7860`（交互式 API 文档：`http://localhost:7860/docs`）

> 环境与跨域配置：默认 `APP_ENV=local` 仅放行本机 `localhost` / `127.0.0.1` 来源；正式部署请设置 `APP_ENV=production` 并通过 `CORS_ALLOW_ORIGINS` 显式指定允许的域名（禁止在生产环境使用 `*`）。

## 功能依赖说明

| 功能 | 无后端纯前端 | 仅启动本地 server（空 `.env` / Mock 模式） | 接入模型权重与 LLM 后 |
|---|---|---|---|
| 首页 / 运行状态栏 / 参数界面 | 可用 | 可用（自动显示当前 Profile / Detector / LLM） | 可用 |
| 一键「加载示例图」体验 | 不可用 | 可用（调用 `/api/v1/samples`） | 可用 |
| 后端地址手动配置（导航栏「后端配置」） | 可用 | 可用（保存后自动刷新状态与历史） | 可用 |
| 目标检测（单图/批量/视频/摄像头） | 不可用 | 返回明确标注的 `MockDetector` 模拟结果 | 可用 |
| LLM 结构化流式分析 | 不可用 | 返回明确标注的 `[MOCK 模拟示例]` 输出 | 可用 |
| PDF 报告导出 | 不可用 | 可用（含中性 `DetectStack-LLM` 页眉页脚） | 可用 |
| 历史记录与图表 | 本地 `localStorage`（按 Profile 隔离） | 本地 `localStorage`（按 Profile 隔离） | 本地 `localStorage` |

## 结果、历史与运行状态

- 模型标签只读，以当前后端健康接口为准；浏览器不切换 LLM 或保证费用。需要完全模拟时请同时设置 `DETECTOR_BACKEND=mock`、`LLM_PROVIDER=mock` 并重启后端。
- 单张诊断完成后、批量诊断中每个成功项各记录一次；查看详情和返回列表不重复入库。清空示例只删除标记为示例的行。
- 单图失败或中断后不可导出上一张报告；混合批次 PDF 只导出成功项。视频仅 AI 失败时保留检测统计，界面显示部分完成。
- `node tests/web_history.cjs` 为零依赖回归，非真机测试。前端脚本、图标或字体无法连到下列 CDN 时，完整视觉效果不可保证。真实模型、真实相机需按部署环境另行验证。

## 外部静态资源白名单说明

当前示例 `index.html` 引用了以下 4 个公共前端 CDN 资源（无任何私有后端、统计追踪或原服务地址回连）：

- `https://cdn.tailwindcss.com`
- `https://unpkg.com/lucide@latest`
- `https://cdn.jsdelivr.net/npm/echarts@5/dist/echarts.min.js`
- `https://fonts.googleapis.com`

## 已移除的私有内容

- 原品牌标识、旧页眉/页脚、原宣传文案、团队与个人署名
- 私有微调模型名称与宣传参数（改为通用可配置项）
- 默认静默写入的历史演示记录（现已在 `cucumber_disease` 下显式标注「示例数据」并支持一键清空，其余领域配置首次打开默认为空）
- 硬编码 API Key、公网隧道 Token、TLS 私钥证书与旧生产地址
