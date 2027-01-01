"""Read Git objects as data. Never check out a submitted tree in CI."""

import difflib
import itertools
import re
import subprocess
from functools import lru_cache
from pathlib import Path

from reviewer import AGENTS, HERE, SECRET

ROOT = HERE.parents[1]
DOC = ROOT / "docs/super-app"
MAX_BYTES = 300_000
MAX_TASKS = 90
HIGH_RISK = {"security", "privacy", "persistence", "backup", "release", "sharing"}


# Only unconditional expression bodies on the collection parameter itself.
# An enclosing emptiness check or an unknown receiver invalidates this inference.
UNSAFE_NULLABLE = re.compile(
    r"^\s*(?:(?:public|private|internal|protected|inline|suspend)\s+)*fun\s+"
    r"(?:<[^>]+>\s+)?\w+OrNull\(\s*(\w+)\s*:\s*(?:List|Collection|Set|Iterable|Sequence)"
    r"<[^()]+>\s*\)\s*(?::\s*[^=]+)?=\s*\1\.(first|last|single)\(\)\s*;?\s*(?://.*)?$"
)


def nullable_contracts(before, after):
    old = set(before.splitlines())
    for n, line in enumerate(after.splitlines(), 1):
        if line not in old and (match := UNSAFE_NULLABLE.fullmatch(line)):
            yield n, match[2]


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def revision(ref):
    return git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}").decode().strip()


def tree(ref):
    files = {}
    for rec in git("ls-tree", "-rlz", ref).split(b"\0"):
        if rec:
            meta, name = rec.split(b"\t", 1)
            mode, kind, oid, size = meta.split()
            files[name.decode(errors="surrogateescape")] = (
                mode,
                oid,
                int(size) if kind == b"blob" else MAX_BYTES + 1,
            )
    return files


def read(entry):
    if not entry:
        return ""
    mode, oid, size = entry
    if size > MAX_BYTES or mode not in (b"100644", b"100755"):
        raise ValueError("large or special file")
    raw = git("cat-file", "blob", oid) if isinstance(oid, bytes) else oid.read_bytes()
    if b"\0" in raw:
        raise ValueError("binary")
    return raw.decode()


def working(files):
    result = files.copy()
    changed = git(
        "diff", "--no-ext-diff", "--no-textconv", "--no-renames", "--name-only", "-z", "HEAD"
    ).split(b"\0")
    changed += git("ls-files", "--others", "--exclude-standard", "-z").split(b"\0")
    for name in filter(None, changed):
        key = name.decode()
        path = ROOT / key
        if path.resolve() != path or not path.is_file():
            if not path.is_symlink() and not path.exists():
                result.pop(key, None)
            else:
                result[key] = (b"special", path, 0)
        else:
            result[key] = (b"100644", path, path.stat().st_size)
    return result


def route(path, content, draft=False):
    if path.lower().endswith((".md", ".rst", ".txt")):
        return ["documentation"]
    if not path.endswith((".kt", ".java")):
        return [
            a
            for a in ("release", "dependencies", "security", "privacy", "ux", "documentation")
            if re.search(AGENTS[a]["match"], path + "\n" + content, re.I)
        ][: 2 if draft else 6] or ["correctness"]
    selected = [
        name
        for name, cfg in AGENTS.items()
        if re.search(cfg["match"], path + "\n" + content, re.I | re.M)
    ]
    if draft:
        return ["correctness"] + [name for name in selected if name not in ("correctness", "testing")][
            :1
        ]
    return selected


@lru_cache(maxsize=64)
def guide(agent, domain):
    name = AGENTS[agent].get("doc", "DEVELOPMENT.md")
    if agent == "domain" and domain:
        name = f"04-feature-specs/{domain}.md"
    lines = (DOC / name).read_text().splitlines()
    words = set(re.findall("[a-z]{5,}", AGENTS[agent]["rule"].lower()))
    return "\n".join(sorted(lines, key=lambda line: -len(words.intersection(line.lower().split())))[:6])[
        :800
    ]


def domain_for(path):
    for feature in ("finance", "nutrition", "period"):
        if feature in path.lower():
            return "period-tracker" if feature == "period" else feature
    return ""


