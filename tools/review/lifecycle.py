"""Read-only evidence, delivery and project reconciliation helpers."""

import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
from datetime import datetime, timezone
from pathlib import Path

from hosted import api, comments
from router import ROOT, git, revision, tree, working

sys.path.insert(0, str(ROOT / ".github/scripts"))
import candidate_delivery as candidate
import ci_support as ci
import release_delivery as delivery
import render_release_notes as notes
import resolve_release_version as versions

EVIDENCE = (
    ROOT / ".git" / "petu-verification.json"
    if (ROOT / ".git").is_dir()
    else Path(git("rev-parse", "--absolute-git-dir").decode().strip()) / "petu-verification.json"
)
STAGES = (
    "helpers",
    "dependencies",
    "compile",
    "tests",
    "release",
    "lint",
    "jni",
    "navigation",
    "alignment",
)
REPO = delivery.REPO


def fingerprint():
    head = revision("HEAD")
    files = working(tree(head))
    digest = hashlib.sha256()
    for name, (mode, value, size) in sorted(files.items()):
        if isinstance(value, Path):
            mode = b"100755" if value.stat().st_mode & 0o111 else b"100644"
            value = git("hash-object", "--no-filters", "--", name).strip()
        if mode == b"special":
            raise ValueError("special working-tree path")
        digest.update(mode + b" " + value + b"\0" + os.fsencode(name) + b"\0")
    return digest.hexdigest()


def evidence(stage):
    now = datetime.now(timezone.utc).isoformat()
    if stage == "start":
        data = dict(
            head=revision("HEAD"),
            source=fingerprint(),
            started=now,
            device="unverified",
            python=sys.version.split()[0],
            java=subprocess.check_output(
                ["java", "-version"], stderr=subprocess.STDOUT, text=True
            ).splitlines()[0],
            gradle=(ROOT / "gradle/wrapper/gradle-wrapper.properties")
            .read_text()
            .split("distributionUrl=")[1]
            .splitlines()[0],
            checks=dict.fromkeys(STAGES, "pending"),
        )
    else:
        data = json.loads(EVIDENCE.read_text())
        pending = next((s for s in STAGES if data["checks"][s] == "pending"), None)
        if stage == "failed":
            if pending:
                data["checks"][pending] = "failed"
        elif stage == "finish":
            if pending or not current(data):
                raise ValueError("verification incomplete or source changed")
            data["finished"] = now
        elif stage == pending:
            data["checks"][stage] = "passed"
        else:
            raise ValueError("verification order")
    temp = EVIDENCE.with_suffix(".tmp")
    temp.write_text(json.dumps(data, indent=2))
    temp.replace(EVIDENCE)


def current(data):
    return (
        data.get("head") == revision("HEAD")
        and data.get("source") == fingerprint()
        and all(data["checks"].get(s) == "passed" for s in STAGES)
    )


def record_device(status):
    data = json.loads(EVIDENCE.read_text())
    if not data.get("finished") or not current(data):
        raise ValueError("local gate missing or stale")
    data["device"] = status
    EVIDENCE.write_text(json.dumps(data, indent=2))


def verification():
    if not EVIDENCE.exists():
        return "unavailable"
    data = json.loads(EVIDENCE.read_text())
    if not data.get("finished") or not current(data):
        return "stale or incomplete"
    return f"Local gate passed on {data['head']} at {data['finished']}. Device checks — {data['device']} (maintainer attestation)."


