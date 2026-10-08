#!/usr/bin/env python3
"""Summarize existing unit-test reports without running any additional checks."""
import os
from pathlib import Path
import xml.etree.ElementTree as ET


def summarize(root: Path) -> dict:
    reports = sorted(root.glob("**/build/test-results/testDebugUnitTest/TEST-*.xml"))
    reports += sorted((root / "build-logic").glob("build/test-results/test/TEST-*.xml"))
    modules = {}
    for report in reports:
        parts = report.relative_to(root).parts
        module = ":" + ":".join(parts[:parts.index("build")])
        suite = ET.parse(report).getroot()
        totals = modules.setdefault(module, dict(tests=0, failures=0, errors=0, skipped=0, seconds=0.0))
        for key in ("tests", "failures", "errors", "skipped"):
            totals[key] += int(suite.get(key, "0"))
        totals["seconds"] += float(suite.get("time", "0"))
    return modules


def render(modules: dict) -> str:
    if not modules:
        return "## Unit tests\n\nNo reports produced; check the compilation/test step.\n"
    lines = ["## Unit tests", "", "| Module | Tests | Failed/errors | Skipped | Suite seconds |",
             "| --- | ---: | ---: | ---: | ---: |"]
    total = {key: sum(row[key] for row in modules.values()) for key in next(iter(modules.values()))}
    for module, row in [*sorted(modules.items()), ("**Total**", total)]:
        lines.append(f"| {module} | {row['tests']} | {row['failures'] + row['errors']} | {row['skipped']} | {row['seconds']:.2f} |")
    lines += ["", "Suite seconds sum test execution across processes; they are not job elapsed time.",
              "Configuration, dependency restoration and compilation are outside these durations.", ""]
    return "\n".join(lines)


if __name__ == "__main__":
    result = render(summarize(Path.cwd()))
    print(result)
    if destination := os.environ.get("GITHUB_STEP_SUMMARY"):
        with Path(destination).open("a") as output:
            output.write(result)
