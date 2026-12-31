"""Local, opt-in Kotlin formatting for new source files or a named set of files."""

import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / ".gradle/ktlint-cli-1.8.0-all.jar"
SHA256 = "369ad2b789f95a011f807e1fcb690ccef80bd7cd014fd139e73ae82dcc0baeab"


def permitted(path):
    # ktlint accepts globs and CLI flags. Pass only literal repository paths.
    if not re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_./ -]*", path.as_posix()):
        return False
    if any(name in {"..", "build", "generated", "vendor"} or name.startswith(".") for name in path.parts):
        return False
    if not path.is_file() or path.resolve() != ROOT / path:
        return False
    if path.name in {"build.gradle.kts", "settings.gradle.kts"}:
        return True
    return path.suffix == ".kt" and "src" in path.parts and path.parts[0] in {"app", "core", "feature", "build-logic"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="write automatic corrections")
    parser.add_argument("files", type=Path, nargs="*", help="paths relative to the repository root")
    args = parser.parse_args()
    if args.files:
        paths = args.files
        for path in paths:
            if not permitted(path):
                parser.error(f"Expected a Kotlin source or Gradle script in the repository: {path}")
    else:
        # Restrict adoption to new files. The existing Gradle hygiene check covers legacy code.
        added = subprocess.check_output(["git", "diff", "--name-only", "--diff-filter=A", "-z", "HEAD"])
        candidates = (Path(name) for name in os.fsdecode(added).split("\0") if name)
        paths = [path for path in candidates if permitted(path)]
    if not paths:
        print("No new Kotlin files in the Git diff.")
        return
    if not JAR.is_file():
        parser.error("Install ktlint as described in TESTING.md.")
    if hashlib.sha256(JAR.read_bytes()).hexdigest() != SHA256:
        parser.error(f"Unexpected ktlint SHA-256 for {JAR}")
    command = ["java", "-jar", str(JAR), "--relative"]
    if args.apply:
        command.append("--format")
    raise SystemExit(subprocess.call([*command, *map(str, paths)]))


if __name__ == "__main__":
    os.chdir(ROOT)
    main()
