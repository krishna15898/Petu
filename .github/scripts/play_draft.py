#!/usr/bin/env python3
"""Prepare a Google Play testing draft from a published Petu release."""

from __future__ import annotations

import argparse
import base64
from contextlib import nullcontext
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote
from urllib.request import Request, urlopen
from zipfile import BadZipFile, ZipFile

import candidate_delivery as candidates
import ci_support as ci
import hosted_release
import release_delivery as delivery

BUNDLE = "petu-release-unsigned.aab"
SIGNED_BUNDLE = "petu-release-upload-signed.aab"
APK = "petu-play-signed.apk"
MAX_BUNDLE = 512 * 1024**2  # Matches the retained bundle contract.
TEST_TRACKS = {"internal": "Internal testing", "alpha": "Closed testing (Alpha)", "beta": "Open testing (Beta)"}
PLAY_HOST = "https://androidpublisher.googleapis.com"
APP = f"/androidpublisher/v3/applications/{delivery.PACKAGE}"


def fingerprint(value):
    value = value.replace(":", "").strip().lower()
    if not delivery.HASH.fullmatch(value):
        raise ValueError("Configure the Play certificate's SHA-256 fingerprint")
    return value


def select_release(tag, directory):
    repo = f"repos/{delivery.REPO}"
    if tag == "latest":
        release = ci.api(f"{repo}/releases/latest")
        tag = release["tag_name"]
    elif ci.SEMVER.fullmatch(tag):
        release = ci.api(f"{repo}/releases/tags/{tag}")
    else:
        raise ValueError("Enter latest or a published stable release tag, for example v2.21.4")
    if (not ci.SEMVER.fullmatch(tag) or release.get("draft") is not False
            or release.get("prerelease") is not False or release.get("tag_name") != tag):
        raise ValueError("Select a published stable GitHub release")
    assets = [asset for asset in release["assets"] if asset["name"] == "signed-build.json"]
    if len(assets) != 1 or not 0 < assets[0]["size"] <= 64 * 1024:
        raise ValueError("The release has no valid hosted signing manifest")
    delivery.download_assets(release, directory, ["signed-build.json"])
    record = json.loads((directory / "signed-build.json").read_text())
    sha, code = record["source_sha"], record["version_code"]
    if (
        record["tag"] != tag or record["version_name"] != tag[1:]
        or record["package"] != delivery.PACKAGE or not ci.SHA.fullmatch(sha)
        or record["certificate_sha256"] != delivery.CERT
        or type(code) is not int or not 0 < code <= 2_100_000_000
    ):
        raise ValueError("Published signing manifest does not match the selected release")
    hosted_release.assert_release_tag(tag, sha)
    pr = ci.matching_merge(ci.api(f"{repo}/commits/{sha}/pulls"), sha, delivery.REPO)
    if not pr or pr["head"]["sha"] != record["candidate_head_sha"]:
        raise ValueError("Cannot establish the original merged PR")
    run_id, attempt = record["candidate_run_id"], record["candidate_run_attempt"]
    if any(type(item) is not int or item <= 0 for item in (run_id, attempt)):
        raise ValueError("Invalid candidate workflow reference")
    run = ci.api(f"{repo}/actions/runs/{run_id}/attempts/{attempt}")
    if (
        not candidates.trusted_producer(run, pr, delivery.REPO)
        or code != candidates.VERSION_CODE_OFFSET + run["run_number"]
        or run["id"] != run_id or run["run_attempt"] != attempt
    ):
        raise ValueError("The release's original candidate run could not be verified")
    ci.summary(f"Selected {tag}, version code {code}, from successful Android CI run {run_id}.")
    return tag, pr["number"]


