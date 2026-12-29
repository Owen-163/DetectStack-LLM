"""Verify no broken relative links exist in repository Markdown docs and llms.txt."""

from __future__ import annotations

import os
import re
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

DOC_FILES = [
    "README.md",
    "README_CN.md",
    "llms.txt",
    "AGENTS.md",
    "CONTRIBUTING.md",
    "THIRD_PARTY_NOTICES.md",
    "SECURITY.md",
    "CHANGELOG.md",
]

SCAN_DIRS = [
    "docs",
    "models",
    "apps/android",
    "apps/desktop",
    "apps/web",
    "edge/raspberry_pi",
    "examples/cucumber",
]

_LINK_RE = re.compile(r"\[[^\]]*\]\(([^)]+)\)")


class TestDocsLinks(unittest.TestCase):
    def test_no_broken_relative_links(self):
        rel_files = [f for f in DOC_FILES if os.path.isfile(os.path.join(REPO_ROOT, f))]
        for sub in SCAN_DIRS:
            full_sub = os.path.join(REPO_ROOT, sub)
            if not os.path.isdir(full_sub):
                continue
            for name in os.listdir(full_sub):
                if name.endswith(".md"):
                    rel_files.append(os.path.join(sub, name))

        broken: list[str] = []
        for rel in rel_files:
            full = os.path.join(REPO_ROOT, rel)
            with open(full, "r", encoding="utf-8") as f:
                content = f.read()
            for match in _LINK_RE.finditer(content):
                target = match.group(1).strip()
                if target.startswith(("http://", "https://", "mailto:", "#")):
                    continue
                path_only = target.split("#", 1)[0]
                if not path_only:
                    continue
                resolved = os.path.normpath(os.path.join(os.path.dirname(full), path_only))
                if not os.path.exists(resolved):
                    broken.append(f"{rel} -> {target}")

        self.assertEqual(broken, [], "Broken relative links found:\n" + "\n".join(broken))


if __name__ == "__main__":
    unittest.main()
