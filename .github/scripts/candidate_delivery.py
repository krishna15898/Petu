#!/usr/bin/env python3
"""Build-time candidate metadata and read-only promotion selection."""
from __future__ import annotations

import json
import os
from pathlib import Path
import subprocess
import zipfile
import shutil

import ci_support as ci
from resolve_release_version import bump_type

# Preserve upgrades from the former local deliveries (through version code 747),
# then derive unique increasing codes from the existing workflow's run counter.
VERSION_CODE_OFFSET = 1000


def release_bump(pr):
    return bump_type(title=pr.get("title", ""), body=pr.get("body") or "",
                     label_values=pr.get("labels", []))[0]


def owner_trigger(run, repo):
    owner = repo.split("/")[0].lower()
    return any((run.get(key) or {}).get("login", "").lower() == owner
               for key in ("actor", "triggering_actor"))


def trusted_producer(run, pr, repo):
    common = (run.get("status") == "completed" and run.get("conclusion") == "success"
              and run.get("path", "").split("@")[0] == ci.WORKFLOW
              and (run.get("head_repository") or {}).get("full_name") == repo
              and pr.get("head", {}).get("repo", {}).get("full_name") == repo
              and owner_trigger(run, repo))
    return bool(common and ((run.get("event") == "pull_request" and run.get("head_sha") == pr["head"]["sha"])
                            or (run.get("event") == "workflow_dispatch" and run.get("head_branch") == "main")))


def plan_pr():
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
    kind, repo = os.environ["GITHUB_EVENT_NAME"], os.environ["GITHUB_REPOSITORY"]
    if kind not in {"pull_request", "workflow_dispatch"}:
        raise ValueError("Candidate builds belong to PRs or explicit manual requests")
    pr = event.get("pull_request")
    if kind == "workflow_dispatch" and (number := (event.get("inputs") or {}).get("pr_number", "")):
        if not str(number).isdigit() or int(number) < 1 or os.environ.get("GITHUB_REF") != "refs/heads/main":
            raise ValueError("Request candidate builds from main with a valid PR number")
        pr = ci.api(f"repos/{repo}/pulls/{int(number)}")
        if pr.get("head", {}).get("repo", {}).get("full_name") != repo:
            raise ValueError("Manual candidate builds require a same-repository PR")
    if pr:
        if pr.get("base", {}).get("ref") != "main" or not ci.SHA.fullmatch(pr["head"]["sha"]):
            raise ValueError("Candidate PR must target main with an exact head")
        if kind == "workflow_dispatch" and pr.get("merged"):
            # Squash/rebase merges do not retain the original PR head in main's
            # ancestry. The resolver checks out the recorded merged commit.
            merged = pr.get("merge_commit_sha", "")
            if not ci.SHA.fullmatch(merged) or ci.run("git", "rev-parse", "HEAD") != merged:
                raise ValueError("Checked-out candidate differs from the recorded merged commit")
        elif subprocess.run(["git", "merge-base", "--is-ancestor", pr["head"]["sha"], "HEAD"]).returncode:
            raise ValueError("Checked-out candidate does not contain the PR head")
    plan = dict(event=kind, pr=pr, required=True, source_fingerprint=ci.source_fingerprint())
    ci.temp_file("petu-ci-plan.json").write_text(json.dumps(plan))
    ci.output("pr_number", pr["number"] if pr else 0)
    if pr:
        ci.version()
    code = VERSION_CODE_OFFSET + int(os.environ["GITHUB_RUN_NUMBER"])
    if not 0 < code < 2_100_000_000:
        raise ValueError("Invalid candidate version code")
    with open(os.environ["GITHUB_ENV"], "a") as output:
        output.write(f"PETU_VERSION_CODE={code}\n")


def pack():
    if not all(os.environ.get(name) for name in ci.INPUT_NAMES):
        raise ValueError("A promotable candidate requires the public Fitbit OAuth configuration")
    ci.pack()
    target = Path("release-candidate") / ci.MANIFEST_NAME
    manifest = json.loads(target.read_text())
    manifest["version_info"] = json.loads(ci.temp_file("petu-ci-version.json").read_text())
    manifest["release_bump"] = release_bump(ci.load_plan()["pr"])
    target.write_text(json.dumps(manifest, indent=2) + "\n")
    ci.summary(f"PR #{manifest['pr_number']} release candidate: {manifest['version']} "
               f"({manifest['version_code']}); unsigned APK SHA256 {manifest['apk_sha256']}. "
               "Main will sign and publish these compiled bytes without rebuilding.")