def release_bundle(record, pr_number, directory):
    repo = f"repos/{delivery.REPO}"
    run_id, attempt = record["candidate_run_id"], record["candidate_run_attempt"]
    name = f"play-bundle-pr-{pr_number}-{run_id}-{attempt}"
    artifacts = ci.api(f"{repo}/actions/runs/{run_id}/artifacts?per_page=100")["artifacts"]
    matches = [artifact for artifact in artifacts if artifact["name"] == name]
    if len(matches) != 1 or matches[0]["expired"]:
        raise ValueError(f"Retained bundle {name} is missing or expired. Use its original saved AAB or select a newer release.")
    artifact = matches[0]
    if not 0 < artifact["size_in_bytes"] <= MAX_BUNDLE + 1024**2:
        raise ValueError("Invalid bundle archive size")
    archive = directory / "candidate.zip"
    with archive.open("xb") as stream:
        result = subprocess.run(["gh", "api", f"{repo}/actions/artifacts/{artifact['id']}/zip"],
                                stdout=stream, stderr=subprocess.PIPE)
    if result.returncode or archive.stat().st_size != artifact["size_in_bytes"]:
        raise ValueError("Download of the verified bundle archive failed")
    if artifact.get("digest") and artifact["digest"] != f"sha256:{ci.file_hash(archive)}":
        raise ValueError("Bundle archive digest mismatch")
    with ZipFile(archive) as zipped:
        if sorted(zipped.namelist()) != sorted([BUNDLE, ci.MANIFEST_NAME]):
            raise ValueError("Unexpected bundle archive files")
        if not 0 < zipped.getinfo(BUNDLE).file_size <= MAX_BUNDLE or zipped.getinfo(ci.MANIFEST_NAME).file_size > 64 * 1024:
            raise ValueError("Invalid bundle or manifest size")
        manifest = json.loads(zipped.read(ci.MANIFEST_NAME))
        expected = {
            "schema": 1, "repository": delivery.REPO, "workflow": ci.WORKFLOW,
            "artifact_kind": "unsigned_play_bundle", "pr_number": pr_number,
            "pr_head_sha": record["candidate_head_sha"], "tested_merge_sha": record["candidate_merge_sha"],
            "run_id": run_id, "run_attempt": attempt, "version": record["version_name"], "version_code": record["version_code"],
            "source_fingerprint": record["source_fingerprint"], "inputs_sha256": record["candidate_inputs_sha256"],
            "apk_sha256": record["candidate_unsigned_sha256"],
        }
        if any(manifest.get(key) != value for key, value in expected.items()):
            raise ValueError("Bundle provenance differs from the published APK build")
        with zipped.open(BUNDLE) as source, (directory / BUNDLE).open("xb") as dest:
            shutil.copyfileobj(source, dest)
    if ci.file_hash(directory / BUNDLE) != manifest["aab_sha256"]:
        raise ValueError("Bundle SHA-256 mismatch")


def sign_bundle(directory):
    values = ("PLAY_UPLOAD_KEYSTORE_BASE64", "PLAY_UPLOAD_KEY_ALIAS", "PLAY_UPLOAD_STORE_PASSWORD",
              "PLAY_UPLOAD_CERT_SHA256")
    missing = [name for name in values if not os.environ.get(name)]
    if missing:
        raise ValueError("Configure these Play signing settings: " + ", ".join(missing))
    expected = fingerprint(os.environ["PLAY_UPLOAD_CERT_SHA256"])
    with tempfile.TemporaryDirectory(prefix="petu-upload-key-") as tmp:
        keystore = Path(tmp) / "upload.jks"
        certificate = Path(tmp) / "upload.der"
        keystore.write_bytes(base64.b64decode("".join(os.environ[values[0]].split()), validate=True))
        keystore.chmod(0o600)
        alias = os.environ["PLAY_UPLOAD_KEY_ALIAS"]
        delivery.run("keytool", "-exportcert", "-keystore", keystore, "-alias", alias,
                     "-storepass:env", "PLAY_UPLOAD_STORE_PASSWORD", "-file", certificate)
        if ci.file_hash(certificate) != expected:
            raise ValueError("Keystore fingerprint differs from Play Console's upload key certificate")
        key_password = "PLAY_UPLOAD_KEY_PASSWORD" if os.environ.get("PLAY_UPLOAD_KEY_PASSWORD") else "PLAY_UPLOAD_STORE_PASSWORD"
        delivery.run("jarsigner", "-keystore", keystore, "-storepass:env", "PLAY_UPLOAD_STORE_PASSWORD",
                     "-keypass:env", key_password, "-signedjar", directory / SIGNED_BUNDLE,
                     directory / BUNDLE, alias)
    delivery.run("jarsigner", "-verify", directory / SIGNED_BUNDLE)


class PlayError(RuntimeError):
    def __init__(self, operation, status, detail=""):
        super().__init__(f"Google Play {operation} failed (HTTP {status})" + (f": {detail}" if detail else ""))
        self.status = status
        self.detail = detail


