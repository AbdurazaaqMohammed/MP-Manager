#!/usr/bin/env python3
"""Build the downloadable dpt-shell runtime pack.

The app does not ship the dpt-shell shell dex or its native libraries.
It downloads one ZIP from the tool-packs release and verifies a pinned
size and SHA-256. This script builds that ZIP from dpt-shell-pack/.

Run from any directory:
    python tools/build-dpt-shell-pack.py

Upload the printed output file to the tool-packs-v1 release. If the
SHA-256 changes, update PACK_SIZE and PACK_SHA256 in DptShellPack.java.
"""

import hashlib
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE = os.path.join(ROOT, "dpt-shell-pack")
OUTPUT = os.path.join(ROOT, "toolpacks", "dpt-shell-pack.zip")

ENTRIES = [
    "dex/classes.dex",
    "libs/arm/libd6ffc260aec818c8.so",
    "libs/arm64/libd6ffc260aec818c8.so",
    "libs/x86/libd6ffc260aec818c8.so",
    "libs/x86_64/libd6ffc260aec818c8.so",
]

# Fixed timestamp and attributes keep the ZIP byte-for-byte reproducible.
FIXED_TIME = (2026, 12, 18, 0, 0, 0)


def main():
    os.makedirs(os.path.dirname(OUTPUT), exist_ok=True)
    with zipfile.ZipFile(OUTPUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for entry in ENTRIES:
            path = os.path.join(SOURCE, entry.replace("/", os.sep))
            with open(path, "rb") as stream:
                data = stream.read()
            info = zipfile.ZipInfo(entry, date_time=FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            archive.writestr(info, data, compresslevel=9)
    with open(OUTPUT, "rb") as stream:
        data = stream.read()
    print("output:", os.path.relpath(OUTPUT, ROOT))
    print("size:", len(data))
    print("sha256:", hashlib.sha256(data).hexdigest())


if __name__ == "__main__":
    main()
