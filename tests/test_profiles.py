import os
import sys
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if REPO_ROOT not in sys.path:
    sys.path.insert(0, REPO_ROOT)

import profiles
from core.profiles import list_profiles, load_profile


class TestProfiles(unittest.TestCase):
    def test_profiles_package_importable(self):
        self.assertTrue(hasattr(profiles, "__file__"))

    def test_all_builtin_profiles_load(self):
        names = list_profiles()
        for expected in (
            "cucumber_disease",
            "generic_coco",
            "industrial_defect",
            "safety_ppe",
            "drone_patrol",
            "custom_template",
        ):
            self.assertIn(expected, names)

        for name in names:
            p = load_profile(name)
            self.assertEqual(p.schema_version, "1.0")
            self.assertTrue(len(p.class_names) >= 2)
            self.assertEqual(len(p.class_display_names), len(p.class_names))
            self.assertEqual(len(p.class_colors_bgr), len(p.class_names))

    def test_generic_coco_has_80_classes(self):
        p = load_profile("generic_coco")
        self.assertEqual(len(p.class_names), 80)
        self.assertEqual(p.class_names[0], "person")
        self.assertEqual(p.class_names[79], "toothbrush")

    def test_coco80_labels_match_generic_coco_profile(self):
        labels_path = os.path.join(REPO_ROOT, "models", "labels", "coco80.txt")
        self.assertTrue(os.path.isfile(labels_path), "models/labels/coco80.txt must exist")
        with open(labels_path, "r", encoding="utf-8") as f:
            lines = [line.strip() for line in f if line.strip()]
        p = load_profile("generic_coco")
        self.assertEqual(len(lines), 80)
        self.assertEqual(lines, p.class_names)


if __name__ == "__main__":
    unittest.main()
