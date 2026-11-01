#!/usr/bin/env python3
"""Post-merge signed Releases, with no unsigned Release staging."""
from __future__ import annotations

import argparse
import base64
import json
import os
from pathlib import Path
import subprocess
import tempfile

import ci_support as ci
import release_delivery as delivery


def main_source_guard():
    if (os.environ.get("GITHUB_REPOSITORY") != delivery.REPO
            or os.environ.get("GITHUB_EVENT_NAME") != "push"
            or os.environ.get("GITHUB_REF") != "refs/heads/main"
            or ci.run("git", "rev-parse", "HEAD") != os.environ.get("GITHUB_SHA")):
        raise ValueError("Automatic publication requires the exact verified main push")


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
    ci.plan()
    current = ci.load_plan()
    publish = bool(current["required"] and current["pr"])
    ci.output("publish", publish)
    if not publish:
        return
    ci.version()
    code = next_version_code(published_releases())
    # GITHUB_* variables cannot be changed through GITHUB_ENV. The build and
    # APK verifier both read this explicit task-owned version first.
    with open(os.environ["GITHUB_ENV"], "a") as output:
        output.write(f"PETU_VERSION_CODE={code}\n")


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
    apks = list(Path("app/build/outputs/apk/release").glob("*-unsigned.apk"))
    if len(apks) != 1:
        raise ValueError("Expected one unsigned release APK")
    unsigned = apks[0]
    expected = dict(package=delivery.PACKAGE, version_code=code, version_name=values["version"])
    if delivery.apk_info(unsigned) != expected:
        raise ValueError("Release APK package/version differs from the plan")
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
            verification_scope="GitHub Actions: APK build/R8 and packaged contracts; tests and lint run locally"), indent=2) + "\n")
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
        delivery.run("gh", "release", "create", tag, "--draft", "--target", sha,
                     "--title", f"Petu {tag}", "--notes-file", notes)
        release = delivery.require_release(tag)
        delivery.upload_assets(release, [signed, manifest, sums])
        release = delivery.require_release(tag)
        if (not release["draft"] or release["target_commitish"] != sha
                or {a["name"] for a in release["assets"]} != {signed.name, manifest.name, sums.name}):
            raise ValueError("Signed draft changed; refusing publication")
        with tempfile.TemporaryDirectory() as back:
            delivery.download_assets(release, back, [signed.name, manifest.name, sums.name])
            for path in (signed, manifest, sums):
                if delivery.digest(Path(back) / path.name) != delivery.digest(path):
                    raise ValueError("Signed asset readback mismatch; draft retained")
            delivery.certificate(Path(back) / signed.name)
        delivery.run("gh", "release", "edit", tag, "--draft=false", "--latest")
        published = delivery.require_release(tag)
        if published["draft"] or published["prerelease"]:
            raise ValueError("Release publication readback failed")
        print(published["html_url"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("plan", "publish"))
    args = parser.parse_args()
    {"plan": plan, "publish": publish}[args.command]()
