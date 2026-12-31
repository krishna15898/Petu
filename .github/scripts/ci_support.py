#!/usr/bin/env python3
"""Small, testable helpers for hosted CI and fail-closed release promotion.

No third-party Python dependencies. Candidate APKs are reused only from successful
runs of this workflow on the same repository/PR head, with matching source, version,
and release inputs. A cache hit is never a reason to skip a verification task.
"""
from __future__ import annotations

import argparse
import base64
import binascii
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

WORKFLOW = ".github/workflows/android-ci.yml"
APK_NAME = "petu-release-unsigned.apk"
MANIFEST_NAME = "manifest.json"
SCHEMA = 1
ROOT_DOCS = {"AGENTS.md", "README.md", "CONTRIBUTING.md", "SECURITY.md", "TESTING.md"}
INPUT_NAMES = ()
ROUTES = (
    "com.mrperfectlyfine.petu.ui.settings.LegalDocument",
    "com.mrperfectlyfine.petu.ui.navigation.HomeRoute",
    "com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.AnalysisRoute",
    "com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodSymptomLogRoute",
    "com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute",
    "com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceAnalysisRulesRoute",
)
SHA = re.compile(r"^[0-9a-f]{40}$")
SEMVER = re.compile(r"^v\d+\.\d+\.\d+$")


def run(*args: str) -> str:
    return subprocess.check_output(list(args), text=True).strip()


def api(endpoint: str):
    return json.loads(run("gh", "api", endpoint))


def temp_file(name: str) -> Path:
    return Path(os.environ["RUNNER_TEMP"]) / name


def output(name: str, value) -> None:
    value = str(value).lower() if isinstance(value, bool) else str(value)
    if "\n" in value or "\r" in value:
        raise ValueError(f"Multiline Actions output rejected: {name}")
    with open(os.environ["GITHUB_OUTPUT"], "a") as stream:
        stream.write(f"{name}={value}\n")


def summary(message: str) -> None:
    if path := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(path, "a") as stream:
            stream.write(message + "\n")
    print(message)


def require_checks() -> None:
    """PRs build APKs only; manual verification must also run the unit gate."""
    event = os.environ["GITHUB_EVENT_NAME"]
    expected_units = {"pull_request": "skipped", "workflow_dispatch": "success"}.get(event)
    if (expected_units is None or os.environ.get("BUILD_APKS_RESULT") != "success"
            or os.environ.get("UNIT_TESTS_RESULT") != expected_units):
        raise RuntimeError("Required verification jobs did not complete with the expected results")
    summary("APK verification passed." if event == "pull_request" else "APK and unit verification passed.")


def is_build_path(path: str) -> bool:
    # Markdown inside app/feature assets IS a build input. Do not ignore *.md
    # globally, as the previous workflow/fingerprint did.
    return not (
        path in ROOT_DOCS
        or path.startswith("docs/")
        or (path.startswith(".claude/") and path.endswith(".md"))
        or path in {".github/pull_request_template.md", ".github/AGENTS.md"}
    )


def source_fingerprint(ref: str = "HEAD") -> str:
    records = subprocess.check_output(["git", "ls-tree", "-r", "-z", ref]).split(b"\0")
    digest = hashlib.sha256()
    for record in sorted(record for record in records if record):
        _metadata, path = record.split(b"\t", 1)
        if is_build_path(os.fsdecode(path)):
            # Includes file mode, object type/SHA and path; detects removals,
            # renames and executable-bit changes without hashing every file.
            digest.update(record + b"\0")
    return digest.hexdigest()


def input_fingerprint(values=None) -> str:
    values = os.environ if values is None else values
    framed = [[name, values.get(name, "")] for name in INPUT_NAMES]
    return hashlib.sha256(json.dumps(framed, separators=(",", ":")).encode()).hexdigest()


def matching_merge(prs: list[dict], sha: str, repo: str) -> dict | None:
    matches = [pr for pr in prs if pr.get("merged_at")
               and pr.get("merge_commit_sha") == sha
               and pr.get("base", {}).get("ref") == "main"
               and pr.get("base", {}).get("repo", {}).get("full_name") == repo]
    if len(matches) > 1:
        raise RuntimeError("Ambiguous merged PR for main commit; refusing to publish")
    return matches[0] if matches else None


