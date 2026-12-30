#!/usr/bin/env python3
"""Petu local review and release evidence CLI."""

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path

import lifecycle as life
from inference import server
from reviewer import AGENTS, benchmark, merge, worker
from router import ROOT, context, git, plan, summary


def install():
    path = Path(git("rev-parse", "--git-path", "hooks/pre-push").decode().strip())
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("x") as hook:
        hook.write("""#!/usr/bin/env bash
set -eu
cd "$(git rev-parse --show-toplevel)"
head=$(git rev-parse HEAD)
review=false
while read -r local_ref local_sha remote_ref remote_sha; do
  [[ "$local_sha" =~ ^0+$ ]] && continue
  review=true
  if [[ "$local_sha" != "$head" ]]; then
    echo "Review the outgoing branch from its own checkout first." >&2
    exit 1
  fi
done
if [[ "$review" == false ]]; then exit 0; fi
python3 tools/review/cli.py guard --base origin/main
python3 tools/review/cli.py review --base origin/main
""")
    path.chmod(0o755)
    return str(path)


def command(args):
    action = args.command
    if action == "install-hook":
        return install()
    if action == "verification":
        if args.device:
            life.record_device(args.device)
        return "## Verification\n\n" + life.verification()
    if action == "readiness":
        return life.readiness(args.pr)
    if action == "release":
        return life.release(args.tag)
    if action == "reconcile":
        os.environ["GITHUB_REPOSITORY"] = life.REPO
        return life.reconcile(json.loads(args.file.read_text()))
    if action == "sbom":
        inventory = args.file.read_text()
        report = life.sbom(inventory)
        if args.baseline:
            approved = set(args.baseline.read_text().splitlines())
            if not approved or approved != set(inventory.splitlines()):
                print(
                    "Review added, removed or changed dependencies before updating runtime-checksums.tsv.",
                    file=sys.stderr,
                )
                return 1
        return report
    if action == "notes":
        os.environ["GITHUB_REPOSITORY"] = life.REPO
        from hosted import api

        pr = api(f"pulls/{args.pr}")
        return life.notes.render(
            version="draft",
            pr_title=pr["title"],
            pr_body=pr["body"] or "",
            pr_number=str(args.pr),
            repository=life.REPO,
            previous_tag="",
        )
    if action == "record":
        life.evidence(args.stage)
        return
    endpoint = os.getenv("PETU_REVIEW_ENDPOINT")
    model = os.getenv("PETU_REVIEW_MODEL", "local")
    if action == "benchmark":
        with server(args.size, endpoint) as url:
            benchmark(url, model, args.limit)
        return
    result = plan(
        args.base or ("HEAD" if args.working_tree else "origin/main"),
        draft=args.draft,
        agent=args.agent,
        include_working=args.working_tree,
    )
    report = summary(result)
    if action == "plan":
        return report
    if action == "guard":
        print(
            json.dumps(
                dict(
                    alerts=result["alerts"],
                    guards=result["guards"],
                    contracts=result["contracts"],
                    skipped=result["skipped"],
                ),
                indent=2,
            )
        )
        return int(bool(result["alerts"] or result["guards"] or result["contracts"]))
    if result["tasks"]:
        for task in result["tasks"]:
            task["input"] = context(task["agent"], task["input"])
        with server(args.size, endpoint) as url:
            output = worker(result["tasks"], url, model)
        report.update(findings=merge([output]), completed=len(output["done"]), failed=output["failed"])
    report["coverage"] = (
        "partial"
        if result["skipped"] or report.get("failed") or args.agent or args.draft
        else "complete"
    )
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("plan", "guard", "review", "benchmark"):
        p = commands.add_parser(name)
        if name != "benchmark":
            p.add_argument("--agent", choices=AGENTS)
            p.add_argument("--base")
            p.add_argument("--working-tree", action="store_true")
            p.add_argument("--draft", action="store_true")
        else:
            p.add_argument("--limit", type=int)
        p.add_argument("--size", choices=["1.5", "7"], default="1.5")
    for name in ("readiness", "notes"):
        commands.add_parser(name).add_argument("--pr", type=int, required=True)
    for name in ("sbom", "reconcile"):
        p = commands.add_parser(name)
        p.add_argument("file", type=Path)
        if name == "sbom":
            p.add_argument("--baseline", type=Path)
    commands.add_parser("release").add_argument("tag")
    commands.add_parser("install-hook")
    commands.add_parser("verification").add_argument(
        "--device", choices=("passed", "blocked", "failed", "not-applicable")
    )
    commands.add_parser("record").add_argument(
        "stage", choices=["start", *life.STAGES, "finish", "failed"]
    )
    args = parser.parse_args()
    os.chdir(ROOT)
    try:
        result = command(args)
        if type(result) == int:
            return result
        if result is not None:
            print(result if isinstance(result, str) else json.dumps(result, indent=2))
    except (ValueError, RuntimeError, OSError, KeyError, subprocess.SubprocessError) as error:
        print(
            f"{args.command} incomplete ({type(error).__name__}). Check the inputs, credentials and local tools.",
            file=sys.stderr,
        )
        return 2


if __name__ == "__main__":
    sys.exit(main())
