#!/usr/bin/env python3
"""Restore binary assets that were committed as base64 text.

The GitHub connector used to push this repo only accepts UTF-8 files,
so every binary asset (audio, textures, model data, renders) is stored
as <path>.b64 (or <path>.b64.partNNN for large files). Run this once
after cloning, from the repository root:

    python3 decode-assets.py            # restore + verify sha256
    python3 decode-assets.py --clean    # also delete the .b64 files

Each restored file is verified against assets-manifest.json; the
script exits non-zero if any checksum or size mismatches.
"""
import base64
import hashlib
import json
import os
import sys


def main():
    root = os.path.dirname(os.path.abspath(__file__))
    clean = "--clean" in sys.argv[1:]
    with open(os.path.join(root, "assets-manifest.json")) as fh:
        manifest = json.load(fh)
    failures = 0
    for entry in manifest["files"]:
        chunks = []
        for part in entry["parts"]:
            with open(os.path.join(root, part), "rb") as fh:
                chunks.append(base64.b64decode(fh.read()))
        data = b"".join(chunks)
        digest = hashlib.sha256(data).hexdigest()
        if len(data) != entry["size"] or digest != entry["sha256"]:
            print(f"MISMATCH {entry['path']}: size {len(data)} "
                  f"sha256 {digest}")
            failures += 1
            continue
        dest = os.path.join(root, entry["path"])
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        with open(dest, "wb") as fh:
            fh.write(data)
        if clean:
            for part in entry["parts"]:
                os.remove(os.path.join(root, part))
    total = len(manifest["files"])
    if failures:
        print(f"{failures}/{total} files FAILED verification")
        return 1
    print(f"Restored and verified {total} binary assets "
          f"(game version {manifest.get('version', '?')}).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
