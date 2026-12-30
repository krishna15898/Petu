"""GitHub boundary. Only publish() runs with PR write permission."""

import base64
import io
import json
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path

from inference import server
from reviewer import AGENTS, SECRET, merge, worker
from router import context, plan, revision

MARKER = "<!-- petu-review-v1 -->"
SHA = re.compile("[0-9a-f]{40}")


def api(path, method="GET", **payload):
    args = ["gh", "api", "repos/" + os.environ["GITHUB_REPOSITORY"] + "/" + path, "--method", method]
    if payload:
        args += ["--input", "-"]
    return json.loads(
        subprocess.check_output(args, input=json.dumps(payload).encode() if payload else None)
    )


def comments(number):
    for page in range(1, 11):
        rows = api(f"issues/{number}/comments?per_page=100&page={page}")
        for row in rows:
            if row["user"]["login"] == "github-actions[bot]" and row["body"].startswith(MARKER):
                return row
        if len(rows) < 100:
            return None
    raise ValueError("comment limit")


def fetch(number, base, head):
    # Credentials exist only for this fetch. No working tree, filters or submodules.
    auth = base64.b64encode(f"x-access-token:{os.environ['GH_TOKEN']}".encode()).decode()
    env = dict(
        os.environ,
        GIT_CONFIG_COUNT="1",
        GIT_CONFIG_KEY_0="http.https://github.com/.extraheader",
        GIT_CONFIG_VALUE_0="AUTHORIZATION: basic " + auth,
    )
    subprocess.run(
        [
            "git",
            "fetch",
            "--quiet",
            "--no-tags",
            "--no-recurse-submodules",
            "origin",
            base,
            f"refs/pull/{number}/head",
        ],
        env=env,
        check=True,
    )
    if revision(head) != head:
        raise ValueError("stale head")


def snapshot(number, agent):
    pr = api(f"pulls/{number}")
    if pr["state"] != "open" or (agent and agent not in AGENTS):
        raise ValueError("invalid request")
    base, head = pr["base"]["sha"], pr["head"]["sha"]
    fetch(number, base, head)
    result = plan(base, head, pr["draft"], agent)
    tasks = result["tasks"]
    count = min(3, max(1, len(tasks))) if not pr["draft"] else 1
    manifest = dict(
        risk=result["risk"],
        pr=number,
        head=head,
        base=base,
        draft=pr["draft"],
        agent=agent,
        workers=count,
        tasks=[[t["agent"], t["input"]["path"], list(t["input"]["added"])] for t in tasks],
        skipped=len(result["skipped"]),
        guards=len(result["guards"]),
        contracts=result["contracts"][:10],
        contract_count=len(result["contracts"]),
        private=len(result["alerts"]),
        source=revision("HEAD"),
    )
    return manifest, tasks


def prepare():
    manifest, _ = snapshot(int(os.environ["NUMBER"]), os.getenv("SPECIALIST", ""))
    Path("manifest.json").write_text(json.dumps(manifest))
    with open(os.environ["GITHUB_OUTPUT"], "a") as out:
        print("matrix=" + json.dumps(list(range(manifest["workers"]))), file=out)
        print("source=" + manifest["source"], file=out)


# Only these fixed phrases reach Markdown. Model prose may contain PR data.
SIGNALS = {
    "empty input": r"\bempty\b",
    "index bounds": r"\b(index|bounds?)\b",
    "null handling": r"\bnull\b",
    "rounding or precision": r"rounding|precision|truncate",
    "allocation totals": r"remainder|evenly|divisible",
    "date boundary": r"inclusive|date range|time zone",
    "state after restart": r"restart|process death|relaunch",
    "stale update": r"stale|out.of.order|late result",
    "cancellation": r"cancel",
    "concurrent updates": r"race condition|concurren",
    "migration compatibility": r"migration|upgrade",
    "restore behavior": r"restore|import archive",
    "duplicate delivery": r"duplicate|replay",
    "retry policy": r"retry|retries",
    "UI state restoration": r"recomposition|remember|state restoration",
    "missing regression coverage": r"missing test|regression test",
    "release provenance": r"provenance|signing|artifact",
}


