# Native Reverse Engineering — licensing

The module is distributed inside MP Manager. No GPL/LGPL component is linked.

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
| Ghidra | Apache-2.0 | Not embeddable on Android; reference only. |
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
| Capstone | 5.0.9 | BSD-3-Clause | https://github.com/capstone-engine/capstone | `libmp_capstone_jni.so` (4 ABIs) |
| AndroidX / Material | per Gradle lock | Apache-2.0 | Google Maven | app bytecode/resources |
| SQLCipher Android | 4.21.0 | Zetetic SQLCipher Community license (BSD-style) | Maven Central | Java API in APK; native library downloaded at runtime (database module) |
