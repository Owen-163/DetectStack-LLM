# Domain Profile Guide

Domain profiles (`profiles/*.yaml`) decouple classes, display names, bounding-box colors, deterministic rules, and LLM prompt templates from Python code.

## Built-In Profiles

- `cucumber_disease.yaml` — Default agricultural leaf inspection reference example
- `generic_coco.yaml` — Generic object detection demo
- `industrial_defect.yaml` — Surface / PCB defect QA template
- `safety_ppe.yaml` — Helmet / vest PPE safety template
- `drone_patrol.yaml` — Aerial infrastructure patrol template
- `custom_template.yaml` — Minimal blank starter template

## Creating a New Profile

1. Copy `profiles/custom_template.yaml` to `profiles/my_task.yaml`.
2. Fill in `classes` (`id`, `name`, `display_name`, hex `color`, `severity`).
3. Configure `rules` (`normal_classes`, `abnormal_classes`, `no_detection: unknown`).
4. Customize `prompts.template` using `{status}`, `{severity}`, `{detections}`, `{question}`, and `{detail_hint}`.
5. Set `DOMAIN_PROFILE=my_task` in `.env` and restart the server.