def run(index):
    expected = json.loads(Path("manifest.json").read_text())
    manifest, tasks = snapshot(expected["pr"], expected["agent"])
    if manifest != expected:
        raise ValueError("PR changed")
    os.environ.pop("GH_TOKEN", None)
    selected = tasks[index :: manifest["workers"]]
    for t in selected:
        t["input"] = context(t["agent"], t["input"])
    if selected:
        with server("1.5") as url:
            report = worker(selected, url, "local", seconds=min(720, 900 // manifest["workers"]))
    else:
        report = dict(done=[], failed=[], findings=[])
    for f in report["findings"]:
        # Only coordinates and classifications leave the worker.
        if f["agent"] not in ("security", "privacy"):
            f["signal"] = next(
                (title for title, pattern in SIGNALS.items() if re.search(pattern, f["failure"], re.I)),
                None,
            )
        for field in ("failure", "fix", "evidence"):
            del f[field]
    Path("report.json").write_text(json.dumps(report))


def artifact(artifact_id, name):
    if type(artifact_id) != int:
        raise ValueError("invalid artifact")
    raw = subprocess.check_output(
        ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/actions/artifacts/{artifact_id}/zip"]
    )
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        if archive.namelist() != [name] or archive.getinfo(name).file_size > 1_000_000:
            raise ValueError("invalid report")
        return json.loads(archive.read(name))


def render(manifest, reports, run_id):
    tasks = manifest["tasks"]
    done = []
    for report in reports:
        allowed = set()
        for i in report["done"]:
            if type(i) != int or not 0 <= i < len(tasks) or i in done:
                raise ValueError("invalid task")
            done.append(i)
            agent, path, lines = tasks[i]
            if agent not in AGENTS:
                raise ValueError("invalid specialist")
            allowed.update((agent, path, int(line)) for line in lines)
        for f in report["findings"]:
            if (
                type(f["line"]) != int
                or (f["agent"], f["path"], f["line"]) not in allowed
                or f["severity"] not in ("high", "medium", "low")
                or type(f["confidence"]) != int
            ):
                raise ValueError("invalid location")
    findings = merge(reports)
    state = (
        "partial"
        if manifest["skipped"] or len(done) != len(tasks) or not tasks or manifest["agent"]
        else "complete"
    )
    mode = "draft" if manifest["draft"] else "ready"
    text = [
        MARKER,
        f"<!-- run={run_id} head={manifest['head']} base={manifest['base']} mode={mode} state={state} -->",
        "### Petu experimental review",
        f"**{mode.capitalize()} · {state}** · `{manifest['head'][:12]}` · {len(done)}/{len(tasks)} tasks reviewed · {len(findings)} potential findings",
        "Specialists run — " + (", ".join(sorted({tasks[i][0] for i in done})) or "none"),
        "This advisory review can miss defects. Verify the affected flows locally.",
    ]
    if len(done) < len(tasks):
        missing = sorted(
            {task[0] for i, task in enumerate(tasks) if i not in done and task[0] in AGENTS}
        )
        timeouts = sum(
            reason == "TimeoutError" for report in reports for _, reason in report.get("failed", [])
        )
        text.append(
            f"Incomplete tasks — {len(tasks) - len(done)} ({timeouts} timed out). Check manually — "
            + ", ".join(missing)
        )
    risk = manifest.get("risk")
    if risk in ("standard", "high", "low"):
        text.append(f"Change risk — {risk} (based on affected areas).")
    if manifest["skipped"]:
        text.append(f"Skipped areas — {int(manifest['skipped'])}. Run the local plan for details.")
    if manifest.get("contracts"):
        text.append(
            f"Static checks — {int(manifest['contract_count'])} nullable collection contracts to inspect (first 10 shown)."
        )
        for path, line, op in manifest["contracts"][:10]:
            if op not in ("first", "last", "single") or type(line) != int or line < 1:
                raise ValueError("invalid static finding")
            where = (
                f"`{path}:{line}`"
                if re.fullmatch("[a-zA-Z0-9._/ -]{1,240}", path) and not SECRET.search(path)
                else "private location"
            )
            text.append(
                f"- {where} — `{op}()` throws on an empty collection. Check whether this nullable function should call `{op}OrNull()`."
            )
    if manifest["guards"]:
        text.append("Review Android access or action pins locally with the guard command.")
    if manifest["private"]:
        text.append("Sensitive content requires private maintainer review.")
    for f in findings[:15]:
        agent = f["agent"]
        path = f["path"]
        private = (
            agent in ("security", "privacy")
            or SECRET.search(path)
            or not re.fullmatch("[a-zA-Z0-9._/ -]{1,240}", path)
        )
        location = "private review" if private else f"`{path}:{f['line']}`"
        signal = f.get("signal")
        label = f" · {signal}" if not private and signal in SIGNALS else ""
        text.append(f"- **{f['severity']} · {agent}{label}** {location} — " + AGENTS[agent]["check"])
    if len(findings) > 15:
        text.append("Showing the first 15 locations.")
    text.append(
        "Run `python3 tools/review/cli.py review` locally for detailed reasoning. No review changes merge permissions."
    )
    return "\n\n".join(text)


def publish():
    run = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())["workflow_run"]
    if (
        run["path"] != ".github/workflows/petu-review.yml"
        or run["event"] not in ("pull_request_target", "workflow_dispatch")
        or (
            run["event"] == "workflow_dispatch"
            and (
                run["head_repository"]["full_name"] != os.environ["GITHUB_REPOSITORY"]
                or run["head_branch"] != "main"
            )
        )
        or run["conclusion"] == "cancelled"
    ):
        return
    rid = int(run["id"])
    match = re.fullmatch(r"Petu review #([1-9][0-9]*)", run["display_title"])
    if not match:
        return
    number = int(match[1])
    rows = api(f"actions/runs/{rid}/artifacts?per_page=100")["artifacts"]
    files = {a["name"]: a["id"] for a in rows if 0 < a["size_in_bytes"] <= 1000000 and not a["expired"]}
    prefix = f"review-{run['run_attempt']}-"
    if prefix + "manifest" not in files:
        if api(f"pulls/{number}")["state"] == "closed":
            return
        raise ValueError("review planning failed, see producer")
    m = artifact(files[prefix + "manifest"], "manifest.json")
    if (
        m["pr"] != number
        or not SHA.fullmatch(m["head"])
        or not SHA.fullmatch(m["base"])
        or m["workers"] not in (1, 2, 3)
    ):
        raise ValueError("invalid manifest")
    reports = [
        artifact(files[prefix + str(i)], "report.json")
        for i in range(m["workers"])
        if prefix + str(i) in files
    ]
    body = render(m, reports, rid)
    previous = comments(number)
    if previous and (old := re.search("run=([0-9]+)", previous["body"])) and int(old[1]) > rid:
        return
    pr = api(f"pulls/{number}")
    if (
        pr["state"] != "open"
        or pr["head"]["sha"] != m["head"]
        or pr["base"]["sha"] != m["base"]
        or pr["draft"] != m["draft"]
    ):
        return
    if previous:
        api(f"issues/comments/{int(previous['id'])}", "PATCH", body=body)
    else:
        api(f"issues/{number}/comments", "POST", body=body)


if __name__ == "__main__":
    if sys.argv[1] == "worker":
        run(int(sys.argv[2]))
    elif sys.argv[1] == "prepare":
        prepare()
    elif sys.argv[1] == "publish":
        publish()
