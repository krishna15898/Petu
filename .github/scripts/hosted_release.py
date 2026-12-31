#!/usr/bin/env python3
"""Post-merge signed Releases, with no unsigned Release staging."""
from __future__ import annotations

import argparse
import base64
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

import ci_support as ci
import candidate_delivery as candidates
import release_delivery as delivery
from resolve_release_version import Version


class PublicationError(RuntimeError):
    def __init__(self, status, message):
        self.status = status
        super().__init__(message)


def release_api(method, path, payload=None):
    """Use the explicit repository API; keep release rejections diagnosable."""
    allowed = ((method == "POST" and path in {"git/refs", "releases"})
               or (method == "GET" and re.fullmatch(r"(?:git/ref/tags/v\d+\.\d+\.\d+|releases/\d+)", path))
               or (method == "PATCH" and re.fullmatch(r"releases/\d+", path)))
    if not allowed:
        raise ValueError("Unexpected release API operation")
    args = ["gh", "api", "--method", method, f"repos/{delivery.REPO}/{path}"]
    if payload is not None:
        args += ["--input", "-"]
    result = subprocess.run(args, input=json.dumps(payload) if payload is not None else None,
                            text=True, capture_output=True)
    try:
        data = json.loads(result.stdout)
    except (ValueError, TypeError):
        data = None
    if result.returncode:
        reason = data.get("message", "") if isinstance(data, dict) else ""
        if not reason:
            reason = result.stderr.strip() or "GitHub returned no error details"
        if isinstance(data, dict) and isinstance(data.get("errors"), list):
            details = [{key: item[key] for key in ("resource", "field", "code", "message") if key in item}
                       if isinstance(item, dict) else str(item) for item in data["errors"]]
            reason += " " + json.dumps(details)
        # This API payload contains release metadata only. Still redact configured
        # bindings if an upstream response unexpectedly echoes credentials.
        for name in (*ci.INPUT_NAMES, "GH_TOKEN", "GITHUB_TOKEN", "KEYSTORE_BASE64",
                     "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD"):
            value = os.environ.get(name, "")
            for sensitive in (value, *value.splitlines()):
                if sensitive:
                    reason = reason.replace(sensitive, "***")
        reason = re.sub(r"https?://[^\s)]+", "[GitHub API URL]", reason)
        status = str(data.get("status", "")) if isinstance(data, dict) else ""
        if not re.fullmatch(r"[45]\d\d", status):
            found = re.search(r"HTTP\s+(\d{3})", result.stderr)
            status = found[1] if found else "unknown"
        raise PublicationError(status, f"GitHub publication {method} failed (HTTP {status}): {reason[:500]}")
    if not isinstance(data, dict):
        raise ValueError("GitHub returned an invalid release response")
    return data


def create_release_tag(tag, sha):
    if not ci.SEMVER.fullmatch(tag) or not ci.SHA.fullmatch(sha):
        raise ValueError("Invalid release tag/source")
    # Reserve the immutable source before a long build. A later main merge must
    # not turn release creation into a request to create a tag for old workflows.
    try:
        result = release_api("GET", f"git/ref/tags/{tag}")
    except PublicationError as error:
        if error.status != "404":
            raise
        result = release_api("POST", "git/refs", dict(ref=f"refs/tags/{tag}", sha=sha))
    if (result.get("ref") != f"refs/tags/{tag}" or result.get("object", {}).get("sha") != sha
            or result.get("object", {}).get("type") != "commit"):
        raise ValueError("Created release tag/source mismatch; tag retained")


def assert_release_tag(tag, sha):
    result = release_api("GET", f"git/ref/tags/{tag}")
    if (result.get("ref") != f"refs/tags/{tag}" or result.get("object", {}).get("sha") != sha
            or result.get("object", {}).get("type") != "commit"):
        raise ValueError("Release tag changed while building; refusing publication")


def create_signed_draft(tag, sha, notes):
    draft = release_api("POST", "releases", dict(tag_name=tag, target_commitish=sha,
        name=f"Petu {tag}", body=notes, draft=True, prerelease=False))
    if (draft.get("draft") is not True or draft.get("tag_name") != tag
            or draft.get("target_commitish") != sha or type(draft.get("id")) is not int):
        raise ValueError("Created signed draft metadata mismatch; draft retained")
    return draft


