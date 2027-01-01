#!/usr/bin/env python3
"""Build pinned DjVuLibre libraries and the corresponding source archive."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import struct
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent.parent
UPSTREAM = "https://gitlab.com/axet/android-djvulibre.git"
REVISION = "f1457a41d9c7259fb6710bb7162dd2751cdeb400"
NDK_VERSION = "29.0.14206865"
ABIS = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
STAMP = (2027, 1, 1, 0, 0, 0)


def run(*command):
    subprocess.run([str(value) for value in command], check=True)


def archive(path, entries):
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as output:
        for name, data in sorted(entries.items()):
            info = zipfile.ZipInfo(name, STAMP)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            output.writestr(info, data, compresslevel=9)
    data = path.read_bytes()
    return {"file": path.name, "size": len(data), "sha256": hashlib.sha256(data).hexdigest()}


def check_alignment(data):
    if data[:6] not in (b"\x7fELF\x01\x01", b"\x7fELF\x02\x01"):
        raise ValueError("Expected a little-endian ELF library")
    is64 = data[4] == 2
    offset = struct.unpack_from("<Q" if is64 else "<I", data, 32 if is64 else 28)[0]
    width, count = struct.unpack_from("<HH", data, 54 if is64 else 42)
    loads = 0
    for index in range(count):
        values = struct.unpack_from("<IIQQQQQQ" if is64 else "<IIIIIIII", data, offset + width * index)
        if values[0] != 1:
            continue
        loads += 1
        file_offset, address = values[2:4] if is64 else values[1:3]
        if values[7] < 16384 or (file_offset - address) % 16384:
            raise ValueError("The library does not support 16 KiB pages")
    if not loads:
        raise ValueError("The library has no loadable segments")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--work", type=Path, default=ROOT / "build" / "djvu-pack")
    parser.add_argument("--source", type=Path)
    args = parser.parse_args()
    if args.sdk is None:
        parser.error("Set --sdk or ANDROID_HOME")
    work = args.work.resolve()
    source = (args.source or work / "upstream").resolve()
    work.mkdir(parents=True, exist_ok=True)
    if not source.exists():
        run("git", "clone", UPSTREAM, source)
    if (source / ".git").exists():
        run("git", "-C", source, "checkout", "--detach", REVISION)
        if subprocess.check_output(["git", "-C", str(source), "status", "--porcelain"]).strip():
            raise RuntimeError("The upstream checkout must be unchanged")
        names = subprocess.check_output(["git", "-C", str(source), "ls-files", "-z"]).decode().split("\0")
        names = list(filter(None, names))
    else:
        recorded = json.loads((source.parent / "upstream-files.json").read_text(encoding="utf-8"))
        if recorded["revision"] != REVISION:
            raise RuntimeError("The source revision does not match")
        names = list(recorded["files"])
        for name in names:
            if hashlib.sha256((source / name).read_bytes()).hexdigest() != recorded["files"][name]:
                raise RuntimeError("The source file changed: " + name)
    ndk = args.sdk.resolve() / "ndk" / NDK_VERSION
    cmake_dir = args.sdk.resolve() / "cmake" / "3.22.1" / "bin"
    suffix = ".exe" if os.name == "nt" else ""
    cmake = cmake_dir / ("cmake" + suffix)
    ninja = cmake_dir / ("ninja" + suffix)
    wrapper = work / "wrapper"
    wrapper.mkdir(exist_ok=True)
    cmake_text = '''cmake_minimum_required(VERSION 3.22)
project(mp_djvu_pack CXX)
set(CMAKE_CXX_STANDARD 11)
add_subdirectory("${DJVU_SOURCE}/libdjvu" libdjvu)
add_library(djvulibrejni SHARED "${DJVU_SOURCE}/src/main/cpp/jni.cpp")
target_include_directories(djvulibrejni PRIVATE "${DJVU_SOURCE}/src/main/cpp" "${DJVU_SOURCE}/libdjvu/src/main/cpp")
target_compile_definitions(djvulibrejni PRIVATE HAVE_CONFIG_H)
target_link_libraries(djvulibrejni djvu log android jnigraphics)
foreach(target djvu djvulibrejni)
    target_compile_options(${target} PRIVATE -Oz -Wno-register -Wno-deprecated-declarations -ffile-prefix-map=${DJVU_SOURCE}=upstream)
    target_link_options(${target} PRIVATE -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 -Wl,-s)
endforeach()
'''
    (wrapper / "CMakeLists.txt").write_text(cmake_text, encoding="utf-8")
    core_entries, jni_entries = {}, {}
    for abi in ABIS:
        build = work / abi
        run(cmake, "-S", wrapper, "-B", build, "-G", "Ninja",
            f"-DCMAKE_MAKE_PROGRAM={ninja.as_posix()}",
            f"-DCMAKE_TOOLCHAIN_FILE={(ndk / 'build/cmake/android.toolchain.cmake').as_posix()}",
            f"-DDJVU_SOURCE={source.as_posix()}", f"-DANDROID_ABI={abi}",
            "-DANDROID_PLATFORM=android-24", "-DANDROID_STL=c++_static", "-DCMAKE_BUILD_TYPE=Release")
        run(cmake, "--build", build, "--parallel", "4")
        for name, path, entries in (("libdjvu.so", build / "libdjvu/libdjvu.so", core_entries),
                                    ("libdjvulibrejni.so", build / "libdjvulibrejni.so", jni_entries)):
            data = path.read_bytes()
            check_alignment(data)
            entries[f"jni/{abi}/{name}"] = data
    notice = ("DjVuLibre and the axet JNI bridge use GPL-2.0-or-later.\n"
              f"Source: {UPSTREAM}\nRevision: {REVISION}\n"
              "This build uses GPL version 3. Read COPYING for the license.\n"
              "The source archive contains the build script and the complete upstream checkout.\n").encode()
    source_entries = {}
    for name in names:
        source_entries["upstream/" + name] = (source / name).read_bytes()
    recorded = {"revision": REVISION, "files": {
        name: hashlib.sha256((source / name).read_bytes()).hexdigest() for name in sorted(names)}}
    source_entries["upstream-files.json"] = (json.dumps(recorded, indent=2) + "\n").encode()
    source_entries["tools/build-djvu-pack.py"] = Path(__file__).read_bytes()
    source_entries["CMakeLists.txt"] = cmake_text.encode()
    for entries in (core_entries, jni_entries, source_entries):
        entries["NOTICE"] = notice
        license_file = ROOT / "LICENSE"
        entries["COPYING"] = (license_file if license_file.exists() else ROOT / "COPYING").read_bytes()
    output = work / "dist"
    output.mkdir(exist_ok=True)
    manifest = {"upstream": UPSTREAM, "revision": REVISION, "ndk": NDK_VERSION, "artifacts": []}
    for name, entries in (("libdjvu-16k-v1.aar", core_entries),
                          ("djvulibre-jni-16k-v1.aar", jni_entries),
                          ("djvulibre-16k-v1-source.zip", source_entries)):
        manifest["artifacts"].append(archive(output / name, entries))
    (output / "djvulibre-16k-v1.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    main()
