"""Demonstrates instant domain switching to `generic_coco.yaml` with zero core code changes."""

from __future__ import annotations

import os
import sys
import numpy as np

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

from core.contracts import AnalysisRequest
from core.detectors import create_detector
from core.profiles import load_profile
from core.providers import create_provider
from core.rules import RuleEvaluator


def main() -> None:
    profile = load_profile("generic_coco")
    detector = create_detector(backend="mock", profile=profile)
    provider = create_provider(provider="mock")

    dummy = np.zeros((480, 640, 3), dtype=np.uint8)
    det_res = detector.detect(dummy, conf=0.5)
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
    print(f"Profile: {profile.profile_id} ({profile.name})")
    print(f"Detections: {[d.class_name for d in det_res.detections]} | Rule: {rule.status}")
    print(f"Analysis Summary: {analysis.summary}")


if __name__ == "__main__":
    main()
