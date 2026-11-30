#!/usr/bin/env python3

import argparse
import re
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description="Update Android app version info from Git tag.")
    parser.add_argument("--tag", required=True, help="Git tag like v0.1.2")
    parser.add_argument(
        "--code",
        required=False,
        help="versionCode to use; defaults to the value already in app/build.gradle.kts",
    )
    args = parser.parse_args()

    tag = args.tag.strip()
    if not tag.startswith("v"):
        raise ValueError("Tag must start with v, e.g. v0.1.2")

    version_name = tag[1:]

    build_gradle = Path("app/build.gradle.kts")
    text = build_gradle.read_text(encoding="utf-8")

    if args.code is not None:
        version_code = int(args.code)
    else:
        match = re.search(r"versionCode\s*=\s*(\d+)", text)
        if not match:
            raise RuntimeError("Could not find versionCode in app/build.gradle.kts")
        version_code = int(match.group(1))

    updated, code_count = re.subn(
        r'(versionCode\s*=\s*)\d+',
        lambda match: f"{match.group(1)}{version_code}",
        text,
        count=1,
    )
    updated, name_count = re.subn(
        r'(versionName\s*=\s*")([^"]+)(")',
        lambda match: f'{match.group(1)}{version_name}{match.group(3)}',
        updated,
        count=1,
    )

    if code_count != 1 or name_count != 1:
        raise RuntimeError("Could not find versionCode/versionName fields in app/build.gradle.kts")

    build_gradle.write_text(updated, encoding="utf-8")
    print(f"Android version: name={version_name}, code={version_code}")


if __name__ == "__main__":
    main()
