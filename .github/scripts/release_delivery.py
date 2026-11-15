#!/usr/bin/env python3
"""Local-build provenance and signing-only Release delivery. Never builds on Actions."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import mimetypes
import os
from pathlib import Path
import re
import subprocess
import tempfile
from urllib.parse import quote
import urllib.request
import urllib.error
import zipfile
import xml.etree.ElementTree as ET

import ci_support as ci
from summarize_tests import summarize

REPO = "krishna15898/Petu"
CERT = "962e299f24ba64d168a7c9176050c6a62c9315f757b30343c4f2b0121d05dd20"
PACKAGE = "com.mrperfectlyfine.petu"
TAG = re.compile(r"^v\d+\.\d+\.\d+(?:-rc\.\d+\.\d+)?$")
HASH = re.compile(r"^[a-f0-9]{64}$")
UNSIGNED = "petu-release-unsigned.apk"
SIGNED = "petu-release.apk"
MANIFEST = "local-build.json"
UNIT_REPORTS = "local-unit-reports.zip"
SIGNING_ENVIRONMENT = "production-apk-signing"
OWNER_ID = 38860507


def staging_tag(tag):
    if not TAG.fullmatch(tag):
        raise ValueError("Invalid final release tag")
    return "petu-staging-" + tag


def final_assets_guard(release):
    names = [a["name"] for a in release["assets"]]
    if len(names) != len(set(names)) or set(names) != {SIGNED, "signed-build.json", "SHA256SUMS", MANIFEST, UNIT_REPORTS}:
        raise ValueError("Final Release must contain one signed APK and exact verification files; unsigned staging stays private")


def find_release(tag):
    # The tag endpoint omits unpublished drafts. List authenticated releases so
    # partial/empty drafts cannot be mistaken for absence or duplicated.
    matches = []
    page = 1
    while True:
        releases = api(f"repos/{REPO}/releases?per_page=100&page={page}")
        matches += [r for r in releases if r["tag_name"] == tag]
        if len(releases) < 100:
            break
        page += 1
    if len(matches) > 1:
        raise ValueError("Ambiguous duplicate release drafts; preserve them and choose a new tag")
    return matches[0] if matches else None


def require_release(tag):
    release = find_release(tag)
    if release is None:
        raise ValueError("Required Release does not exist")
    return release


def require_absent_release(tag):
    if find_release(tag) is not None:
        raise ValueError("Release already exists, including a private draft")


def create_draft(tag, m, notes):
    require_absent_release(tag)
    name = (f"UNSIGNED STAGING — DO NOT INSTALL — {m['tag']}"
            if tag == staging_tag(m["tag"]) else f"Petu {tag} (local verification)")
    body = dict(tag_name=tag, target_commitish=m["source_sha"], name=name,
                body=notes, draft=True, prerelease=m["prerelease"])
    result = subprocess.run(["gh", "api", "--method", "POST", f"repos/{REPO}/releases", "--input", "-"],
                            input=json.dumps(body), text=True, capture_output=True)
    if result.returncode:
        raise RuntimeError("Release creation failed; inspect authenticated draft listing before continuing")
    release = json.loads(result.stdout)
    if not release["draft"] or release["target_commitish"] != m["source_sha"] or release["tag_name"] != tag:
        raise ValueError("Created draft metadata mismatch")
    return release


def upload_host_guard():
    # Probe the required official upload host through inherited proxy/TLS policy
    # before creating any draft. Never route around a blocked CONNECT.
    request = urllib.request.Request("https://uploads.github.com", method="HEAD")
    try:
        with urllib.request.urlopen(request, timeout=15):
            pass
    except urllib.error.HTTPError as error:
        if error.code not in (404, 405):
            raise ValueError("Official upload host denied the probe; no draft created") from None
    except Exception:
        raise ValueError("Official uploads.github.com host is blocked/unavailable through configured proxy/TLS; no draft created") from None


def upload_assets(release, paths):
    existing = {a["name"] for a in release["assets"]}
    for path in map(Path, paths):
        if path.name in existing:
            raise ValueError("Asset already exists; nothing is overwritten")
        endpoint = f"https://uploads.github.com/repos/{REPO}/releases/{release['id']}/assets?name={quote(path.name, safe='')}"
        content_type = mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        asset = json.loads(run("gh", "api", "--method", "POST", endpoint,
                               "--header", "Content-Type: " + content_type, "--input", path))
        if asset["name"] != path.name or asset["size"] != path.stat().st_size:
            raise ValueError("Uploaded asset metadata mismatch")
        if asset.get("digest") and asset["digest"] != "sha256:" + digest(path):
            raise ValueError("Uploaded asset digest mismatch")
        existing.add(path.name)


def download_assets(release, directory, names):
    assets = {a["name"]: a for a in release["assets"]}
    for name in names:
        if name not in assets or Path(name).name != name:
            raise ValueError("Required asset absent or unsafe filename")
        destination = Path(directory) / name
        with destination.open("xb") as out:
            result = subprocess.run(["gh", "api", f"repos/{REPO}/releases/assets/{assets[name]['id']}",
                                     "--header", "Accept: application/octet-stream"], stdout=out, stderr=subprocess.PIPE)
        if result.returncode or destination.stat().st_size != assets[name]["size"]:
            raise ValueError("Asset download failed or byte count mismatch")


def run(*args, **kwargs):
    # Do not echo commands, URLs or build input values.
    result = subprocess.run(list(map(str, args)), text=True, capture_output=True, **kwargs)
    if result.returncode:
        raise RuntimeError(f"{Path(str(args[0])).name} failed (exit {result.returncode}); sensitive command/output withheld")
    return result.stdout.strip()


def api(endpoint):
    return json.loads(run("gh", "api", endpoint))


def signing_policy(branch=None):
    """Fail before the secret-bearing job if owner approval is not configured."""
    if branch is None:
        ref = os.environ.get("GITHUB_REF", "")
        if not ref.startswith("refs/heads/"):
            raise ValueError("Signing requires an explicitly allowed branch ref")
        branch = ref[len("refs/heads/"):]
    environment = api(f"repos/{REPO}/environments/{SIGNING_ENVIRONMENT}")
    rules = [r for r in environment.get("protection_rules", []) if r.get("type") == "required_reviewers"]
    reviewers = [r.get("reviewer", {}).get("id") for rule in rules for r in rule.get("reviewers", [])]
    if reviewers != [OWNER_ID] or environment.get("can_admins_bypass") is not False:
        raise ValueError("Signing environment must require the repository owner's approval without admin bypass")
    policy = environment.get("deployment_branch_policy") or {}
    if policy.get("protected_branches") is not False or policy.get("custom_branch_policies") is not True:
        raise ValueError("Signing environment must allow only explicitly selected branches")
    policies = api(f"repos/{REPO}/environments/{SIGNING_ENVIRONMENT}/deployment-branch-policies?per_page=100")["branch_policies"]
    if any(any(c in p.get("name", "") for c in "*?[") for p in policies) or not any(
            p.get("name") == branch and p.get("type") == "branch" for p in policies):
        raise ValueError("Dispatch branch is not explicitly allowed by the protected signing environment")


def digest(path):
    with Path(path).open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def tools():
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"]
    return Path(sdk) / "build-tools/36.0.0"


def apk_info(path):
    text = run(tools() / "aapt2", "dump", "badging", path)
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", text)
    if not match:
        raise ValueError("Cannot read APK package/version")
    return dict(package=match[1], version_code=int(match[2]), version_name=match[3])


def certificate(path):
    text = run(tools() / "apksigner", "verify", "--print-certs", path)
    certs = re.findall(r"certificate SHA-256 digest: ([a-f0-9]{64})", text)
    if certs != [CERT]:
        raise ValueError("APK must have the existing single production signing certificate")
    return certs[0]


def validate_manifest(m):
    if m.get("schema") != 1 or m.get("repository") != REPO:
        raise ValueError("Unknown release manifest/repository")
    if not ci.SHA.fullmatch(m.get("source_sha", "")) or not TAG.fullmatch(m.get("tag", "")):
        raise ValueError("Invalid exact source or tag")
    pre = "-rc." in m["tag"]
    if m.get("prerelease") is not pre or m.get("version_name") != m["tag"][1:]:
        raise ValueError("Prerelease and version must match the tag")
    if m.get("package") != PACKAGE or m.get("certificate_sha256") != CERT:
        raise ValueError("Package/signing identity changed")
    if type(m.get("version_code")) is not int or not 706 < m["version_code"] < 2100000000:
        raise ValueError("Version code must exceed published production 706")
    baseline = m.get("baseline", {})
    if m["version_code"] <= baseline.get("version_code", 0) or baseline.get("certificate_sha256") != CERT:
        raise ValueError("Non-monotonic version or incompatible baseline")
    for value in (m.get("source_fingerprint"), m.get("unsigned_sha256"),
                  m.get("build_inputs_sha256"), m.get("unit_reports_sha256"), m.get("baseline", {}).get("apk_sha256")):
        if not HASH.fullmatch(value or ""):
            raise ValueError("Invalid provenance checksum")
    checks = m.get("verification", {})
    if checks.get("scope") != "local" or any(checks.get(k) != "passed" for k in
            ("preflight", "units", "helpers", "lint", "debug", "android_test_sources", "release", "jni", "routes", "versions")):
        raise ValueError("Complete local verification is required")
    totals = checks.get("unit_totals", {})
    if totals.get("tests", 0) < 622 or any(totals.get(k) != 0 for k in ("failures", "errors", "skipped")):
        raise ValueError("Retained unit coverage did not pass")
    if not m.get("baked_inputs_present"):
        raise ValueError("Required owner build inputs absent")


def source_guard(m, trusted_root=None):
    if run("git", "rev-parse", "HEAD") != m["source_sha"] or ci.source_fingerprint() != m["source_fingerprint"]:
        raise ValueError("Build provenance does not match checked out exact source")
    main = api(f"repos/{REPO}/git/ref/heads/main")["object"]["sha"]
    run("git", "fetch", "origin", main, cwd=trusted_root)
    if trusted_root:
        run("git", "fetch", "origin", m["source_sha"], cwd=trusted_root)
    merged = subprocess.run(["git", "merge-base", "--is-ancestor", m["source_sha"], main], cwd=trusted_root).returncode == 0
    if not merged and not m["prerelease"]:
        raise ValueError("Unmerged source may only be published as a labelled prerelease")


def unit_reports_guard(path, m):
    if digest(path) != m["unit_reports_sha256"]:
        raise ValueError("Local unit evidence checksum mismatch")
    owners = {":" + ":".join(p.parents[2].relative_to(Path.cwd()).parts)
              for p in Path.cwd().glob("**/src/test/java") if any(p.rglob("*.kt"))}
    owners.add(":build-logic")
    totals = dict(tests=0, failures=0, errors=0, skipped=0); found = set()
    with zipfile.ZipFile(path) as z:
        if len(set(z.namelist())) != len(z.namelist()):
            raise ValueError("Duplicate unit evidence entries")
        for info in z.infolist():
            parts = Path(info.filename).parts
            if info.file_size > 2 * 1024 * 1024 or not parts or ".." in parts or Path(info.filename).is_absolute():
                raise ValueError("Invalid unit evidence entry")
            if "build" not in parts or not parts[-1].startswith("TEST-") or not parts[-1].endswith(".xml"):
                raise ValueError("Unexpected unit evidence file")
            module = ":" + ":".join(parts[:parts.index("build")])
            if module not in owners:
                raise ValueError("Unretained module in unit evidence")
            found.add(module)
            suite = ET.fromstring(z.read(info))
            for key in totals:
                totals[key] += int(suite.attrib[key])
    if found != owners or totals != m["verification"]["unit_totals"]:
        raise ValueError("Unit evidence does not match retained modules/totals")


def baseline_guard(m, directory):
    # Verify published baseline bytes and certificate again on the signing host.
    b = m["baseline"]
    release = api(f"repos/{REPO}/releases/tags/{b['tag']}")
    if release["draft"] or release["prerelease"]:
        raise ValueError("Baseline must be a published production release")
    assets = [a for a in release["assets"] if a["name"] == SIGNED]
    if len(assets) != 1:
        raise ValueError("Ambiguous baseline APK")
    run("gh", "release", "download", b["tag"], "--repo", REPO, "--pattern", SIGNED, "--dir", directory)
    apk = Path(directory) / SIGNED
    if digest(apk) != b["apk_sha256"] or certificate(apk) != b["certificate_sha256"]:
        raise ValueError("Published baseline checksum/certificate mismatch")
    if apk_info(apk)["version_code"] != b["version_code"]:
        raise ValueError("Published baseline version changed")
    latest = api(f"repos/{REPO}/releases/latest")
    if latest["tag_name"] != b["tag"]:
        raise ValueError("Production advanced; rebuild against the current baseline")
    # Current direct-release prereleases carry a signed manifest; reserve codes
    # above every already-published delivery, not only above stable main.
    for release in api(f"repos/{REPO}/releases?per_page=100"):
        if release["draft"] or release["tag_name"] == m["tag"]:
            continue
        if any(a["name"] == "signed-build.json" for a in release["assets"]):
            with tempfile.TemporaryDirectory() as d:
                run("gh", "release", "download", release["tag_name"], "--repo", REPO,
                    "--pattern", "signed-build.json", "--dir", d)
                previous = json.loads((Path(d) / "signed-build.json").read_text())
                if m["version_code"] <= previous["version_code"]:
                    raise ValueError("Version code already published by a direct delivery")


def seal(args):
    root = Path.cwd()
    out = Path(args.directory).resolve()
    if run("git", "status", "--porcelain", "--untracked-files=all"):
        raise ValueError("Source must be clean before sealing")
    info = apk_info(out / UNSIGNED)
    units = summarize(root)
    # Modules without test sources have no XML. Every retained test-owning module
    # must report; retired reports cannot inflate the result.
    owners = {":" + ":".join(p.parents[2].relative_to(root).parts)
              for p in root.glob("**/src/test/java") if any(p.rglob("*.kt"))}
    owners.add(":build-logic")
    if not owners.issubset(units) or any(k in units for k in (":feature:notes", ":feature:todo")):
        raise ValueError("Missing retained-module reports or stale retired reports")
    totals = {k: sum(v[k] for v in units.values()) for k in ("tests", "failures", "errors", "skipped")}
    baseline = Path(args.baseline_apk)
    m = dict(schema=1, repository=REPO, source_sha=run("git", "rev-parse", "HEAD"),
             source_fingerprint=ci.source_fingerprint(), tag=args.tag, prerelease="-rc." in args.tag,
             **info, certificate_sha256=CERT, unsigned_sha256=digest(out / UNSIGNED),
             build_inputs_sha256=digest(root / "local.properties"),
             unit_reports_sha256=digest(out / "local-unit-reports.zip"),
             baseline=dict(tag=args.baseline_tag, apk_sha256=digest(baseline),
                           certificate_sha256=certificate(baseline), version_code=apk_info(baseline)["version_code"]),
             baked_inputs_present=all(re.search(rf"(?m)^{n}=\S+", (root / "local.properties").read_text()) for n in ci.INPUT_NAMES),
             verification=dict(scope="local", unit_totals=totals, **dict.fromkeys(
                 ["preflight", "units", "helpers", "lint", "debug", "android_test_sources", "release", "jni", "routes", "versions"], "passed")))
    if m["version_name"] != args.tag[1:]:
        raise ValueError("APK version/tag mismatch")
    validate_manifest(m)
    unit_reports_guard(out / UNIT_REPORTS, m)
    (out / MANIFEST).write_text(json.dumps(m, indent=2) + "\n")
    print("Sealed exact local build", m["source_sha"], "manifest SHA256", digest(out / MANIFEST))


def draft(args):
    directory = Path(args.directory).resolve()
    m = json.loads((directory / MANIFEST).read_text()); validate_manifest(m); source_guard(m)
    if digest(directory / UNSIGNED) != m["unsigned_sha256"]:
        raise ValueError("Unsigned APK changed")
    unit_reports_guard(directory / UNIT_REPORTS, m)
    # Authenticated draft-aware listing must establish absence, not a tag 404.
    stage = staging_tag(m["tag"])
    require_absent_release(m["tag"]); require_absent_release(stage)
    upload_host_guard()
    release = create_draft(stage, m, Path(args.notes_file).read_text())
    upload_assets(release, [directory / UNSIGNED, directory / MANIFEST, directory / UNIT_REPORTS])
    release = require_release(stage)
    if not release["draft"] or release["target_commitish"] != m["source_sha"]:
        raise ValueError("Draft source readback failed")
    with tempfile.TemporaryDirectory() as d:
        download_assets(release, d, [MANIFEST, UNSIGNED, UNIT_REPORTS])
        if digest(Path(d) / MANIFEST) != digest(directory / MANIFEST) or digest(Path(d) / UNSIGNED) != m["unsigned_sha256"] or digest(Path(d) / UNIT_REPORTS) != m["unit_reports_sha256"]:
            raise ValueError("Draft asset readback mismatch")
    print("Verified private staging draft", stage, "final tag", m["tag"], "manifest SHA256", digest(directory / MANIFEST))


def sign(args):
    local = args.command == "publish-local"
    if not local and (os.environ.get("GITHUB_REPOSITORY") != REPO or os.environ.get("GITHUB_EVENT_NAME") != "workflow_dispatch"):
        raise ValueError("Signing is manual and restricted to the owner repository")
    trusted_root = None
    # This ref is a literal reviewed workflow pin, never a dispatch input. Candidate
    # files are read as evidence only; no helper/verifier is executed from them.
    if not local and args.trusted_signer_sha:
        trusted_root = Path(__file__).resolve().parents[2]
        if not ci.SHA.fullmatch(args.trusted_signer_sha) or run("git", "rev-parse", "HEAD", cwd=trusted_root) != args.trusted_signer_sha:
            raise ValueError("Signer code differs from the reviewed immutable pin")
        if os.environ.get("GITHUB_ACTOR") != REPO.split('/')[0] or os.environ.get("GITHUB_TRIGGERING_ACTOR") != REPO.split('/')[0]:
            raise ValueError("Pinned signing requires an owner-initiated dispatch")
        if not args.candidate_directory:
            raise ValueError("Separate candidate checkout is required")
        candidate = Path(args.candidate_directory).resolve()
        if candidate == trusted_root or trusted_root in candidate.parents or candidate in trusted_root.parents:
            raise ValueError("Candidate and trusted signer checkouts must be separate")
        os.chdir(candidate)
    elif not local:
        signing_policy()
    if not TAG.fullmatch(args.tag) or not HASH.fullmatch(args.manifest_sha) or not ci.SHA.fullmatch(args.source):
        raise ValueError("Invalid signing inputs")
    stage = staging_tag(args.tag)
    release = require_release(stage)
    if not release["draft"] or release["target_commitish"] != args.source:
        raise ValueError("Signing requires the exact source draft Release")
    names = {a["name"] for a in release["assets"]}
    if names != {UNSIGNED, MANIFEST, UNIT_REPORTS}:
        raise ValueError("Unexpected or already signed draft assets; nothing is overwritten")
    require_absent_release(args.tag)
    with tempfile.TemporaryDirectory() as d:
        directory = Path(d)
        download_assets(release, d, [UNSIGNED, MANIFEST, UNIT_REPORTS])
        if digest(directory / MANIFEST) != args.manifest_sha:
            raise ValueError("Unapproved manifest checksum")
        m = json.loads((directory / MANIFEST).read_text()); validate_manifest(m)
        if m["tag"] != args.tag or m["source_sha"] != args.source:
            raise ValueError("Manifest differs from dispatch inputs")
        source_guard(m, trusted_root)
        unit_reports_guard(directory / UNIT_REPORTS, m)
        unsigned = directory / UNSIGNED
        if digest(unsigned) != m["unsigned_sha256"] or apk_info(unsigned) != {k: m[k] for k in ("package", "version_code", "version_name")}:
            raise ValueError("APK checksum/package/version mismatch")
        if subprocess.run([str(tools() / "apksigner"), "verify", str(unsigned)], stdout=subprocess.DEVNULL,
                          stderr=subprocess.DEVNULL).returncode == 0:
            raise ValueError("Input is signed; refusing re-signing")
        verifier = Path(__file__).resolve().with_name("verify_litertlm_apk.py")
        run("python3", verifier, unsigned)
        baseline_dir = directory / "baseline"; baseline_dir.mkdir()
        baseline_guard(m, baseline_dir)
        keystore = directory / "signing.keystore"
        # Common base64 CLI output has wrapped lines. Ignore only whitespace;
        # malformed base64 must still fail, and the private file starts at 0600.
        encoded = "".join(os.environ["KEYSTORE_BASE64"].split())
        with keystore.open("xb") as key_file:
            os.chmod(keystore, 0o600)
            key_file.write(base64.b64decode(encoded, validate=True))
        aligned = directory / "aligned.apk"; signed = directory / SIGNED
        run(tools() / "zipalign", "-f", "-P", "16", "4", unsigned, aligned)
        run(tools() / "apksigner", "sign", "--ks", keystore, "--ks-key-alias", os.environ["RELEASE_KEY_ALIAS"],
            "--ks-pass", "env:RELEASE_STORE_PASSWORD", "--key-pass", "env:RELEASE_KEY_PASSWORD", "--out", signed, aligned)
        certificate(signed)
        run(tools() / "zipalign", "-c", "-P", "16", "4", signed)
        if apk_info(signed) != apk_info(unsigned):
            raise ValueError("Signed APK identity/version changed")
        run("python3", verifier, signed)
        m.update(signed_sha256=digest(signed),
                 signing_scope="local build/tests/signing" if local else "GitHub Actions signing only; local app build/tests",
                 signing_run_id=None if local else os.environ["GITHUB_RUN_ID"])
        m["staging_tag"] = stage
        if trusted_root:
            m["signer_source_sha"] = args.trusted_signer_sha
        signed_manifest = directory / "signed-build.json"; signed_manifest.write_text(json.dumps(m, indent=2) + "\n")
        sums = directory / "SHA256SUMS"; sums.write_text(f"{digest(signed)}  {SIGNED}\n{digest(signed_manifest)}  signed-build.json\n")
        final = create_draft(args.tag, m, release.get("body") or "Locally verified signed APK; exact provenance is attached.\n")
        upload_assets(final, [signed, signed_manifest, sums, directory / MANIFEST, directory / UNIT_REPORTS])
        final = require_release(args.tag); final_assets_guard(final)
        with tempfile.TemporaryDirectory() as back:
            download_assets(final, back, [SIGNED, "signed-build.json", "SHA256SUMS", MANIFEST, UNIT_REPORTS])
            for f in (signed, signed_manifest, sums, directory / MANIFEST, directory / UNIT_REPORTS):
                if digest(Path(back) / f.name) != digest(f):
                    raise ValueError("Signed asset readback mismatch; draft retained")
            certificate(Path(back) / SIGNED)
        # Revalidate mutable remote state immediately before visibility changes.
        source_guard(m, trusted_root)
        current = require_release(args.tag)
        if not current["draft"] or current["target_commitish"] != args.source:
            raise ValueError("Draft changed while signing; refusing publication")
        final_assets_guard(current)
        run("gh", "api", "--method", "PATCH", f"repos/{REPO}/releases/{current['id']}",
            "-F", "draft=false", "-F", f"prerelease={str(m['prerelease']).lower()}",
            "-f", f"make_latest={str(not m['prerelease']).lower()}")
        published = require_release(args.tag)
        if published["draft"] or published["prerelease"] != m["prerelease"]:
            raise ValueError("Publication readback failed")
        print(published["html_url"])
        print("Production certificate verified; APK SHA256", m["signed_sha256"])


def main():
    p = argparse.ArgumentParser(); commands = p.add_subparsers(dest="command", required=True)
    s = commands.add_parser("seal"); s.add_argument("--directory", required=True); s.add_argument("--tag", required=True)
    s.add_argument("--baseline-apk", required=True); s.add_argument("--baseline-tag", required=True)
    d = commands.add_parser("draft"); d.add_argument("--directory", required=True); d.add_argument("--notes-file", required=True)
    policy = commands.add_parser("check-signing-policy"); policy.add_argument("--branch")
    for name in ("sign", "publish-local"):
        s = commands.add_parser(name); s.add_argument("--tag", required=True); s.add_argument("--manifest-sha", required=True); s.add_argument("--source", required=True)
        s.add_argument("--trusted-signer-sha"); s.add_argument("--candidate-directory")
    a = p.parse_args()
    if a.command == "check-signing-policy":
        signing_policy(a.branch)
        print("Owner-protected signing environment verified")
    else:
        {"seal": seal, "draft": draft, "sign": sign, "publish-local": sign}[a.command](a)


if __name__ == "__main__":
    main()
