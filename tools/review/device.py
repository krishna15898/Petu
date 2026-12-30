"""Local-only comparison and receiver assertions for synthetic emulator data."""

import argparse
import base64
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

LAB = Path(__file__).resolve().parents[2] / "scripts/two-device/lab"


def device(profile, *args):
    return subprocess.check_output(["bash", LAB, profile, *args], timeout=45)


def assert_visible(profile, expected):
    dump = device(profile, "exec-out", "uiautomator", "dump", "/dev/tty")
    xml = dump[dump.index(b"<?xml") : dump.index(b"</hierarchy>") + 12]
    root = ET.fromstring(xml)
    if not any(
        expected in (node.get("text"), node.get("content-desc"))
        and node.get("package", "") in ("com.mrperfectlyfine.petu", "com.mrperfectlyfine.petu.preview")
        for node in root.iter("node")
    ):
        raise ValueError(f"{profile} expected label absent")


def compare(before, after, tolerance):
    if not 0 <= tolerance <= 1:
        raise ValueError("tolerance must be between 0 and 1")
    for path in (before, after):
        if not path.read_bytes().startswith(b"\x89PNG\r\n\x1a\n"):
            raise ValueError("expected a local PNG")
    shapes = [
        subprocess.check_output(["identify", "-format", "%w %h", p], text=True) for p in (before, after)
    ]
    if shapes[0] != shapes[1]:
        raise ValueError("capture dimensions differ")
    width, height = map(int, shapes[0].split())
    diff = subprocess.run(
        ["compare", "-metric", "AE", before, after, "null:"], capture_output=True, text=True
    )
    if diff.returncode not in (0, 1):
        raise ValueError("comparison failed")
    ratio = float(diff.stderr.strip().split()[0]) / (width * height)
    html = f"<html><title>Petu comparison</title><h1>Changed pixels {ratio:.3%}</h1>"
    for label, path in (("Before", before), ("After", after)):
        data = base64.b64encode(path.read_bytes()).decode("ascii")
        html += f'<figure style="display:inline-block;width:40%"><figcaption>{label}</figcaption><img width="100%" src="data:image/png;base64,{data}"></figure>'
    return ratio <= tolerance, html + "</html>"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="command", required=True)
    pair = subs.add_parser("pair")
    pair.add_argument("sender")
    pair.add_argument("receiver")
    pair.add_argument("label")
    diff = subs.add_parser("compare")
    diff.add_argument("before", type=Path)
    diff.add_argument("after", type=Path)
    diff.add_argument("--tolerance", type=float, default=0.0)
    args = parser.parse_args()
    if args.command == "pair":
        for name, value in (("Alice", args.sender), ("Bob", args.receiver)):
            assert_visible(name, value)
            print(device(name, "shot", args.label).decode().strip())
    else:
        ok, html = compare(args.before.resolve(), args.after.resolve(), args.tolerance)
        print(html)
        raise SystemExit(0 if ok else 1)
