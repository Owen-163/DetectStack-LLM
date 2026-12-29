"""Bounding-box drawing utilities driven by the active DomainProfile."""

from __future__ import annotations

import cv2
import config


def get_color_by_class(class_name: str) -> tuple[int, int, int]:
    if class_name in config.COLOR_MAP:
        return config.COLOR_MAP[class_name]
    h = hash(class_name)
    return (((h & 0xFF) % 85) + 140, (((h >> 8) & 0xFF) % 85) + 140, (((h >> 16) & 0xFF) % 85) + 140)


def draw_detections(image, detections, highlight_index: int = -1):
    if not detections:
        return image
    for i, det in enumerate(detections):
        cls = det["class"]
        conf = det["confidence"]
        x1, y1, x2, y2 = map(int, det["box"])
        color = (0, 255, 255) if i == highlight_index else get_color_by_class(cls)
        cv2.rectangle(image, (x1, y1), (x2, y2), color, 2)
        label = f"{cls} {conf:.2f}"
        (tw, th), baseline = cv2.getTextSize(label, cv2.FONT_HERSHEY_SIMPLEX, 0.55, 1)
        top = max(0, y1 - th - baseline - 6)
        cv2.rectangle(image, (x1, top), (x1 + tw + 4, top + th + baseline + 6), color, -1)
        cv2.putText(image, label, (x1 + 2, top + th + 2), cv2.FONT_HERSHEY_SIMPLEX, 0.55, (0, 0, 0), 1)
    return image
