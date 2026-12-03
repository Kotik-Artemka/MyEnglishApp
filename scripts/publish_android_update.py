#!/usr/bin/env python3
"""Publish a built Android APK into public/download for /api/update.

Example:
    python scripts/publish_android_update.py \
        --apk android/app/build/outputs/apk/debug/app-debug.apk \
        --version-code 4 \
        --version-name 2.3.0 \
        --changelog "Что нового"
"""
import argparse
import hashlib
import json
import os
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOWNLOAD = os.path.join(ROOT, "public", "download")
META = os.path.join(DOWNLOAD, "brief-update.json")


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True)
    parser.add_argument("--version-code", required=True, type=int)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--changelog", default="")
    parser.add_argument("--published", default="")
    parser.add_argument("--mandatory", action="store_true")
    args = parser.parse_args()

    if not os.path.isfile(args.apk):
        raise SystemExit("APK not found: %s" % args.apk)

    os.makedirs(DOWNLOAD, exist_ok=True)
    name = "brief-%s.apk" % args.version_name.replace("/", "_")
    target = os.path.join(DOWNLOAD, name)
    shutil.copyfile(args.apk, target)

    meta = {
        "version_code": args.version_code,
        "version_name": args.version_name,
        "apk": name,
        "size": os.path.getsize(target),
        "sha256": sha256(target),
        "changelog": args.changelog,
        "published": args.published,
        "mandatory": args.mandatory,
        "min_sdk": 26,
    }
    with open(META, "w", encoding="utf-8") as handle:
        json.dump(meta, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print("Published", target)
    print("Metadata", META)
    print("SHA-256", meta["sha256"])


if __name__ == "__main__":
    main()