def changed_paths(base: str) -> list[str] | None:
    if not SHA.fullmatch(base) or base == "0" * 40:
        return None
    try:
        if subprocess.run(["git", "cat-file", "-e", f"{base}^{{commit}}"],
                          stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode:
            subprocess.run(["git", "fetch", "--no-tags", "--depth=1", "origin", base], check=True)
        raw = subprocess.check_output(["git", "diff", "--name-only", "-z", base, "HEAD"])
        return [os.fsdecode(p) for p in raw.split(b"\0") if p]
    except subprocess.CalledProcessError:
        return None  # Unknown impact => full verification, never an unsafe skip.


def merged_pr_paths(repo: str, number: int) -> list[str] | None:
    paths = []
    for page in range(1, 31):
        files = api(f"repos/{repo}/pulls/{number}/files?per_page=100&page={page}")
        for item in files:
            paths.append(item["filename"])
            if previous := item.get("previous_filename"):
                paths.append(previous)
        if len(files) < 100:
            return paths
    # GitHub caps this endpoint at 3,000 files. Treat truncated scope as unknown.
    return None


def plan(*, publication: bool = False) -> None:
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
    kind, repo, sha = (os.environ[k] for k in ("GITHUB_EVENT_NAME", "GITHUB_REPOSITORY", "GITHUB_SHA"))
    pr = event.get("pull_request")
    merged = publication or kind == "push"
    if merged:
        pr = matching_merge(api(f"repos/{repo}/commits/{sha}/pulls?per_page=100"), sha, repo)
    base = pr["base"]["sha"] if kind == "pull_request" else event.get("before", "")
    if publication:
        paths = None
        if pr:
            # The PR files cover multi-commit rebase merges. The first-parent
            # diff also includes changes made while merging the exact release SHA.
            pr_paths = merged_pr_paths(repo, pr["number"])
            main_paths = changed_paths(run("git", "rev-parse", "HEAD^1"))
            if pr_paths is not None and main_paths is not None:
                paths = pr_paths + main_paths
    else:
        paths = changed_paths(base) if kind != "workflow_dispatch" else None
    required = paths is None or any(is_build_path(path) for path in paths)
    # Only the exact merged PR controls the release decision. A draft or ready
    # PR carrying the same label still runs the normal verification path.
    skip_release = merged and pr is not None and any(
        label.get("name") == "release:skip" for label in pr.get("labels", [])
    )
    if skip_release:
        required = False
    already = False
    if merged and pr and required:
        # All releases made by this workflow use the exact commit as target.
        releases = api(f"repos/{repo}/releases?per_page=30")
        already = any(not release.get("draft") and SEMVER.fullmatch(release.get("tag_name", ""))
                      and release.get("target_commitish") == sha for release in releases)
        required = required and not already
    result = {"event": kind, "pr": pr, "required": required,
              "source_fingerprint": source_fingerprint(), "already_released": already}
    temp_file("petu-ci-plan.json").write_text(json.dumps(result))
    output("build_required", required)
    output("pr_number", pr["number"] if pr else 0)
    output("trusted_pr", bool(pr and pr.get("head", {}).get("repo", {}).get("full_name") == repo))
    output("merged_pr", bool(merged and pr))
    if skip_release:
        reason = "release skipped by the merged PR's release:skip label"
    elif required:
        reason = "full build/verification required"
    elif already:
        reason = "this commit already has a semantic release"
    else:
        reason = "documentation-only change"
    summary(f"### CI plan\n{reason}. Runner: standard GitHub-hosted Ubuntu x64.")


def load_plan() -> dict:
    return json.loads(temp_file("petu-ci-plan.json").read_text())


def version() -> None:
    pr = load_plan().get("pr") or {}
    env = dict(os.environ, PR_TITLE=pr.get("title", ""), PR_BODY=pr.get("body") or "",
               PR_LABELS_JSON=json.dumps(pr.get("labels", [])))
    text = subprocess.check_output([sys.executable, str(Path(__file__).with_name("resolve_release_version.py"))],
                                   env=env, text=True)
    values = dict(line.split("=", 1) for line in text.splitlines() if "=" in line)
    if not SEMVER.fullmatch(values.get("tag", "")) or values.get("version") != values["tag"][1:]:
        raise ValueError("Release resolver returned an invalid semantic version")
    temp_file("petu-ci-version.json").write_text(json.dumps(values))
    for key in ("version", "tag", "previous_tag", "notes_start_tag"):
        output(key, values.get(key, ""))
    with open(os.environ["GITHUB_ENV"], "a") as stream:
        stream.write(f"PETU_VERSION_NAME={values['version']}\n")


def prepare_inputs() -> None:
    # Native Google authorization uses package/certificate registration. No provider
    # credential or OAuth client value is compiled from repository secrets.
    Path("local.properties").write_text("")
    os.chmod("local.properties", 0o600)
    output("candidate_ready", True)


def configuration_cache() -> None:
    # No persistent project configuration cache without a dedicated encryption
    # secret. The Gradle-generated keystore must never accompany cached state.
    key = os.environ.get("GRADLE_ENCRYPTION_KEY", "").strip()
    if not key:
        output("enabled", False)
        return
    try:
        decoded = base64.b64decode(key, validate=True)
    except (ValueError, binascii.Error):
        raise ValueError("GRADLE_ENCRYPTION_KEY must be a base64-encoded AES key") from None
    if len(decoded) not in {16, 24, 32}:
        raise ValueError("GRADLE_ENCRYPTION_KEY must encode 16, 24 or 32 bytes")
    properties = Path("local.properties")
    contents = properties.read_bytes() if properties.exists() else b""
    # Rotating the encryption key or baked inputs selects a different cache;
    # neither value is exposed in cache names or helper logs.
    fingerprint = hashlib.sha256(decoded + b"\0" + contents).hexdigest()
    output("fingerprint", fingerprint)
    output("enabled", True)


def file_hash(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def check_routes() -> None:
    lines = set(Path("app/build/outputs/mapping/release/mapping.txt").read_text().splitlines())
    missing = [route for route in ROUTES if f"{route} -> {route}:" not in lines]
    if missing:
        raise RuntimeError("R8 changed/removed navigation routes: " + ", ".join(missing))


def check_jni() -> None:
    apks = list(Path("app/build/outputs/apk/release").glob("*.apk"))
    if len(apks) != 1:
        raise RuntimeError("Expected exactly one minified release APK for JNI verification")
    print(run(sys.executable, str(Path(__file__).with_name("verify_litertlm_apk.py")), str(apks[0])))


def check_versions() -> None:
    expected_code = int(os.environ.get("PETU_VERSION_CODE") or os.environ["GITHUB_RUN_NUMBER"])
    expected_name = os.environ["PETU_VERSION_NAME"]
    for variant in ("debug", "release"):
        metadata = json.loads(Path(f"app/build/outputs/apk/{variant}/output-metadata.json").read_text())
        elements = metadata.get("elements", [])
        if len(elements) != 1:
            raise RuntimeError(f"Expected one {variant} APK version record")
        if elements[0].get("versionCode") != expected_code or elements[0].get("versionName") != expected_name:
            raise RuntimeError(f"{variant} APK version differs from the planned CI version")


def pack() -> None:
    check_routes()
    check_jni()
    check_versions()
    plan_data = load_plan()
    pr = plan_data.get("pr")
    if not pr:
        raise RuntimeError("Candidate packaging requires PR metadata")
    apks = list(Path("app/build/outputs/apk/release").glob("*-unsigned.apk"))
    if len(apks) != 1:
        raise RuntimeError(f"Expected exactly one unsigned release APK; found {len(apks)}")
    destination = Path("release-candidate")
    destination.mkdir(exist_ok=True)
    shutil.copyfile(apks[0], destination / APK_NAME)
    manifest = {
        "schema": SCHEMA, "repository": os.environ["GITHUB_REPOSITORY"], "workflow": WORKFLOW,
        "pr_number": pr["number"], "pr_head_sha": pr["head"]["sha"],
        "tested_merge_sha": run("git", "rev-parse", "HEAD"),
        "run_id": int(os.environ["GITHUB_RUN_ID"]), "run_attempt": int(os.environ["GITHUB_RUN_ATTEMPT"]),
        "version_code": int(os.environ.get("PETU_VERSION_CODE") or os.environ["GITHUB_RUN_NUMBER"]), "version": os.environ["PETU_VERSION_NAME"],
        "source_fingerprint": plan_data["source_fingerprint"], "inputs_sha256": input_fingerprint(),
        "apk_sha256": file_hash(destination / APK_NAME),
    }
    (destination / MANIFEST_NAME).write_text(json.dumps(manifest, indent=2) + "\n")


def valid_producer(run_data: dict, pr: dict, repo: str) -> bool:
    return (run_data.get("status") == "completed" and run_data.get("conclusion") == "success"
            and run_data.get("event") == "pull_request"
            and run_data.get("path", "").split("@")[0] == WORKFLOW
            and run_data.get("head_sha") == pr["head"]["sha"]
            and (run_data.get("head_repository") or {}).get("full_name") == repo
            and pr.get("head", {}).get("repo", {}).get("full_name") == repo)


def validate_manifest(manifest: dict, run_data: dict, pr: dict, repo: str,
                      fingerprint: str, version_name: str, inputs_hash: str, apk: Path,
                      *, version_code: int | None = None) -> None:
    if not isinstance(manifest, dict):
        raise ValueError("Candidate manifest must be an object")
    expected = {"schema": SCHEMA, "repository": repo, "workflow": WORKFLOW,
                "pr_number": pr["number"], "pr_head_sha": pr["head"]["sha"],
                "run_id": run_data["id"], "run_attempt": run_data["run_attempt"],
                "version_code": run_data["run_number"] if version_code is None else version_code, "source_fingerprint": fingerprint,
                "version": version_name, "inputs_sha256": inputs_hash, "apk_sha256": file_hash(apk)}
    for key, value in expected.items():
        if manifest.get(key) != value:
            raise ValueError(f"Candidate mismatch: {key}")
    if not isinstance(manifest.get("tested_merge_sha"), str) or not SHA.fullmatch(manifest["tested_merge_sha"]):
        raise ValueError("Candidate has no tested merge SHA")


def extract_candidate(archive: Path, destination: Path) -> dict:
    # Never extract arbitrary artifact paths, symlinks or scripts on the release runner.
    destination.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive) as source:
        if sorted(source.namelist()) != sorted((APK_NAME, MANIFEST_NAME)):
            raise ValueError("Unexpected candidate archive contents")
        if source.getinfo(MANIFEST_NAME).file_size > 65536 or source.getinfo(APK_NAME).file_size > 1024**3:
            raise ValueError("Candidate exceeds size limits")
        manifest = json.loads(source.read(MANIFEST_NAME))
        with source.open(APK_NAME) as incoming, (destination / APK_NAME).open("wb") as outgoing:
            shutil.copyfileobj(incoming, outgoing)
    return manifest


def reuse() -> None:
    output("reuse", False)
    data, repo = load_plan(), os.environ["GITHUB_REPOSITORY"]
    pr = data.get("pr")
    if not pr or pr.get("head", {}).get("repo", {}).get("full_name") != repo:
        summary("No trusted same-repository PR candidate: running the full gate.")
        return
    head = pr["head"]["sha"]
    if not SHA.fullmatch(head):
        raise ValueError("Invalid PR head SHA")
    try:
        runs = api(f"repos/{repo}/actions/workflows/android-ci.yml/runs?event=pull_request&status=success&head_sha={head}&per_page=30")["workflow_runs"]
        for producer in sorted(runs, key=lambda r: r["id"], reverse=True):
            if not valid_producer(producer, pr, repo):
                continue
            artifacts = api(f"repos/{repo}/actions/runs/{producer['id']}/artifacts?per_page=100")["artifacts"]
            for artifact in artifacts:
                if artifact.get("expired") or artifact["name"] != f"release-candidate-pr-{pr['number']}":
                    continue
                archive = temp_file(f"candidate-{artifact['id']}.zip")
                destination = temp_file(f"candidate-{artifact['id']}")
                try:
                    with archive.open("wb") as stream:
                        subprocess.run(["gh", "api", f"repos/{repo}/actions/artifacts/{artifact['id']}/zip"], stdout=stream, check=True)
                    manifest = extract_candidate(archive, destination)
                    validate_manifest(manifest, producer, pr, repo, data["source_fingerprint"],
                                      os.environ["PETU_VERSION_NAME"], input_fingerprint(), destination / APK_NAME)
                except (ValueError, KeyError, OSError, zipfile.BadZipFile, subprocess.CalledProcessError) as error:
                    print(f"Candidate rejected ({type(error).__name__}); trying next candidate.")
                    continue
                output("reuse", True)
                output("path", destination / APK_NAME)
                summary(f"Reusing verified unsigned APK from PR #{pr['number']}, run {producer['id']}; no APK rebuild; main unit verification still required.")
                return
    except (KeyError, ValueError, subprocess.CalledProcessError):
        print("Candidate lookup unavailable; falling back to full verification.")
    summary("No matching successful candidate (source/version/inputs may have changed): running the full gate.")


def publish() -> None:
    pr = load_plan().get("pr")
    if not pr:
        raise RuntimeError("Semantic publication requires a merged PR")
    values = json.loads(temp_file("petu-ci-version.json").read_text())
    body, notes = temp_file("pr-body.md"), temp_file("release-notes.md")
    body.write_text(pr.get("body") or "")
    subprocess.run([sys.executable, str(Path(__file__).with_name("render_release_notes.py")),
                    "--version", values["tag"], "--pr-title", pr["title"], "--pr-body-file", str(body),
                    "--pr-number", str(pr["number"]), "--repository", os.environ["GITHUB_REPOSITORY"],
                    "--previous-tag", values.get("notes_start_tag") or values.get("previous_tag", ""),
                    "--output", str(notes)], check=True)
    subprocess.run(["gh", "release", "create", values["tag"], "dist/petu-release.apk",
                    "--target", os.environ["GITHUB_SHA"], "--title", f"Petu {values['tag']}",
                    "--notes-file", str(notes), "--latest"], check=True)


if __name__ == "__main__":
    commands = {"plan": plan, "version": version, "prepare-inputs": prepare_inputs,
                "require-checks": require_checks,
                "check-routes": check_routes, "check-jni": check_jni, "pack": pack, "reuse": reuse, "publish": publish,
                "configuration-cache": configuration_cache, "check-versions": check_versions}
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=commands)
    args = parser.parse_args()
    commands[args.command]()