def readiness(number):
    os.environ["GITHUB_REPOSITORY"] = REPO
    pr = api(f"pulls/{number}")
    base, head = pr["base"]["sha"], pr["head"]["sha"]
    comment = (comments(number) or {}).get("body", "")
    body = pr["body"] or ""
    current_comment = f"head={head} base={base} mode=ready" in comment
    findings = re.search(r"(\d+) potential findings", comment) if current_comment else None
    result = dict(
        release_skip=any(label["name"] == "release:skip" for label in pr.get("labels", [])),
        head=head,
        base=base,
        draft=pr["draft"],
        state=pr["state"],
        release_bump=candidate.release_bump(pr),
        notes_present=bool(notes.clean_markdown(notes.section(body, "Release notes"))),
        review_complete=f"head={head} base={base} mode=ready state=complete" in comment,
        potential_findings=int(findings[1]) if findings else "unavailable",
        local_evidence=verification()
        if head == revision("HEAD") and not git("status", "--porcelain")
        else "unavailable for this checkout",
        device_attestation_present=bool(notes.clean_markdown(notes.section(body, "Device checks"))),
        candidate="unverified",
        threads="unverified",
    )
    try:
        query = """query($pr:Int!){repository(owner:"krishna15898",name:"Petu"){pullRequest(number:$pr){reviewThreads(first:100){nodes{isResolved} pageInfo{hasNextPage}}}}}"""
        threads = json.loads(git_api_query(query, number))["data"]["repository"]["pullRequest"][
            "reviewThreads"
        ]
        if not threads["pageInfo"]["hasNextPage"]:
            result["threads"] = sum(not row["isResolved"] for row in threads["nodes"])
    except (subprocess.CalledProcessError, KeyError, TypeError):
        pass
    if pr["state"] != "open" or pr["base"]["ref"] != "main" or not pr.get("mergeable") or pr["draft"]:
        return result
    try:
        merge = pr["merge_commit_sha"]
        if not merge or not ci.SHA.fullmatch(merge):
            raise ValueError()
        fetch = ["git"]
        if os.getenv("GITHUB_ACTIONS"):
            fetch += ["-c", "credential.helper=", "-c", "credential.helper=!gh auth git-credential"]
        subprocess.run(
            fetch
            + [
                "fetch",
                "--no-tags",
                "--no-recurse-submodules",
                "origin",
                f"refs/pull/{number}/merge",
            ],
            check=True,
        )
        if (
            revision("FETCH_HEAD") != merge
            or revision(merge + "^1") != base
            or revision(merge + "^2") != head
        ):
            raise ValueError("merge changed")
        with tempfile.TemporaryDirectory() as temp:
            os.environ["RUNNER_TEMP"] = temp
            selected = candidate.select(pr, ci.source_fingerprint(merge), ci.input_fingerprint())
            tags = versions.release_tags()
            if (
                tags
                and versions.bump(tags[0][0], result["release_bump"]).name()
                != selected["manifest"]["version"]
            ):
                raise ValueError("stale release version")
            run = selected["producer"]
            artifact = api(f"actions/artifacts/{selected['artifact_id']}")
            jobs = api(f"actions/runs/{run['id']}/attempts/{run['run_attempt']}/jobs")["jobs"]
            expiry = datetime.fromisoformat(artifact["expires_at"])
            if (
                artifact["expired"]
                or expiry <= datetime.now(timezone.utc)
                or not any(j["name"] == "verify-pr" and j["conclusion"] == "success" for j in jobs)
            ):
                raise ValueError()
            latest = api(f"pulls/{number}")
            if (
                latest["head"]["sha"] != head
                or latest["base"]["sha"] != base
                or latest["state"] != "open"
                or latest["draft"]
                or candidate.release_bump(latest) != result["release_bump"]
            ):
                raise ValueError()
            result.update(
                candidate="verified",
                producer=run["id"],
                version=selected["manifest"]["version"],
                expires=expiry.isoformat(),
            )
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError):
        result["candidate"] = "unavailable, changed or invalid, verify or refresh before merging"
    return result


def git_api_query(query, number):
    return subprocess.check_output(
        ["gh", "api", "graphql", "-f", "query=" + query, "-F", f"pr={number}"]
    )


def release(tag):
    if not delivery.TAG.fullmatch(tag):
        raise ValueError("invalid tag")
    os.environ["GITHUB_REPOSITORY"] = REPO
    row = api("releases/tags/" + tag)
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp)
        delivery.download_assets(row, path, [delivery.SIGNED, "signed-build.json", "SHA256SUMS"])
        apk = path / delivery.SIGNED
        manifest = path / "signed-build.json"
        m = json.loads(manifest.read_text())
        expected = "".join(f"{delivery.digest(p)}  {p.name}\n" for p in (apk, manifest))
        if (
            row["draft"]
            or m["tag"] != tag
            or m["source_sha"] != revision("refs/tags/" + tag)
            or m["certificate_sha256"] != delivery.CERT
            or m["signed_sha256"] != delivery.digest(apk)
            or m["source_fingerprint"] != ci.source_fingerprint(m["source_sha"])
            or (path / "SHA256SUMS").read_text() != expected
        ):
            raise ValueError("release mismatch")
        delivery.certificate(apk)
        return dict(
            tag=tag,
            github="verified",
            play="unverified",
            physical_devices="unverified",
            provider_approval="unverified",
            owner_approval="unverified",
        )


def reconcile(rows):
    result = []
    for row in rows:
        number = row.get("pr")
        if not number:
            if not row.get("complete"):
                result.append(dict(id=row["id"], action="external evidence required"))
            continue
        if type(number) != int or number < 1:
            raise ValueError("invalid PR number")
        pr = api(f"pulls/{number}")
        if pr.get("merged_at") and not row.get("complete"):
            result.append(dict(id=row["id"], action="review merged PR evidence"))
        if row.get("head") != pr["head"]["sha"]:
            result.append(dict(id=row["id"], action="refresh source evidence"))
    return result


def sbom(inventory):
    notices = (ROOT / "app/src/main/assets/legal/third_party_notices.txt").read_text().splitlines()
    components = []
    for row in sorted(set(inventory.splitlines())):
        if not row:
            continue
        group, name, version, digest = row.split("\t")
        if not delivery.HASH.fullmatch(digest):
            raise ValueError("invalid artifact checksum")
        components.append(
            dict(
                type="library",
                group=group,
                name=name,
                version=version,
                hashes=[{"alg": "SHA-256", "content": digest}],
                properties=[
                    {
                        "name": "petu:notice",
                        "value": "listed" if f"{group}:{name}:{version}" in notices else "review",
                    }
                ],
            )
        )
    if not components:
        raise ValueError("empty inventory")
    return dict(bomFormat="CycloneDX", specVersion="1.5", version=1, components=components)
