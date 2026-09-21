#!/usr/bin/env python3
"""Render concise, user-facing GitHub release notes from a merged PR."""

from __future__ import annotations

import argparse
import html
import re
from pathlib import Path


COMMENT_RE = re.compile(r"<!--.*?-->", re.DOTALL)
H2_RE = re.compile(r"^##\s+(.+?)\s*$", re.MULTILINE)


def section(body: str, name: str) -> str:
    match = re.search(rf"^##\s+{re.escape(name)}\s*$", body, flags=re.IGNORECASE | re.MULTILINE)
    if not match:
        return ""
    start = match.end()
    next_heading = re.search(r"^##\s+", body[start:], flags=re.MULTILINE)
    end = start + next_heading.start() if next_heading else len(body)
    return body[start:end].strip()


def clean_markdown(value: str) -> str:
    value = COMMENT_RE.sub("", value)
    lines: list[str] = []
    blank = False
    for raw in value.splitlines():
        line = raw.rstrip()
        if re.match(r"^[-*]\s+\[[ xX]\]\s+", line):
            continue
        if not line.strip():
            if lines and not blank:
                lines.append("")
            blank = True
            continue
        blank = False
        lines.append(line)
    return "\n".join(lines).strip()


def compact_fallback(value: str, max_bullets: int = 12, max_sections: int = 5) -> str:
    """Keep useful subheadings/bullets from a long PR summary without dumping the whole body."""
    value = clean_markdown(value)
    if not value:
        return ""

    out: list[str] = []
    sections = 0
    bullets = 0
    paragraph_used = False

    for raw in value.splitlines():
        line = raw.strip()
        if not line:
            continue
        if line.startswith("### "):
            if sections >= max_sections:
                continue
            out.append(line)
            sections += 1
            continue
        if re.match(r"^[-*]\s+", line):
            if bullets >= max_bullets:
                continue
            out.append(line)
            bullets += 1
            continue
        if not paragraph_used and not line.startswith("#"):
            out.append(line)
            paragraph_used = True

    return "\n".join(out).strip()


def render(
    *,
    version: str,
    pr_title: str,
    pr_body: str,
    pr_number: str,
    repository: str,
    previous_tag: str,
) -> str:
    explicit = clean_markdown(section(pr_body, "Release notes"))
    if explicit:
        notes = explicit
    else:
        source = section(pr_body, "What changed") or section(pr_body, "Summary")
        notes = compact_fallback(source)

    if not notes:
        notes = f"- {pr_title.strip()}"

    pr_url = f"https://github.com/{repository}/pull/{pr_number}"
    details = [f"- Pull request: [#{pr_number}]({pr_url})"]
    if previous_tag:
        compare = f"https://github.com/{repository}/compare/{previous_tag}...{version}"
        details.append(f"- Full changelog: [{previous_tag}…{version}]({compare})")

    return (
        "## What changed\n\n"
        f"{notes}\n\n"
        "## Details\n\n"
        + "\n".join(details)
        + "\n"
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", required=True)
    parser.add_argument("--pr-title", required=True)
    parser.add_argument("--pr-body-file", required=True)
    parser.add_argument("--pr-number", required=True)
    parser.add_argument("--repository", required=True)
    parser.add_argument("--previous-tag", default="")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    body = Path(args.pr_body_file).read_text(encoding="utf-8")
    rendered = render(
        version=args.version,
        pr_title=html.unescape(args.pr_title),
        pr_body=body,
        pr_number=args.pr_number,
        repository=args.repository,
        previous_tag=args.previous_tag,
    )
    Path(args.output).write_text(rendered, encoding="utf-8")


if __name__ == "__main__":
    main()
