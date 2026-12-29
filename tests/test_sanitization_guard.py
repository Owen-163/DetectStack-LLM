"""Generic open-source hygiene and sanitization guard tests.

This module intentionally contains NO project-specific private terms, names,
addresses, or secret literals. It scans the entire repository (including this
file itself) for generic secret patterns, forbidden binary artifacts, and
unexpected hardcoded private IPv4 addresses.

To additionally check against a private project-specific term list stored
outside the repository, set:
    SANITIZATION_EXTRA_TERMS_FILE=/path/to/sensitive_terms.txt
"""

from __future__ import annotations

import os
import re
import unittest

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

SKIP_DIRS = {".git", "__pycache__", ".gradle", "build", "node_modules", ".venv", "venv"}

TEXT_EXTENSIONS = {
    ".py", ".kt", ".java", ".js", ".ts", ".mjs", ".cjs", ".html", ".css",
    ".xml", ".yaml", ".yml", ".json", ".toml", ".md", ".txt", ".sh", ".bat",
    ".ps1", ".gradle", ".kts", ".cfg", ".ini", ".example", ".cff",
}

FORBIDDEN_FILENAMES = {".env", "local.properties"}
FORBIDDEN_EXTENSIONS = {
    ".pt", ".pth", ".onnx", ".tflite", ".engine",
    ".jks", ".keystore", ".pem", ".key", ".apk", ".aab",
}

CODE_EXTENSIONS_FOR_IP_CHECK = {
    ".py", ".kt", ".java", ".js", ".ts", ".html", ".xml", ".yaml", ".yml", ".json",
}

ALLOWED_PRIVATE_IPS = {
    "127.0.0.1",
    "0.0.0.0",
    "10.0.2.2",
    "192.168.1.100",
}

# Build regex patterns without embedding self-matching literal sequences.
SECRET_PATTERNS = [
    ("api_key_sk", re.compile(r"\b" + "sk" + "-" + r"[A-Za-z0-9_-]{20,}")),
    ("github_pat", re.compile(r"\b" + "gh" + "[pousr]_" + r"[A-Za-z0-9]{30,}")),
    ("aws_access_key", re.compile(r"\b" + "AK" + "IA" + r"[0-9A-Z]{16}\b")),
    ("private_key_pem", re.compile("-----" + "BEGIN " + r"(?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY" + "-----")),
]

PRIVATE_IPV4_RE = re.compile(
    r"\b(?:10\.(?:\d{1,3}\.){2}\d{1,3}"
    r"|172\.(?:1[6-9]|2\d|3[0-1])\.\d{1,3}\.\d{1,3}"
    r"|192\.168\.\d{1,3}\.\d{1,3})\b"
)


def _iter_repo_files():
    for root, dirs, files in os.walk(REPO_ROOT):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for fname in files:
            full = os.path.join(root, fname)
            rel = os.path.relpath(full, REPO_ROOT).replace("\\", "/")
            yield full, rel


def _is_text_file(fname: str) -> bool:
    if fname in {"Dockerfile", "LICENSE", "NOTICE", ".gitignore", ".dockerignore"}:
        return True
    _, ext = os.path.splitext(fname)
    return ext.lower() in TEXT_EXTENSIONS


def _load_extra_terms() -> list[str]:
    terms_file = os.environ.get("SANITIZATION_EXTRA_TERMS_FILE", "").strip()
    if not terms_file or not os.path.isfile(terms_file):
        return []
    terms: list[str] = []
    with open(terms_file, "r", encoding="utf-8", errors="ignore") as f:
        for line in f:
            s = line.strip()
            if not s or s.startswith("#"):
                continue
            terms.append(s)
    return terms


class TestSanitizationGuard(unittest.TestCase):
    def test_no_forbidden_binaries_or_local_configs(self):
        violations: list[str] = []
        for _full, rel in _iter_repo_files():
            fname = os.path.basename(rel)
            if fname in FORBIDDEN_FILENAMES:
                violations.append(f"forbidden config file: {rel}")
            _, ext = os.path.splitext(fname)
            if ext.lower() in FORBIDDEN_EXTENSIONS:
                violations.append(f"forbidden artifact extension: {rel}")
        self.assertEqual(violations, [], "\n".join(violations))

    def test_no_generic_secrets_or_private_ips(self):
        violations: list[str] = []
        for full, rel in _iter_repo_files():
            fname = os.path.basename(rel)
            if not _is_text_file(fname):
                continue
            with open(full, "r", encoding="utf-8", errors="ignore") as f:
                text = f.read()

            for label, pat in SECRET_PATTERNS:
                if pat.search(text):
                    violations.append(f"secret pattern ({label}) matched in {rel}")

            _, ext = os.path.splitext(fname)
            if ext.lower() in CODE_EXTENSIONS_FOR_IP_CHECK:
                for match in PRIVATE_IPV4_RE.finditer(text):
                    ip = match.group(0)
                    if ip not in ALLOWED_PRIVATE_IPS:
                        violations.append(f"hardcoded private IPv4 ({ip}) in {rel}")

        self.assertEqual(violations, [], "\n".join(violations))

    def test_external_sensitive_terms_when_configured(self):
        terms = _load_extra_terms()
        if not terms:
            return
        lowered_terms = [(t, t.lower()) for t in terms]
        violations: list[str] = []
        for full, rel in _iter_repo_files():
            fname = os.path.basename(rel)
            if not _is_text_file(fname):
                continue
            with open(full, "r", encoding="utf-8", errors="ignore") as f:
                text_lower = f.read().lower()
            for raw_term, term_lower in lowered_terms:
                if term_lower in text_lower:
                    violations.append(f"external sensitive term matched in {rel} (len={len(raw_term)})")
        self.assertEqual(violations, [], "\n".join(violations))


if __name__ == "__main__":
    unittest.main()
