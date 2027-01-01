#!/usr/bin/env python3
"""Build the pinned 64-bit AAPT2 runtime pack on Linux."""

import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import subprocess
import tarfile

ROOT = Path(__file__).resolve().parent.parent
ABIS = {"x86_64": "x86_64", "arm64-v8a": "aarch64"}


def run(*args, **kwargs):
    return subprocess.run([str(x) for x in args], check=True, **kwargs)


def output(*args):
    return subprocess.check_output([str(x) for x in args])


def checkout(url, revision, path):
    if not path.exists():
        run("git", "clone", "--no-checkout", "--filter=blob:none", url, path)
        run("git", "-C", path, "checkout", "--detach", revision)
    actual = output("git", "-C", path, "rev-parse", "HEAD").decode().strip()
    if actual != revision:
        raise RuntimeError("Unexpected source revision: " + str(path))


def patched_bytes(data):
    import struct
    data = bytearray(data)
    offset = struct.unpack_from("<Q", data, 32)[0]
    width, count = struct.unpack_from("<HH", data, 54)
    dynamic = None
    for i in range(count):
        ph = struct.unpack_from("<IIQQQQQQ", data, offset + i * width)
        if ph[0] == 1 and (ph[7] < 16384 or (ph[2] - ph[3]) % 16384):
            raise RuntimeError("AAPT2 does not support 16 KiB pages")
        if ph[0] == 2:
            dynamic = ph
    if dynamic is not None:
        for pos in range(dynamic[2], dynamic[2] + dynamic[5], 16):
            tag, value = struct.unpack_from("<QQ", data, pos)
            if tag == 0x6FFFFFFB:
                struct.pack_into("<Q", data, pos + 8, value & ~0x08000000)
                return bytes(data)
    raise RuntimeError("AAPT2 has no PIE flag entry")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--ndk", type=Path, required=True)
    parser.add_argument("--protoc", type=Path, required=True)
    parser.add_argument("--prepared", action="store_true",
                        help="Reuse a checkout with the upstream build patches applied")
    parser.add_argument("--abi", choices=ABIS, action="append")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    source = args.source.resolve()
    pins = json.loads((ROOT / "tools/aapt2-sources.json").read_text())
    checkout(pins["builder"]["url"], pins["builder"]["revision"], source)
    for repo in pins["repositories"]:
        checkout(repo["url"], repo["revision"], source / repo["path"])
    if not args.prepared:
        for directory in [source] + [source / r["path"] for r in pins["repositories"]]:
            if output("git", "-C", directory, "status", "--porcelain").strip():
                raise RuntimeError("Use an unchanged checkout: " + str(directory))
        run("python3", "-c", "import get_source; get_source.patches('android-17.0.0_r1')", cwd=source)
    cmake = source / "CMakeLists.txt"
    text = cmake.read_text()
    text = "\n".join("# Exclude unrelated Rust targets." if "include(" in line
                     and "cmake/rust.cmake" in line else line for line in text.splitlines()) + "\n"
    if text != cmake.read_text():
        cmake.write_text(text)
    target = source / "build-tools/aapt2.cmake"
    text = target.read_text()
    if "target_link_options(aapt2 PRIVATE" not in text:
        text += "\ntarget_link_options(aapt2 PRIVATE -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 -Wl,--export-dynamic-symbol=main)\n"
        target.write_text(text)
    entries = {"SOURCE_PINS.json": (ROOT / "tools/aapt2-sources.json").read_bytes(),
               "build-aapt2-pack.py": Path(__file__).read_bytes()}
    manifest = {"builder": pins["builder"], "binaries": {}}
    llvm = args.ndk.resolve() / "toolchains/llvm/prebuilt/linux-x86_64/bin"
    for abi in args.abi or ABIS:
        run("python3", source / "build.py", "--ndk", args.ndk.resolve(), "--arch", abi,
            "--api", "24", "--link", "shared", "--protoc", args.protoc.resolve(),
            "--target", "aapt2", "--job", "4", "--no-strip", cwd=source)
        binary = source / f"build/ndk-shared-{ABIS[abi]}/bin/build-tools/aapt2"
        symbols = output(llvm / "llvm-readelf", "--dyn-syms", binary).decode()
        match = re.search(r"\s([0-9a-fA-F]+)\s+\d+\s+FUNC\s+GLOBAL.*\smain$", symbols, re.M)
        if not match:
            raise RuntimeError("AAPT2 does not export main")
        stripped = binary.with_name("aapt2-stripped")
        run(llvm / "llvm-strip", "-o", stripped, binary)
        data = stripped.read_bytes()
        patched = patched_bytes(data)
        entries[f"prebuilt-binary/{'arm64' if abi == 'arm64-v8a' else 'x86-64'}/aapt2"] = data
        manifest["binaries"][abi] = {"size": len(data), "rawSha256": hashlib.sha256(data).hexdigest(),
                                       "patchedSha256": hashlib.sha256(patched).hexdigest(),
                                       "mainOffset": "0x" + match[1].lstrip("0")}
    for repo in [source] + [source / r["path"] for r in pins["repositories"]]:
        for name in output("git", "-C", repo, "ls-files", "-z").decode().split("\0"):
            if name and re.match(r"(?:LICENSE|COPYING|NOTICE|AUTHORS)(?:[./_-]|$)", Path(name).name, re.I):
                path = repo / name
                if path.is_file():
                    entries["licenses/" + repo.name + "/" + name] = path.read_bytes()
    args.out.mkdir(parents=True, exist_ok=True)
    archive = args.out / "aapt2-16k-v1.tar.xz"
    with tarfile.open(archive, "w:xz") as tar:
        for name, data in sorted(entries.items()):
            info = tarfile.TarInfo(name)
            info.size, info.mode, info.mtime = len(data), 0o644, 0
            tar.addfile(info, io.BytesIO(data))
    data = archive.read_bytes()
    manifest.update(size=len(data), sha256=hashlib.sha256(data).hexdigest())
    (args.out / "aapt2-16k-v1.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    main()
