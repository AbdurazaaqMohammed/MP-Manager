#!/usr/bin/env python3
"""Build the bundled libmpio.so native binary for every supported Android ABI."""

import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


def find_ndk(explicit: str | None) -> Path | None:
    if explicit:
        p = Path(explicit)
        if p.is_dir():
            return p
    for var in ("ANDROID_NDK_HOME", "ANDROID_NDK_LATEST_HOME", "ANDROID_NDK_ROOT"):
        val = os.environ.get(var)
        if val and Path(val).is_dir():
            return Path(val)
    for sdk_var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        sdk = os.environ.get(sdk_var)
        if not sdk:
            continue
        ndk_dir = Path(sdk) / "ndk"
        if ndk_dir.is_dir():
            versions = [d for d in ndk_dir.iterdir() if d.is_dir() and not d.name.startswith(".")]
            if versions:
                def ver_key(p: Path):
                    return [int(part) if part.isdigit() else 0 for part in p.name.replace("-", ".").split(".")]
                versions.sort(key=ver_key, reverse=True)
                return versions[0]
    return None


def main():
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ndk", default=None,
                        help="Android NDK directory (auto-detected from env if omitted)")
    parser.add_argument("--out-dir", default=str(root / "app/build/generated/mpio/jniLibs"),
                        help="Output directory receiving <abi>/<filename> binaries")
    parser.add_argument("--filename", default="libmpio.so",
                        help="Output executable filename inside each ABI directory")
    parser.add_argument("--force", action="store_true",
                        help="Rebuild even when outputs are newer than mpio.c")
    targets = {
        "arm64-v8a": "aarch64-linux-android23",
        "armeabi-v7a": "armv7a-linux-androideabi23",
        "x86": "i686-linux-android23",
        "x86_64": "x86_64-linux-android23",
    }

    parser.add_argument("--abi", action="append", choices=list(targets.keys()),
                        help="Build only the specified ABI (repeatable; defaults to all ABIs)")
    args = parser.parse_args()

    src = root / "app/src/main/cpp/mpio/mpio.c"
    script_self = Path(__file__).resolve()
    out_root = Path(args.out_dir)

    selected_abis = args.abi if args.abi else list(targets.keys())
    selected_targets = {abi: targets[abi] for abi in selected_abis}

    if not args.force:
        src_mtime = max(src.stat().st_mtime, script_self.stat().st_mtime)
        outputs = [out_root / abi / args.filename for abi in selected_targets]
        if all(p.is_file() and p.stat().st_size > 0 and p.stat().st_mtime >= src_mtime for p in outputs):
            print("mpio native binaries are already up to date.")
            return

    ndk = find_ndk(args.ndk)
    if not ndk:
        parser.error("--ndk or ANDROID_NDK_HOME/ANDROID_HOME is required")

    prebuilts = ndk / "toolchains/llvm/prebuilt"
    host = "windows-x86_64" if os.name == "nt" else "darwin-x86_64" if os.sys.platform == "darwin" else "linux-x86_64"
    clang = prebuilts / host / "bin" / ("clang.exe" if os.name == "nt" else "clang")
    if not clang.is_file():
        parser.error(f"clang compiler not found at {clang}")

    build = root / "app/build/mpio"
    build.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="build-", dir=build) as temporary:
        for abi, target in selected_targets.items():
            output = Path(temporary) / abi
            subprocess.run([
                str(clang), "--target=" + target, "-std=c11", "-pthread", "-O2", "-Wall", "-Wextra", "-Werror",
                "-fPIE", "-pie", "-ffunction-sections", "-fdata-sections", "-Wl,--gc-sections",
                "-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384", "-Wl,-s",
                str(src), "-o", str(output), "-ldl",
            ], check=True)
        # Do not replace any targets until all selected ABI builds succeed.
        for abi in selected_targets:
            destination = out_root / abi / args.filename
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(Path(temporary) / abi, destination)
            os.chmod(destination, 0o755)
            print(f"Built {abi}/{args.filename}: {destination.stat().st_size} bytes")


if __name__ == "__main__":
    main()
