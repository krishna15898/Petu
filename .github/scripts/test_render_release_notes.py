#!/usr/bin/env python3
import importlib.util
from pathlib import Path
import unittest

MODULE_PATH = Path(__file__).with_name("render_release_notes.py")
SPEC = importlib.util.spec_from_file_location("render_release_notes", MODULE_PATH)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC and SPEC.loader
SPEC.loader.exec_module(MODULE)


class RenderReleaseNotesTest(unittest.TestCase):
    def test_prefers_explicit_release_notes(self):
        body = """
## What changed

Long internal description.

## Release notes

### Added
- Yesterday shortcut in Daily Nutrition.

### Fixed
- Pending split backups survive reinstall.

## Verification
- [x] CI
"""
        rendered = MODULE.render(
            version="v2.10.5",
            pr_title="feat: useful changes",
            pr_body=body,
            pr_number="112",
            repository="krishna15898/Petu",
            previous_tag="v2.10.4",
        )
        self.assertIn("Yesterday shortcut", rendered)
        self.assertIn("Pending split backups", rendered)
        self.assertNotIn("Long internal description", rendered)
        self.assertIn("v2.10.4…v2.10.5", rendered)

    def test_falls_back_to_summary_bullets(self):
        body = """
## Summary

### Backup
- Preserve pending transfers.

### Local AI
- Upgrade LiteRT-LM to 0.17.1.

## Verification
stuff
"""
        rendered = MODULE.render(
            version="v2.10.5",
            pr_title="fix: fallback",
            pr_body=body,
            pr_number="112",
            repository="krishna15898/Petu",
            previous_tag="",
        )
        self.assertIn("### Backup", rendered)
        self.assertIn("LiteRT-LM to 0.17.1", rendered)
        self.assertNotIn("Verification", rendered)


if __name__ == "__main__":
    unittest.main()
