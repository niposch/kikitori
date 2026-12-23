#!/usr/bin/env python3
"""Checks a release's version and writes kikitori.json, what the app's updater reads (kikitori-release.yml).

The format is NewTube's (tools/update_manifest.py). The version comes from immersion/version.properties,
the notes from immersion/CHANGELOG.md, whose newest entry must be that version.

    immersion/update_manifest.py --tag kikitori-1.0.0 --check
    immersion/update_manifest.py --tag kikitori-1.0.0 --dist dist      # writes dist/kikitori.json
    immersion/update_manifest.py --tag kikitori-1.0.0 --notes          # prints the release's notes
"""
import argparse
import json
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
RELEASES = "https://github.com/niposch/kikitori/releases/download"
ABIS = ["arm64-v8a", "armeabi-v7a", "x86"]


def version_code(name):
    major, minor, patch = map(int, name.split("."))
    return major * 10000 + minor * 100 + patch


def changelog():
    """{version: its text}, newest first"""
    parts = re.split(r"^## (\d+\.\d+\.\d+)\b.*$", (HERE / "CHANGELOG.md").read_text(encoding="utf-8"), flags=re.M)
    return dict(zip(parts[1::2], (text.strip() for text in parts[2::2])))


def plain(line):
    line = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", line)
    return re.sub(r"[*`]", "", line).strip()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tag", required=True)
    ap.add_argument("--dist", type=pathlib.Path)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--notes", action="store_true")
    args = ap.parse_args()

    version = re.search(r"^version=(\d+\.\d+\.\d+)$", (HERE / "version.properties").read_text(encoding="utf-8"), re.M).group(1)
    changes = changelog()
    if args.tag != f"kikitori-{version}":
        sys.exit(f"The tag is {args.tag}, but immersion/version.properties says {version}")
    if next(iter(changes), None) != version:
        sys.exit(f"immersion/CHANGELOG.md doesn't start with {version}")
    if args.notes:
        sys.stdout.reconfigure(encoding="utf-8")
        print(changes[version])
    if args.check or args.notes:
        return

    package = {}
    for abi in ABIS + ["universal"]:
        apk = args.dist / f"Kikitori_{version}_{abi}.apk"
        suffix = "" if abi == "universal" else f"_{abi}"
        package[f"downloadUrlList{suffix}"] = [f"{RELEASES}/{args.tag}/{apk.name}"]
        package[f"downloadSize{suffix}"] = apk.stat().st_size
    manifest = {"package": package}
    for name, text in list(changes.items())[:5]:
        manifest[name] = {"versionCode": version_code(name), "changelog": [plain(line[2:]) for line in text.splitlines() if line.startswith("- ")]}
    (args.dist / "kikitori.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