def pack_play_bundle():
    """Retain unsigned Play data separately; APK promotion accepts no extra files."""
    manifest = json.loads((Path("release-candidate") / ci.MANIFEST_NAME).read_text())
    if (not all(os.environ.get(name) for name in ci.INPUT_NAMES)
            or manifest.get("inputs_sha256") != ci.input_fingerprint()
            or manifest.get("source_fingerprint") != ci.source_fingerprint()):
        raise ValueError("Play bundle must belong to the current verified public-config candidate")
    bundle = Path("app/build/outputs/bundle/release/app-release.aab")
    if not bundle.is_file() or not 0 < bundle.stat().st_size <= 512 * 1024**2:
        raise ValueError("Play bundle is missing, empty or oversized")
    with zipfile.ZipFile(bundle) as archive:
        if "base/manifest/AndroidManifest.xml" not in archive.namelist():
            raise ValueError("Play bundle has no base manifest")
    destination = Path("play-bundle")
    destination.mkdir(exist_ok=False)
    shutil.copyfile(bundle, destination / "petu-release-unsigned.aab")
    (destination / ci.MANIFEST_NAME).write_text(json.dumps(manifest | {
        "artifact_kind": "unsigned_play_bundle",
        "aab_sha256": ci.file_hash(bundle),
    }, indent=2) + "\n")


def select(pr, fingerprint, inputs_hash):
    """Require an intact successful candidate; never compile a fallback on main."""
    repo = os.environ["GITHUB_REPOSITORY"]
    if pr.get("head", {}).get("repo", {}).get("full_name") != repo:
        raise ValueError("Promotion requires an owner-built same-repository PR candidate")
    head = pr["head"]["sha"]
    if not ci.SHA.fullmatch(head):
        raise ValueError("Invalid candidate PR head")
    workflow = f"repos/{repo}/actions/workflows/android-ci.yml/runs"
    normal = ci.api(f"{workflow}?event=pull_request&status=success&head_sha={head}&per_page=100")["workflow_runs"]
    manual = ci.api(f"{workflow}?event=workflow_dispatch&status=success&branch=main&per_page=100")["workflow_runs"]
    runs = {run["id"]: run for run in normal + manual}
    for run in sorted(runs.values(), key=lambda item: item["id"], reverse=True):
        if not trusted_producer(run, pr, repo):
            continue
        artifacts = ci.api(f"repos/{repo}/actions/runs/{run['id']}/artifacts?per_page=100")["artifacts"]
        name = f"release-candidate-pr-{pr['number']}-{run['id']}-{run['run_attempt']}"
        matching = [artifact for artifact in artifacts if artifact.get("name") == name]
        if not matching:
            continue  # Unrelated manual build, or a build without public OAuth configuration.
        if len(matching) != 1:
            raise ValueError("Ambiguous PR APK candidates; main will not rebuild it")
        for artifact in matching:
            if artifact.get("expired") or artifact.get("size_in_bytes", 0) > 1024**3:
                raise ValueError("Selected PR APK is expired or oversized; refresh the candidate; main will not rebuild it")
            archive = ci.temp_file(f"candidate-{artifact['id']}.zip")
            destination = ci.temp_file(f"candidate-{artifact['id']}")
            try:
                with archive.open("wb") as stream:
                    result = subprocess.run(["gh", "api", f"repos/{repo}/actions/artifacts/{artifact['id']}/zip"],
                                            stdout=stream, stderr=subprocess.PIPE)
                if result.returncode:
                    raise OSError("Candidate download failed")
                if artifact.get("digest") and artifact["digest"] != "sha256:" + ci.file_hash(archive):
                    raise ValueError("Candidate archive digest mismatch")
                manifest = ci.extract_candidate(archive, destination)
                if not isinstance(manifest, dict) or type(manifest.get("version_code")) is not int:
                    raise ValueError("Invalid candidate manifest")
                version = manifest.get("version", "")
                info = manifest.get("version_info", {})
                if (not isinstance(version, str) or not isinstance(info, dict)
                        or any(not isinstance(value, str) for value in info.values())
                        or not ci.SEMVER.fullmatch("v" + version) or info.get("version") != version
                        or info.get("tag") != "v" + version or manifest.get("release_bump") != release_bump(pr)):
                    raise ValueError("Invalid candidate release version")
                code = VERSION_CODE_OFFSET + run["run_number"]
                ci.validate_manifest(manifest, run, pr, repo, fingerprint, version, inputs_hash,
                                     destination / ci.APK_NAME, version_code=code)
            except (ValueError, KeyError, OSError, zipfile.BadZipFile):
                raise ValueError("Selected PR APK failed integrity/source/input validation; refresh the candidate; main will not rebuild it") from None
            return dict(path=str(destination / ci.APK_NAME), manifest=manifest,
                        artifact_id=artifact["id"], producer=run)
    raise ValueError("No current promotable PR APK (missing, expired or changed inputs). Refresh the owner-built candidate with pr_number, then rerun publication; main will not rebuild it.")


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("plan", "pack", "pack-play"))
    args = parser.parse_args()
    {"plan": plan_pr, "pack": pack, "pack-play": pack_play_bundle}[args.command]()
