# Native Reverse Engineering — licensing

The module is distributed inside MP Manager. No GPL/LGPL component is linked.

## Ghidra decompiler 11.3.2

- License: Apache License 2.0.
- Source: https://github.com/NationalSecurityAgency/ghidra, tag
  `Ghidra_11.3.2_build` (commit
  `3a503048975ac134d9d4efecaa09f143bbc6b3b9`), decompiler C++ sources under
  `Ghidra/Features/Decompiler/src/decompile/cpp`.
- Binary: `libmp_ghidra.so`, a JNI bridge statically linked against the
  decompiler core, built with NDK 29.0.14206865 for `arm64-v8a` and `x86_64`
  only. The library is stripped before packaging.
- Language assets: the SLEIGH files `AARCH64.ldefs`, `AARCH64.pspec`,
  `AARCH64.cspec` and the precompiled `AARCH64.sla` ship at
  `app/src/main/assets/ghidra/` and are copied to app storage on first use.
- Obligation: ship the Apache-2.0 license text and preserve notices. The full
  text ships at `app/src/main/assets/licenses/Ghidra.txt`; it is also recorded
  in `THIRD_PARTY_NOTICES.md`.
- Only the decompiler core and AArch64 language definition are compiled; the
  desktop GUI, project database and scripting runtime are not included.
- Modifications: a small JNI bridge and a CMake build file were written for
  this project; the Ghidra sources are otherwise unmodified.

## Capstone 5.0.9

- License: BSD-3-Clause.
- Source: https://github.com/capstone-engine/capstone (tag `5.0.9`), vendored
  under `app/src/main/cpp/capstone` with only ARM, AArch64 and x86 kept and
  tests/tools/install targets disabled.
- Binary: `libmp_capstone_jni.so`, statically linked into the module JNI
  bridge, built for arm64-v8a, armeabi-v7a, x86, x86_64.
- Obligation: retain the copyright notice, conditions and disclaimer in
  binary distributions. The full text ships in the APK at
  `assets/licenses/capstone-5.0.9.txt` and in this repository at
  `app/src/main/cpp/capstone/LICENSE.TXT`.
- No modification is made to Capstone's license terms; the trimmed build only
  removes unused architecture backends and tooling.

## Existing project code

The ELF parser, analyzers, Java decoder, pseudocode renderer and UI are original
project code under the repository's license.

## Components evaluated but not shipped

| Component | License | Reason |
| --- | --- | --- |
| Rizin / radare2 | LGPL-3.0 | Not needed; would add a large LGPL payload. |
| LIEF | Apache-2.0 | Fallback if the Java ELF parser hits a wall. |
| Androguard | Apache-2.0 | DEX-only; repo already has APK tooling. |
| Unicorn | GPL-2.0 | Emulation out of scope. |
| LLVM MC | Apache-2.0 with LLVM exceptions | Too large for the benefit. |
| binutils / libbfd | GPL-3.0 | Copyleft burden; not needed. |

## Third-party notice

See `THIRD_PARTY_NOTICES.md` in this directory. The app also keeps the
Capstone license text in APK assets so the notice travels with the binary.

## SBOM

| Name | Version | License | Source | Artifact |
| --- | --- | --- | --- | --- |
| Ghidra decompiler | 11.3.2 | Apache-2.0 | https://github.com/NationalSecurityAgency/ghidra | `libmp_ghidra.so` (arm64-v8a, x86_64) + `assets/ghidra/AARCH64.*` |
| Capstone | 5.0.9 | BSD-3-Clause | https://github.com/capstone-engine/capstone | `libmp_capstone_jni.so` (4 ABIs) |
| AndroidX / Material | per Gradle lock | Apache-2.0 | Google Maven | app bytecode/resources |
| SQLCipher Android | 4.21.0 | Zetetic SQLCipher Community license (BSD-style) | Maven Central | Java API in APK; native library downloaded at runtime (database module) |
