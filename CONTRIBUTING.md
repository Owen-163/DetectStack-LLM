# Contributing to DetectStack-LLM

Contributions are welcome across core contracts, detector adapters, LLM/VLM providers, domain profiles, docs, and client improvements.

## Guidelines

1. **Zero Hardcoded Secrets or Personal Data**: Never commit `.env`, API keys, tokens, LAN IPs, keystores, certificates, or personal identifiers.
2. **Respect License Boundaries**: Keep `core/` free of mandatory GPL/AGPL dependencies (`ultralytics` and `PyQt5` must remain optional).
3. **Run Tests Before Submitting**:
   ```bash
   python -m unittest discover -s tests -v
   ```
4. **Update Docs & Profiles**: New domain profiles should validate cleanly under `tests/test_profiles.py`.
5. **Preserve provenance**: Do not add images, recordings, or model weights without clear permission for public redistribution. Document their source and license.
6. **Reproduce before reporting**: Start with the Mock demo, include version and platform information, and distinguish synthetic test data from measured model accuracy. Use private reporting for suspected security issues; see [SECURITY.md](SECURITY.md).
