"""Deterministic rule evaluation separating detection facts from LLM explanations."""

from __future__ import annotations

from core.contracts.models import DetectionResult, InspectionStatus, RuleDecision
from core.profiles.loader import DomainProfile

_SEVERITY_RANK = {"none": 0, "info": 1, "warning": 2, "critical": 3}


class RuleEvaluator:
    """Evaluates a DetectionResult against a DomainProfile's deterministic rules."""

    @staticmethod
    def evaluate(result: DetectionResult, profile: DomainProfile) -> RuleDecision:
        if not result.detections:
            raw_status = profile.no_detection_status.lower()
            status: InspectionStatus = (
                raw_status if raw_status in ("normal", "abnormal", "unknown") else "unknown"  # type: ignore[assignment]
            )
            return RuleDecision(
                status=status,
                severity="info",
                summary="未检测到目标" if profile.analysis_language == "zh" else "No target detected.",
                requires_human_review=True,
            )

        abnormal_ids: list[str] = []
        normal_ids: list[str] = []
        undecided = False
        highest_sev = "none"
        display_names = profile.class_display_names
        severities = profile.class_severities

        for det in result.detections:
            is_normal = det.class_name in profile.normal_classes
            is_abnormal = det.class_name in profile.abnormal_classes
            if not profile.abnormal_classes and profile.normal_classes and not is_normal:
                # Keep legacy severity-based policies for *declared* defect labels;
                # an unrecognized or informational label alone is never a failure.
                is_abnormal = severities.get(det.class_name, "").lower() in {"warning", "critical"}
            if not is_normal and not is_abnormal:
                # Presence-only observations (e.g. a person, not a PPE violation)
                # and labels outside this policy are not proof of pass or failure.
                undecided = True
                continue
            if is_abnormal:
                abnormal_ids.append(det.id)
                sev = severities.get(det.class_name, "warning").lower()
                if sev not in _SEVERITY_RANK:
                    sev = "warning"
                if _SEVERITY_RANK[sev] > _SEVERITY_RANK[highest_sev]:
                    highest_sev = sev
            else:
                normal_ids.append(det.id)

        if abnormal_ids:
            abnormal_labels = sorted(
                {display_names.get(d.class_name, d.class_name) for d in result.detections if d.id in abnormal_ids}
            )
            if profile.analysis_language.lower().startswith("en"):
                summary = f"Detected {len(abnormal_ids)} abnormal target(s): {', '.join(abnormal_labels)}"
            else:
                summary = f"检测到 {len(abnormal_ids)} 个异常目标：{', '.join(abnormal_labels)}"
            return RuleDecision(
                status="abnormal",
                severity=highest_sev if highest_sev != "none" else "warning",  # type: ignore[arg-type]
                abnormal_detection_ids=abnormal_ids,
                normal_detection_ids=normal_ids,
                summary=summary,
                requires_human_review=True,
            )

        if undecided:
            return RuleDecision(
                status="unknown",
                severity="info",
                normal_detection_ids=normal_ids,
                summary=("One or more observations have no applicable status rule."
                         if profile.analysis_language.lower().startswith("en")
                         else "部分检测目标没有明确的正常或异常规则，需人工复核。"),
                requires_human_review=True,
            )

        normal_summary = (
            f"Detected {len(normal_ids)} normal target(s)."
            if profile.analysis_language.lower().startswith("en")
            else f"检测到 {len(normal_ids)} 个正常目标"
        )
        return RuleDecision(
            status="normal",
            severity="none",
            abnormal_detection_ids=[],
            normal_detection_ids=normal_ids,
            summary=normal_summary,
            requires_human_review=False,
        )