def context(agent, task):
    return dict(task, contract=guide(agent, domain_for(task["path"])))


def related(path, lines, index):
    if not path.endswith(".kt"):
        return ""
    symbols = {Path(path).stem}
    symbols.update(re.findall(r"\b(?:fun|interface|class|object)\s+(\w+)", lines))
    result = []
    for symbol in sorted(symbols)[:5]:
        if len(symbol) < 4 or not symbol.isidentifier():
            continue
        for name in index.get(symbol, [])[:3]:
            if not name.startswith(path + ":"):
                result.append(f"{name}: {symbol}")
    return "\n".join(result)[:750]


def kotlin_sources(files):
    # One cat-file process for the entire symbol index.
    entries = [
        (name, entry)
        for name, entry in sorted(files.items())
        if name.endswith(".kt") and entry[2] < MAX_BYTES and entry[0] in (b"100644", b"100755")
    ]
    with subprocess.Popen(
        ["git", "cat-file", "--batch"], cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE
    ) as proc:
        for name, entry in entries:
            oid = entry[1]
            if isinstance(oid, bytes):
                proc.stdin.write(oid + b"\n")
                proc.stdin.flush()
                size = int(proc.stdout.readline().split()[-1])
                data = proc.stdout.read(size)
                proc.stdout.read(1)
            else:
                data = oid.read_bytes()
            yield name, data.decode(errors="replace")
        proc.stdin.close()


def references(files):
    index = {}
    remaining = 12_000_000
    for name, source in kotlin_sources(files):
        remaining -= len(source)
        if remaining < 0:
            break
        lines = source.splitlines()
        for n, line in enumerate(lines, 1):
            if len(line) > 1000:
                continue
            for symbol in sorted(set(re.findall(r"\b([A-Za-z_]\w{3,})\s*[(<]", line))):
                hits = index.setdefault(symbol, [])
                if len(hits) < 5:
                    hits.append(f"{name}:{n} {line.strip()[:150]}")
    return index


def kotlin_scopes(lines):
    """Collect enclosing declarations without counting braces in comments or strings."""
    token = re.compile(
        r'//|/\*|\*/|"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[{}]|\b(?:fun|class|interface|object)\b'
    )
    owners = []
    pending = ""
    comments = 0
    raw = False
    for line in lines:
        current = pending or next((s for s in reversed(owners) if s), "")
        for match in token.finditer(line):
            value = match[0]
            if comments:
                comments += (value == "/*") - (value == "*/")
            elif value == '"""':
                raw = not raw
            elif raw:
                continue
            elif value == "//":
                break
            elif value == "/*":
                comments = 1
            elif value == "{":
                owners.append(pending)
                pending = ""
            elif value == "}":
                if owners:
                    owners.pop()
                pending = ""
            elif value in ("fun", "class", "object", "interface"):
                pending = current = line.strip()[:180]
        yield current


def chunks(before, after, kotlin=False):
    old, new = before.splitlines(), after.splitlines()
    scopes = list(kotlin_scopes(new)) if kotlin else None
    for op, a, b, i, j in difflib.SequenceMatcher(None, old, new).get_opcodes():
        if op == "equal":
            continue
        if op == "delete":
            yield None
            continue
        for first in range(i, j, 24):
            stop = min(j, first + 24)
            added = {str(n + 1): new[n] for n in range(first, stop)}
            if sum(len(s.encode()) for s in added.values()) > 3600:
                yield None
                continue
            scope = scopes[first] if scopes else ""
            yield dict(
                added=added,
                removed="\n".join(old[a:b])[:600],
                scope=scope[:180],
                preceding="\n".join(new[max(first - 8, 0) : first])[-500:],
                following="\n".join(new[stop : stop + 8])[:500],
            )