def play_error_detail(error, access_token):
    try:
        with error:
            response = json.loads(error.read(16 * 1024))
    except (ValueError, OSError):
        return ""
    detail = response.get("error") if isinstance(response, dict) else None
    message = detail.get("message") if isinstance(detail, dict) else None
    if not isinstance(message, str):
        return ""
    message = message.replace(access_token, "***")
    message = re.sub(r"(?i)\bBearer\s+[^\s,;]+", "Bearer ***", message)
    message = re.sub(r"https?://\S+", "[URL]", message)
    return " ".join(message.split())[:500]


class Play:
    def __init__(self, access_token):
        if not access_token:
            raise ValueError("Configure Google Play API authentication")
        self.access_token = access_token

    def request(self, method, path, operation, *, payload=None, upload=None, download=None):
        url = PLAY_HOST + ("/upload" if upload else "") + APP + path
        headers = {"Content-Type": "application/octet-stream" if upload else "application/json"}
        if upload:
            headers["Content-Length"] = str(upload.stat().st_size)
        with upload.open("rb") if upload else nullcontext() as file:
            data = file if upload else json.dumps(payload).encode() if payload is not None else None
            request = Request(url, data=data, headers=headers, method=method)
            request.add_unredirected_header("Authorization", f"Bearer {self.access_token}")
            try:
                with urlopen(request, timeout=150 if upload or download else 30) as response:
                    if download:
                        with download.open("xb") as stream:
                            shutil.copyfileobj(response, stream)
                        return None
                    return json.load(response)
            except HTTPError as error:
                raise PlayError(operation, error.code, play_error_detail(error, self.access_token)) from None
            except (URLError, TimeoutError):
                raise RuntimeError(f"Google Play {operation} timed out or failed to connect. Check Play Console before retrying.") from None


def prepare_edit(play, track, code):
    if track not in TEST_TRACKS:
        raise ValueError("Choose internal, alpha (closed testing), or beta (open testing)")
    # The release reader includes unpublished console drafts. An edit snapshot
    # also protects against concurrent Play Console writes while this job runs.
    edit_id = play.request("POST", "/edits", "open edit", payload={})["id"]
    releases_path = f"/tracks/{track}/releases"
    try:
        existing = play.request("GET", releases_path, f"read {track} release history")
    except PlayError as error:
        if error.status != 404:
            raise
        raise ValueError(
            f"Play returned HTTP 404 for {releases_path} on {delivery.PACKAGE}. "
            f"Check that {TEST_TRACKS[track]} is available in Play Console. The bundle upload has not started."
        ) from None
    if any(item["releaseLifecycleState"] != "RELEASE_LIFECYCLE_STATE_PUBLISHED" for item in existing.get("releases", [])):
        raise ValueError("This track already has an unpublished release. Review it in Play Console or choose another testing track.")
    edit = f"/edits/{quote(edit_id, safe='')}"
    current = play.request("GET", f"{edit}/tracks/{track}", f"read {track} testing track")
    track_id = current["track"]
    # The Edits API can identify Internal testing by its legacy name.
    if track_id != track and (track, track_id) != ("internal", "qa"):
        raise ValueError("Play returned an unexpected testing track")
    releases = current.get("releases", [])
    if any(release["status"] == "draft" for release in releases):
        raise ValueError("This track already has a draft. Review it in Play Console.")
    if any(str(code) in release.get("versionCodes", []) for release in releases):
        raise ValueError(f"Version code {code} is already on {TEST_TRACKS[track]}.")
    bundles = play.request("GET", f"{edit}/bundles", "read uploaded bundles").get("bundles", [])
    return {"path": edit, "track": track, "target": current,
            "reuse_bundle": any(int(bundle["versionCode"]) == code for bundle in bundles)}