def main_source_guard():
    owner = delivery.REPO.split("/", 1)[0]
    approved = os.environ.get("APPROVED_RELEASE_SHA", "")
    if (os.environ.get("GITHUB_REPOSITORY") != delivery.REPO
            or os.environ.get("GITHUB_EVENT_NAME") != "workflow_dispatch"
            or os.environ.get("GITHUB_REF") != "refs/heads/main"
            or os.environ.get("GITHUB_ACTOR") != owner
            or os.environ.get("GITHUB_TRIGGERING_ACTOR") != owner
            or not ci.SHA.fullmatch(approved)
            or os.environ.get("GITHUB_SHA") != approved
            or ci.run("git", "rev-parse", "HEAD") != approved):
        raise ValueError("Publication requires an owner dispatch approving this exact main commit")


def published_releases():
    releases, page = [], 1
    while True:
        rows = ci.api(f"repos/{delivery.REPO}/releases?per_page=100&page={page}")
        releases.extend(row for row in rows if not row["draft"])
        if len(rows) < 100:
            return releases
        page += 1


def next_version_code(releases):
    # Last legacy stable APK used 706. Direct local deliveries after it carry
    # signed manifests; include every prerelease so installed updates never regress.
    highest = 706
    for release in releases:
        if any(asset["name"] == "signed-build.json" for asset in release["assets"]):
            with tempfile.TemporaryDirectory() as directory:
                delivery.download_assets(release, directory, ["signed-build.json"])
                manifest = json.loads((Path(directory) / "signed-build.json").read_text())
            code = manifest["version_code"]
            if type(code) is not int or not 0 < code < 2_100_000_000:
                raise ValueError("Invalid published version code")
            highest = max(highest, code)
    result = max(highest + 1, int(os.environ["GITHUB_RUN_NUMBER"]))
    if result >= 2_100_000_000:
        raise ValueError("Version code exhausted")
    return result


def plan():
    main_source_guard()
    ci.plan(publication=True)
    current = ci.load_plan()
    publish = bool(current["required"] and current["pr"])
    if publish and current["source_fingerprint"] != ci.source_fingerprint("origin/main"):
        ci.summary("Newer main has different build inputs; approve a release from the current main instead.")
        publish = False
    ci.output("publish", publish)
    if not publish:
        return
    candidate = candidates.select(current["pr"], current["source_fingerprint"], ci.input_fingerprint())
    version = candidate["manifest"]["version_info"]
    releases = published_releases()
    candidate_version = Version.from_tag(version["tag"])
    stable = [value for item in releases if (value := Version.from_tag(item["tag_name"])) is not None]
    if candidate_version is None or (stable and candidate_version <= max(stable)):
        raise ValueError("PR APK release version is stale; refresh the PR candidate")
    ci.temp_file("petu-ci-version.json").write_text(json.dumps(version))
    code = candidate["manifest"]["version_code"]
    if code < next_version_code(releases):
        raise ValueError("PR APK version code is stale; refresh the PR candidate")
    ci.temp_file("petu-promotion.json").write_text(json.dumps(candidate))
    delivery.require_absent_release(version["tag"])
    create_release_tag(version["tag"], os.environ["GITHUB_SHA"])
    # GITHUB_* variables cannot be changed through GITHUB_ENV. The build and
    # APK verifier both read this explicit task-owned version first.
    with open(os.environ["GITHUB_ENV"], "a") as output:
        output.write(f"PETU_VERSION_CODE={code}\nPETU_VERSION_NAME={version['version']}\n")


