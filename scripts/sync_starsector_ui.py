"""Syncs StarUILib's generated API cheatsheet, public API sources, and showcase samples into the local starsector-ui skill.

    python scripts/sync_starsector_ui.py [--target <starsector-ui dir>]
"""
import argparse
import json
import os
import re
import shutil
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(SCRIPT_DIR)
SRC_API = os.path.join(ROOT, "src", "org", "starficz", "starui")
SRC_SAMPLES = os.path.join(ROOT, "src", "org", "starficz", "staruisamples")
INTERNAL_PACKAGES = {"patches", "internal", "layout"}
SKIP_DIRS = {"__pycache__"}

sys.path.insert(0, SCRIPT_DIR)
import gen_api_signatures


def read_version() -> str:
    with open(os.path.join(ROOT, "mod_info.json"), encoding="utf-8") as f:
        text = "\n".join(l for l in f.read().splitlines() if not l.lstrip().startswith("#"))
    return json.loads(text)["version"]


def default_target() -> str:
    env = os.environ.get("STARSECTOR_UI_SKILL")
    if env:
        return env
    return os.path.join(os.path.expanduser("~"), ".gemini", "config", "skills", "starsector-ui")


def sync_tree(src_root: str, dst_root: str, skip_top: set = frozenset()) -> int:
    shutil.rmtree(dst_root, ignore_errors=True)
    os.makedirs(dst_root, exist_ok=True)
    count = 0
    for dirpath, dirnames, filenames in os.walk(src_root):
        rel = os.path.relpath(dirpath, src_root)
        top = rel.split(os.sep)[0]
        if top in skip_top:
            dirnames[:] = []
            continue
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            if not name.endswith(".kt"):
                continue
            out_dir = dst_root if rel == "." else os.path.join(dst_root, rel)
            os.makedirs(out_dir, exist_ok=True)
            shutil.copy2(os.path.join(dirpath, name), os.path.join(out_dir, name))
            count += 1
    return count


def main() -> None:
    p = argparse.ArgumentParser(description="Sync StarUILib API.md, public sources, and examples into starsector-ui.")
    p.add_argument("--target", default=default_target(), help="Path to local starsector-ui skill directory.")
    args = p.parse_args()

    target = os.path.abspath(args.target)
    if not os.path.isdir(target):
        print(f"SYNC_FAILED: target skill directory not found: {target}", file=sys.stderr)
        sys.exit(1)

    content, api_path = gen_api_signatures.generate(write=True)
    sig_dst = os.path.join(target, "references", "starui", "api-signatures.md")
    os.makedirs(os.path.dirname(sig_dst), exist_ok=True)
    shutil.copy2(api_path, sig_dst)

    api_count = sync_tree(
        SRC_API,
        os.path.join(target, "api", "org", "starficz", "starui"),
        skip_top=INTERNAL_PACKAGES,
    )
    example_count = sync_tree(SRC_SAMPLES, os.path.join(target, "examples"))

    version = read_version()
    skill_md = os.path.join(target, "SKILL.md")
    if os.path.isfile(skill_md):
        txt = open(skill_md, encoding="utf-8").read()
        if not re.search(r"StarUILib\s+" + re.escape(version), txt):
            print(f"WARNING: {skill_md} does not mention StarUILib {version}", file=sys.stderr)

    print(
        f"Synced starsector-ui ({version}): api-signatures.md ({len(content.encode('utf-8'))} B), "
        f"{api_count} API sources, {example_count} sample files -> {target}"
    )


if __name__ == "__main__":
    main()