def save_draft(play, plan, record, directory):
    tag, code = record["tag"], record["version_code"]
    edit = plan["path"]
    track_id = plan["target"]["track"]
    releases = plan["target"].get("releases", [])
    if plan["reuse_bundle"]:
        # Play binds a version code to one immutable bundle within a package.
        # Verify its actual APK against the selected release before changing tracks.
        download_apk(play, directory, record)
        ci.summary(f"Reusing verified Play version {code} for {tag}.")
    else:
        signed_bundle = directory / SIGNED_BUNDLE
        uploaded = play.request("POST", f"{edit}/bundles?uploadType=media", "upload bundle", upload=signed_bundle)
        if int(uploaded["versionCode"]) != code or uploaded["sha256"].lower() != ci.file_hash(signed_bundle):
            raise ValueError("Play received a bundle whose version or SHA-256 differs from the upload")
    draft = {"name": f"Petu {tag}", "versionCodes": [str(code)], "status": "draft"}
    saved = play.request("PUT", f"{edit}/tracks/{track_id}", "prepare testing draft",
                         payload={"track": track_id, "releases": [*releases, draft]})
    if saved.get("track") != track_id or any(item not in saved.get("releases", []) for item in [*releases, draft]):
        raise ValueError("Play did not confirm the new draft and existing releases. The edit was left uncommitted.")
    commit = f"{edit}:commit?changesInReviewBehavior=ERROR_IF_IN_REVIEW"
    try:
        play.request("POST", f"{commit}&changesNotSentForReview=true", "commit testing draft")
    except PlayError as error:
        # Play explicitly rejects this optional parameter for some apps.
        # Use the same draft edit and keep the active-review protection.
        if error.status != 400 or "the query parameter changesnotsentforreview must not be set" not in error.detail.lower():
            raise
        ci.summary("Play explicitly required omitting changesNotSentForReview for this draft.")
        play.request("POST", commit, "commit testing draft")
    ci.summary(f"Play Console saved {tag} ({code}) as a draft on {TEST_TRACKS[plan['track']]}.")


def download_apk(play, directory, record):
    expected = fingerprint(os.environ.get("PLAY_APP_SIGNING_CERT_SHA256", ""))
    code = record["version_code"]
    path = f"/generatedApks/{code}"
    for attempt in range(7):
        try:
            generated = play.request("GET", path, "list generated APKs").get("generatedApks", [])
        except PlayError as error:
            if error.status != 404:
                raise
            generated = []
        matching = [group["generatedUniversalApk"]["downloadId"] for group in generated
                    if fingerprint(group["certificateSha256Hash"]) == expected and group.get("generatedUniversalApk")]
        if len(matching) == 1:
            break
        if len(matching) > 1:
            raise ValueError("Play returned ambiguous universal APKs for the configured certificate")
        if attempt < 6:
            time.sleep(10)
    else:
        raise ValueError("The universal APK is unavailable for the configured certificate. Check the bundle's Downloads tab in Play Console.")
    output = directory / APK
    play.request("GET", f"{path}/downloads/{quote(matching[0], safe='')}:download?alt=media",
                 "download universal APK", download=output)
    info = delivery.apk_info(output)
    if any(info[key] != record[key] for key in ("package", "version_code", "version_name")):
        raise ValueError("Downloaded APK identity differs from the selected release")
    report = delivery.run(delivery.tools() / "apksigner", "verify", "--print-certs", output)
    certificates = re.findall(r"certificate SHA-256 digest: ([0-9a-fA-F]+)", report)
    if expected not in {value.lower() for value in certificates}:
        raise ValueError("Downloaded APK signature differs from the configured Play app-signing certificate")
    (directory / "SHA256SUMS").write_text(f"{ci.file_hash(output)}  {APK}\n")
    ci.summary("The verified Play-signed universal APK is available in this run's artifacts.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("step", choices=("select", "plan", "bundle", "sign", "upload", "download"))
    args = parser.parse_args()
    directory = ci.temp_file("petu-play-draft")
    if args.step == "select":
        directory.mkdir()
        tag, pr_number = select_release(os.environ["PLAY_RELEASE_TAG"], directory)
        ci.output("release_tag", tag)
        ci.output("pr_number", pr_number)
        return
    record = json.loads((directory / "signed-build.json").read_text())
    if args.step == "bundle":
        release_bundle(record, int(os.environ["PLAY_PR_NUMBER"]), directory)
    elif args.step == "sign":
        sign_bundle(directory)
    else:
        fingerprint(os.environ.get("PLAY_APP_SIGNING_CERT_SHA256", ""))
        play = Play(os.environ.get("PLAY_ACCESS_TOKEN"))
        plan_path = directory / "play-edit.json"
        if args.step == "plan":
            plan = prepare_edit(play, os.environ["PLAY_TEST_TRACK"], record["version_code"])
            plan_path.write_text(json.dumps(plan))
            ci.output("reuse_bundle", plan["reuse_bundle"])
        elif args.step == "upload":
            save_draft(play, json.loads(plan_path.read_text()), record, directory)
        else:
            download_apk(play, directory, record)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, RuntimeError, OSError, KeyError, BadZipFile) as error:
        # The signing helpers and HTTP wrapper withhold subprocess output and credentials.
        sys.exit(f"Play draft: {error}")