def plan(base, head="HEAD", draft=False, agent=None, include_working=False):
    end = revision(head)
    start = git("merge-base", revision(base), end).decode().strip()
    old = tree(start)
    new = tree(end)
    if include_working:
        new = working(new)
    paths = sorted(p for p in set(new) | set(old) if new.get(p) != old.get(p))
    skipped = []
    by_file = {}
    alerts = []
    guards = []
    contracts = []
    index = None
    for path in paths[:150]:
        try:
            before, after = read(old.get(path)), read(new.get(path))
            if not after or before == after:
                raise ValueError()
        except ValueError:
            skipped.append([path, "binary, large, deleted, mode only or unsupported"])
            continue
        if SECRET.search(after) or SECRET.search(before) or SECRET.search(path):
            alerts.append(path)
            skipped.append([path, "private review required"])
            continue
        additions = set(after.splitlines()) - set(before.splitlines())
        if path.endswith("AndroidManifest.xml") and any(
            re.search(r'uses-permission|android:exported="true"', line) for line in additions
        ):
            guards.append([path, "review new Android access"])
        if path.startswith(".github/") and any(
            re.search(r"^\s*(?:- )?uses:\s+(?![.]/)(?![^@ ]+@[0-9a-f]{40}(?:\s|$))", line)
            for line in additions
        ):
            guards.append([path, "pin external actions by full SHA"])
        if path.endswith(".kt"):
            contracts.extend([path, n, op] for n, op in nullable_contracts(before, after))
            if index is None:
                index = references(new)
        tasks = []
        for part in chunks(before, after, path.endswith(".kt")):
            if not part:
                skipped.append([path, "deleted or oversized hunk"])
                continue
            lines = "\n".join(part["added"].values())
            part["path"] = path
            part["related"] = related(path, part["scope"] + "\n" + lines, index)
            if SECRET.search(part["related"]):
                part["related"] = ""
            choices = (
                [agent]
                if agent
                else route(path, lines + "\n" + part["scope"] + "\n" + part["removed"], draft)
            )
            for name in choices:
                tasks.append(dict(agent=name, input=part))
            if len(tasks) > MAX_TASKS:
                skipped.append([path, "file task budget"])
                break
        tasks.sort(key=lambda t: t["agent"] not in HIGH_RISK)
        by_file[path] = tasks
    tasks = []
    budget = 6 if draft else MAX_TASKS
    # Round-robin across files so a single large change cannot consume all work.
    for group in itertools.zip_longest(*by_file.values()):
        for task in filter(None, group):
            if len(tasks) < budget:
                tasks.append(dict(task, id=len(tasks)))
            else:
                skipped.append([task["input"]["path"], "review budget"])
    if len(paths) > 150:
        skipped.append(["*", f"{len(paths) - 150} additional paths"])
    if not tasks:
        skipped.append(["*", "no reviewable additions"])
    high = alerts or guards or any(t["agent"] in HIGH_RISK for t in tasks)
    risk = (
        "high"
        if high
        else (
            "low"
            if tasks and all(t["agent"] == "documentation" for t in tasks) and not skipped
            else "standard"
        )
    )
    return dict(
        risk=risk,
        head=end,
        base=start,
        draft=draft,
        paths=paths,
        guards=guards,
        contracts=contracts,
        alerts=alerts,
        skipped=sorted(set(map(tuple, skipped))),
        tasks=tasks,
    )


def summary(plan):
    agents = sorted({t["agent"] for t in plan["tasks"]})
    configured = re.findall(
        r'^include\("(:[a-zA-Z0-9_:-]+)"\)', (ROOT / "settings.gradle.kts").read_text(), re.M
    )
    modules = {
        module
        for module in configured
        if any(path.startswith(module[1:].replace(":", "/") + "/") for path in plan["paths"])
    }
    dependencies = {}
    for module in configured:
        build = ROOT / module[1:].replace(":", "/") / "build.gradle.kts"
        if build.is_file():
            dependencies[module] = set(re.findall(r'project\("(:[a-zA-Z0-9_:-]+)"\)', build.read_text()))
    while dependents := {name for name, refs in dependencies.items() if refs & modules} - modules:
        modules.update(dependents)
    return dict(
        head=plan["head"],
        risk=plan["risk"],
        base=plan["base"],
        files=len(plan["paths"]),
        tasks=len(plan["tasks"]),
        agents=agents,
        checks=[AGENTS[a]["check"] for a in agents],
        focused=[m + ":testDebugUnitTest" for m in sorted(modules)],
        guards=plan["guards"],
        contracts=plan.get("contracts", []),
        skipped=plan["skipped"],
        sensitive_paths=plan["alerts"],
    )