def publish():
    main_source_guard()
    current = ci.load_plan()
    if not current["required"] or not current["pr"]:
        raise ValueError("Publication requires a merged PR with changed build inputs")
    values = json.loads(ci.temp_file("petu-ci-version.json").read_text())
    tag, sha = values["tag"], os.environ["GITHUB_SHA"]
    delivery.require_absent_release(tag)
    code = int(os.environ["PETU_VERSION_CODE"])
    if code < next_version_code(published_releases()):
        raise ValueError("Published deliveries advanced; refusing a stale version code")
    candidate = json.loads(ci.temp_file("petu-promotion.json").read_text())
    unsigned = Path(candidate["path"])
    if delivery.digest(unsigned) != candidate["manifest"]["apk_sha256"]:
        raise ValueError("PR APK bytes changed after candidate validation")
    expected = dict(package=delivery.PACKAGE, version_code=code, version_name=values["version"])
    if delivery.apk_info(unsigned) != expected:
        raise ValueError("Release APK package/version differs from the plan")
    assert_release_tag(tag, sha)
    if subprocess.run([str(delivery.tools() / "apksigner"), "verify", str(unsigned)],
                      stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0:
        raise ValueError("PR candidate must be unsigned before production signing")
    delivery.run("python3", Path(__file__).with_name("verify_litertlm_apk.py"), unsigned)
    with tempfile.TemporaryDirectory() as temp:
        directory = Path(temp)
        keystore = directory / "release.keystore"
        with keystore.open("xb") as output:
            os.chmod(keystore, 0o600)
            output.write(base64.b64decode("".join(os.environ["KEYSTORE_BASE64"].split()), validate=True))
        aligned, signed = directory / "aligned.apk", directory / delivery.SIGNED
        delivery.run(delivery.tools() / "zipalign", "-f", "-P", "16", "4", unsigned, aligned)
        delivery.run(delivery.tools() / "apksigner", "sign", "--ks", keystore,
                     "--ks-key-alias", os.environ["RELEASE_KEY_ALIAS"],
                     "--ks-pass", "env:RELEASE_STORE_PASSWORD", "--key-pass", "env:RELEASE_KEY_PASSWORD",
                     "--out", signed, aligned)
        delivery.certificate(signed)
        delivery.run(delivery.tools() / "zipalign", "-c", "-P", "16", "4", signed)
        if delivery.apk_info(signed) != expected:
            raise ValueError("Signing changed APK identity")
        delivery.run("python3", Path(__file__).with_name("verify_litertlm_apk.py"), signed)
        manifest = directory / "signed-build.json"
        manifest.write_text(json.dumps(dict(expected, tag=tag, source_sha=sha,
            signed_sha256=delivery.digest(signed), certificate_sha256=delivery.CERT,
            signing_run_id=os.environ["GITHUB_RUN_ID"],
            candidate_run_id=candidate["producer"]["id"],
            candidate_run_attempt=candidate["producer"]["run_attempt"],
            candidate_artifact_id=candidate["artifact_id"],
            candidate_head_sha=candidate["manifest"]["pr_head_sha"],
            candidate_merge_sha=candidate["manifest"]["tested_merge_sha"],
            candidate_unsigned_sha256=candidate["manifest"]["apk_sha256"],
            candidate_inputs_sha256=candidate["manifest"]["inputs_sha256"],
            source_fingerprint=candidate["manifest"]["source_fingerprint"],
            verification_scope="PR APK build/R8; main validates, signs and publishes the same candidate; tests/lint local"), indent=2) + "\n")
        sums = directory / "SHA256SUMS"
        sums.write_text(f"{delivery.digest(signed)}  {signed.name}\n{delivery.digest(manifest)}  {manifest.name}\n")
        body, notes = directory / "pr.md", directory / "notes.md"
        pr = current["pr"]
        body.write_text(pr.get("body") or "")
        subprocess.run(["python3", str(Path(__file__).with_name("render_release_notes.py")),
            "--version", tag, "--pr-title", pr["title"], "--pr-body-file", str(body),
            "--pr-number", str(pr["number"]), "--repository", delivery.REPO,
            "--previous-tag", values.get("notes_start_tag") or values.get("previous_tag", ""),
            "--output", str(notes)], check=True)
        delivery.upload_host_guard()
        assert_release_tag(tag, sha)
        release = create_signed_draft(tag, sha, notes.read_text())
        delivery.upload_assets(release, [signed, manifest, sums])
        release = release_api("GET", f"releases/{release['id']}")
        if (not release["draft"] or release["target_commitish"] != sha
                or {a["name"] for a in release["assets"]} != {signed.name, manifest.name, sums.name}):
            raise ValueError("Signed draft changed; refusing publication")
        with tempfile.TemporaryDirectory() as back:
            delivery.download_assets(release, back, [signed.name, manifest.name, sums.name])
            for path in (signed, manifest, sums):
                if delivery.digest(Path(back) / path.name) != delivery.digest(path):
                    raise ValueError("Signed asset readback mismatch; draft retained")
            delivery.certificate(Path(back) / signed.name)
        assert_release_tag(tag, sha)
        release_api("PATCH", f"releases/{release['id']}", dict(draft=False, make_latest="true"))
        published = release_api("GET", f"releases/{release['id']}")
        if published["draft"] or published["prerelease"]:
            raise ValueError("Release publication readback failed")
        print(published["html_url"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("plan", "publish"))
    args = parser.parse_args()
    {"plan": plan, "publish": publish}[args.command]()
