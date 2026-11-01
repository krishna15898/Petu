#!/usr/bin/env python3
"""Resolve the semantic version for a Petu pull request release."""

from __future__ import annotations

import json
import os
import re
import subprocess
from dataclasses import dataclass


SEMVER_TAG = re.compile(r"^v(\d+)\.(\d+)\.(\d+)$")
CONVENTIONAL_BREAKING = re.compile(r"^[a-z][a-z0-9-]*(?:\([^)]*\))?!:", re.IGNORECASE)
CONVENTIONAL_FEATURE = re.compile(r"^feat(?:\([^)]*\))?:", re.IGNORECASE)


@dataclass(frozen=True, order=True)
class Version:
    major: int
    minor: int
    patch: int

    @classmethod
    def from_tag(cls, tag: str) -> "Version | None":
        match = SEMVER_TAG.match(tag.strip())
        if not match:
            return None
        return cls(*(int(value) for value in match.groups()))

    def tag(self) -> str:
        return f"v{self.major}.{self.minor}.{self.patch}"

    def name(self) -> str:
        return f"{self.major}.{self.minor}.{self.patch}"


def release_tags() -> list[tuple[Version, str]]:
    repo = os.environ["GITHUB_REPOSITORY"]
    output = subprocess.check_output(
        [
            "gh",
            "api",
            "--paginate",
            f"repos/{repo}/tags?per_page=100",
            "--jq",
            ".[].name",
        ],
        text=True,
    )
    result: list[tuple[Version, str]] = []
    for line in output.splitlines():
        version = Version.from_tag(line)
        if version is not None:
            result.append((version, line.strip()))
    return sorted(result, reverse=True)


def latest_release_tag() -> str:
    repo = os.environ["GITHUB_REPOSITORY"]
    try:
        return subprocess.check_output(
            [
                "gh",
                "release",
                "list",
                "--repo",
                repo,
                "--limit",
                "1",
                "--json",
                "tagName",
                "--jq",
                ".[0].tagName // \"\"",
            ],
            text=True,
        ).strip()
    except subprocess.CalledProcessError:
        return ""


def labels(raw=None) -> set[str]:
    raw = os.environ.get("PR_LABELS_JSON", "[]") if raw is None else raw
    try:
        parsed = json.loads(raw)
    except json.JSONDecodeError:
        return set()

    values: set[str] = set()
    for item in parsed if isinstance(parsed, list) else []:
        if isinstance(item, str):
            values.add(item.lower())
        elif isinstance(item, dict) and isinstance(item.get("name"), str):
            values.add(item["name"].lower())
    return values


def bump_type(*, title=None, body=None, label_values=None) -> tuple[str, str]:
    current_labels = labels() if label_values is None else labels(json.dumps(label_values))
    title = (os.environ.get("PR_TITLE", "") if title is None else title).strip()
    body = os.environ.get("PR_BODY", "") if body is None else body

    if "release:major" in current_labels:
        return "major", "release:major label"
    if "release:minor" in current_labels:
        return "minor", "release:minor label"
    if "release:patch" in current_labels:
        return "patch", "release:patch label"

    body_override = re.search(r"(?im)^Release-Bump\s*:\s*(major|minor|patch)\s*$", body)
    if body_override:
        value = body_override.group(1).lower()
        return value, f"Release-Bump body override ({value})"

    if CONVENTIONAL_BREAKING.match(title) or re.search(
        r"(?im)^BREAKING[ -]CHANGE\s*:", body
    ):
        return "major", "breaking-change marker"
    if CONVENTIONAL_FEATURE.match(title):
        return "minor", "feat: pull request"

    return "patch", "default patch for non-breaking maintenance/fix change"


def bump(version: Version, kind: str) -> Version:
    if kind == "major":
        return Version(version.major + 1, 0, 0)
    if kind == "minor":
        return Version(version.major, version.minor + 1, 0)
    return Version(version.major, version.minor, version.patch + 1)


def main() -> None:
    tags = release_tags()
    kind, reason = bump_type()

    newest_published_release = latest_release_tag()

    if not tags:
        # Generic safety fallback for a repo with no semantic history. Petu itself
        # already has vX.Y.Z releases, so normal operation resumes from that lineage.
        next_version = Version(0, 1, 0)
        previous_tag = ""
        notes_start_tag = newest_published_release
        kind = "initial"
        reason = "no existing semantic tag"
    else:
        current_version, previous_tag = tags[0]
        # Release-note range follows the newest published installable release, which
        # may be a legacy build-* tag newer than the last semantic tag.
        notes_start_tag = newest_published_release or previous_tag
        next_version = bump(current_version, kind)

    print(f"version={next_version.name()}")
    print(f"tag={next_version.tag()}")
    print(f"bump={kind}")
    print(f"previous_tag={previous_tag}")
    print(f"notes_start_tag={notes_start_tag}")
    print(f"reason={reason}")


if __name__ == "__main__":
    main()
