# Native Reverse Engineering — OSS Research Matrix

Companion to `docs/PROJECT_MEMORY.md` (T6). Purpose: decide which open-source engines can actually run inside an offline Android app, with what obligations, and what each one contributes to the MP Manager Native Reverse Engineering module.

Research date: 2026-12-09.

---

## 1. Candidates evaluated

### 1.1 Capstone

- Repo: https://github.com/capstone-engine/capstone
- License: BSD-3-Clause. Only obligation: redistribute the `LICENSE.TXT` in the same package.
- Latest release at research time: **6.0.0-Alpha11** (2026-09-21). 5.x branch is stable and production-proven.
- What it is: A multi-architecture disassembly framework (C library). Pure decoder — no function analysis, xrefs, or IR.
- Architectures: ARM, ARM64 (AArch64), x86, x86-64, MIPS, PPC, Sparc, SystemZ, XCore, M68K, TMS320C64x, M680X, EVM, WebAssembly, BPF, RISC-V, SH, TriCore (per version).
- Android: officially supported; CI builds Android targets; straightforward NDK cross-compile (`cmake -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a`).
- Embedding: yes. Static link into a JNI wrapper (`.so`), expose a small JNI surface (disasm buffer → instruction list). No JVM/desktop runtime needed.
- Performance: tens of MB/s decode; small per-instruction allocation cost can be amortized with a reusable `cs_insn` buffer.
- Limitations: decoder only. No symbols, no ELF parsing, no CFG, no decompiler. x86 is variable-length but Capstone handles it natively.
- Role in MP Manager: **primary disassembler** for ARM32, ARM64, x86, x86-64 through JNI. Keep the existing pure-Java decoder as a fallback and for unit tests.

### 1.2 Rizin

- Repo: https://github.com/rizinorg/rizin
- License: **LGPL-3.0** (core). Some plugins have other licenses; audit per used plugin.
- What it is: A full reverse engineering framework — binary parsing (ELF/PE/Mach-O/DEX/etc. via `rz_bin`), disassembly (Capstone-based plugins + own), analysis (function discovery, xrefs, basic blocks, CFG, ESIL IR), IO layer, and scripting (`rizin` command language).
- Android: cross-compilation documented in the Rizin Handbook (`book.rizin.re`, Android chapter) with meson cross files against the NDK. Not a turnkey Gradle integration; must build per ABI and vendor the `.so` + headers, or build at CI time.
- Embedding: possible via `librz` (the library layer), but the dependency graph is large (capstone, openssl/xxhash, libuv optional, zlib, etc.) and the API is C with lifetime rules. Integration effort is substantially higher than Capstone.
- Performance/memory: fine for desktop-scale use; for a mobile app, the full library set adds several MB per ABI and some startup cost if loaded eagerly. Load lazily only for the analysis screen.
- Licensing: LGPL-3.0 means dynamic linking is the practical route (ship `.so`, allow relinking). Static linking triggers object-file/source obligations. This is manageable but must be documented in `THIRD_PARTY_NOTICES` + `LICENSING.md`.
- Known limitations on mobile: no official Android artifacts; no production ARM decompiler in the same class as Ghidra.
- Role in MP Manager: **candidate analysis engine** for function discovery/xrefs if Capstone + pure-Java analysis proves insufficient. Decision gate in Stage 2.

### 1.3 radare2

- Repo: https://github.com/radareorg/radare2
- License: **LGPL-3.0** core; plugin licenses vary (some GPL). Audit anything linked.
- What it is: The predecessor/upstream of Rizin. Same architecture idea: IO + bin + asm + analysis + command language. JSON output on the CLI (`r2 -j`) makes it easy to consume from other processes, but in-app embedding is library-level work (`libr_*`).
- Android: documented build (`doc/android.md` in repo; Radare2 Book “Compiling for Android”). Termux path and NDK cross-compile path both documented. Community builds exist but are not maintained as installable Android libraries.
- Embedding: heavier than Rizin in practice due to legacy build system history and plugin sprawl; feasible but not attractive for a first stage.
- Features: ELF parsing, symbols, imports/exports, relocations, disassembly, function analysis, xrefs, ESIL, graph output, binary diffing (`radiff2`).
- Role in MP Manager: **not selected initially**. Rizin is the cleaner modern fork of the same engine; adding both would duplicate.

### 1.4 Ghidra

- Repo: https://github.com/NationalSecurityAgency/ghidra
- License: Apache-2.0.
- What it is: Full RE suite (Java/Swing desktop) with the best open decompiler (C-like output) for many architectures. Headless mode (`analyzeHeadless`) runs analysis from CLI.
- Android feasibility: **the desktop application is not embeddable**, but the decompiler is a self-contained C++ core under `Ghidra/Features/Decompiler/src/decompile/cpp`. Stage 2 built that core with the NDK and added a small JNI bridge, shipping it for `arm64-v8a` and `x86_64`; 32-bit ABIs fall back to structural pseudocode.
- What is used: `libmp_ghidra.so` (decompiler core + JNI bridge) and the AArch64 SLEIGH language files. The Java/Swing application, project database and scripting runtime are not included.
- Role: **native decompiler engine** for supported AArch64 ELF files, invoked from the function detail dialog.

### 1.5 Androguard

- Repo: https://github.com/androguard/androguard
- License: Apache-2.0.
- What it is: Python tooling for DEX/ODEX/APK/AXML/ARSC analysis, DEX disassembly and a basic DEX decompiler, Frida helpers, SQLite session DB. Since 4.0, parts moved to a Rust core with Python bindings.
- Android feasibility: Python runtime + CPython extensions are not embeddable in a Java/Kotlin Android app without shipping a Python distribution (Chaquopy etc. — heavy, licensing/ABI overhead). Not selected.
- Role: reference for APK/DEX analysis feature coverage. MP Manager already has its own AXML/DEX tooling (PRs #162/#163), so duplication is also a rule violation.

### 1.6 Cutter

- Repo: https://github.com/rizinorg/cutter
- License: GPL-3.0.
- What it is: Qt desktop GUI on top of Rizin. Explicitly desktop software.
- Android feasibility: none (Qt desktop + GPL).
- Role: **UI inspiration only** (disassembly pane layout, graph view, xref panels). No code reuse.

### 1.7 Additional candidates found

| Project | License | What it offers | Android | Decision |
|---|---|---|---|---|
| **LIEF** (lief-project/LIEF) | Apache-2.0 | ELF/PE/Mach-O/DEX/OAT/VDEX/ART parsing + modification; disassembler for AArch64/ARM/x86/x86-64/RISC-V/MIPS/PPC; Android ARM/AArch64/x86-64 SDKs | Yes (official Android SDK builds) | Optional native ELF parser. Existing Java `ElfParser` covers our needs first; LIEF is the fallback if relocation/version parsing gets too deep. |
| **LLVM MC** (`llvm-mc` / `libLLVM`) | Apache-2.0 with LLVM exceptions | Full instruction decode/encode for all targets, MC layer | Technically buildable but enormous (hundreds of MB, long build) | Not selected. Capstone is the leaner decoder. |
| **binutils / libbfd / libopcodes** | GPL-3.0 | ELF parsing + disassembly | Buildable but GPL obligations are the strictest | Not selected. |
| **ELFIO** (serge1/ELFIO) | MIT | Header-only C++ ELF reader/writer | Yes | Not needed; pure-Java engine is smaller and already integrated. |
| **Unicorn** | GPL-2.0 | CPU emulation | Yes | Not selected — emulation is out of scope and GPL. |
| **Ghidra-native** (radareorg) | Apache-2.0 (mirror of Ghidra decompiler sources) | Native decompiler core for embedding in third-party frontends | Buildable with NDK | Upstream Ghidra sources were used directly for the shipped decompiler core; the mirror was not needed. |
| **OpenAI/other Java ELF libs** | varies | Mostly incomplete or stale | — | Not needed; own parser exists. |

---

## 2. Feature comparison matrix

Legend: **Y** = native support, **P** = partial, **—** = not provided.

| Capability | Capstone | Rizin | radare2 | Ghidra | Androguard | LIEF | MP Manager own stack |
|---|---|---|---|---|---|---|---|
| ELF32/ELF64 parse | — | Y | Y | Y | — | Y | **Y (ElfParser)** |
| Sections/segments/program headers | — | Y | Y | Y | — | Y | **Y** |
| Symbols / dynsym | — | Y | Y | Y | — | Y | **Y** |
| Imports / exports / DT_NEEDED | — | Y | Y | Y | — | Y | **Y (SONAME/NEEDED)** |
| Relocations | — | Y | Y | Y | — | Y | **Y** |
| PLT/GOT | — | Y | Y | Y | — | Y | **Y** |
| GNU symbol versioning | — | Y | Y | Y | — | Y | **Y** |
| Build ID | — | Y | Y | Y | — | Y | **Y** |
| JNI symbol detection | — | P | P | P | — | — | **Y (JniNames + JNI tab)** |
| ARM32 disassembly | Y | Y | Y | Y | — | Y | **Y (Capstone + Java fallback)** |
| ARM64 disassembly | Y | Y | Y | Y | — | Y | **Y (Capstone + Java fallback)** |
| x86 / x86-64 disassembly | Y | Y | Y | Y | — | Y | **Y (Capstone)** |
| Instruction operand detail | Y | Y | Y | Y | — | P | **Y** |
| Function discovery | — | Y | Y | Y | — | — | **Y (NativeAnalyzer)** |
| Basic blocks / CFG | — | Y | Y | Y | — | — | **Y (CfgGraph + Canvas view)** |
| Cross-references | — | Y | Y | Y | — | — | **Y** |
| C-like decompiler | — | P | P | **Y** | P (DEX only) | — | **Y (AArch64, arm64-v8a/x86_64)** |
| DEX/APK analysis | — | Y | Y | P | Y | Y (DEX/OAT/VDEX) | **Y (existing MP features)** |
| Hex editing | — | P | P | P | — | — | **Y (HexEditorActivity)** |
| Binary diff | — | Y | Y | P | — | — | **Y (hex diff + structural ElfComparer)** |
| Android NDK build | **Y** | Y (meson) | Y (make) | Y (decompiler core) | — | Y (SDK) | **Y (existing JNI)** |
| In-app embeddable | **Y** | P | P | Y (core only) | — | Y | — |
| License | BSD-3 | LGPL-3.0 | LGPL-3.0 | Apache-2.0 | Apache-2.0 | Apache-2.0 | — |
| Redistribution burden | Low | Medium (LGPL) | Medium (LGPL) | n/a | n/a | Low | — |

---

## 3. Selection decisions

1. **ELF parsing — keep and extend the pure-Java `ElfParser`.**
   - Already integrated, tested, and used by MCP tools. Adding LIEF or another native parser would duplicate and grow per-ABI payload for no near-term gain.
   - Stage 1 extends it with relocations, PLT/GOT, GNU versioning, JNI detection, and demangling.
   - LIEF remains the documented fallback if a format edge case defeats the Java engine.

2. **Disassembly — Capstone via NDK/JNI, with the pure-Java decoder as fallback.**
   - Capstone is the only candidate that is (a) decoder-focused, (b) trivially cross-compiled with the NDK, (c) BSD-3 with a one-file obligation, (d) covers ARM32/ARM64/x86/x86-64 in one dependency.
   - **Pinned to 5.0.9 stable**, not 6.0.0-Alpha11: stable API, `CS_ARCH_ARM64` naming, and a trimmed build roughly a third of the alpha size per ABI (13.6 MB → 4.6 MB stripped across the four ABIs).
   - The existing `InstructionDecoder` stays for offline unit tests, quick previews, and as a load-failure fallback.

3. **Analysis (functions, blocks, xrefs) — implement in Java on top of the decoders first.**
   - Symbol-table-driven function seeds + linear sweep with branch-target promotion covers Android `.so` code well.
   - Escalate to Rizin only if measured gaps are unacceptable; that decision is gated in Stage 2 and documented before adding an LGPL dependency.

4. **Decompiler — embed the Ghidra decompiler core for AArch64.**
   - Stage 2 built `Ghidra/Features/Decompiler/src/decompile/cpp` with the NDK
     and a minimal JNI bridge (`libmp_ghidra.so`). The desktop Ghidra stack is
     still not embeddable, but the decompiler core is self-contained.
   - Packaging is limited to `arm64-v8a` and `x86_64` to keep the APK bounded;
     32-bit ABIs and non-AArch64 files keep the structural pseudocode view.
   - The UI labels engine and version on the decompile tab and only offers it
     when the core loaded and the file is supported. Structural pseudocode
     remains labelled as disassembly-derived.

5. **Desktop GUIs (Ghidra, Cutter) — feature/UX reference only.** No code, no dependency.

6. **Androguard — reference only.** MP Manager already owns APK/AXML/DEX tooling.

---

## 4. Decompiler reality check

| Claim | Reality |
|---|---|
| “Ghidra can run inside Android apps” | The desktop application cannot, but the decompiler C++ core was built with the NDK and embedded behind JNI for `arm64-v8a`/`x86_64`. |
| “Rizin has a decompiler” | Rizin has analysis + ESIL and optional decompiler plugins (e.g. rz-ghidra) that are **desktop** builds; not packaged for Android. |
| “radare2 has a decompiler” | Same as Rizin: plugins/desktop; pdc/r2dec are limited and not production ARM decompilers. |
| “Androguard decompiles” | DEX/ODEX only (basic); not native ARM code. |
| What MP Manager ships | Disassembly (Capstone), CFG rendering, xrefs, JNI decoding, AArch64 decompilation via the Ghidra core on 64-bit ABIs, structural pseudocode fallback, and structural ELF comparison. |

---

## 5. Licensing plan

| Dependency | License | Obligations | Artifact |
|---|---|---|---|
| Capstone | BSD-3-Clause | Ship `LICENSE.TXT`; retain copyright notice | `libmp_capstone_jni.so` + notice |
| Ghidra decompiler | Apache-2.0 | Ship license text + notices; state modifications | `libmp_ghidra.so` + `assets/ghidra/*` |
| LIEF (if adopted) | Apache-2.0 | NOTICE file, license text, patent grant | native lib + notice |
| Rizin (if adopted) | LGPL-3.0 | Dynamic linking, provide relink ability, publish modifications to LGPL parts, license text | separate `.so` + `LICENSING.md` |
| Existing pure-Java code | project license | none beyond repo | — |

Deliverables in Stage 6: `docs/reverse-engineering/LICENSING.md`, updated `THIRD_PARTY_NOTICES`, SBOM table (name, version, license, source URL, artifact path).

---

## 6. Technical risks

1. **Capstone NDK build matrix** — must build 4 ABIs reproducibly; keep version pinned; verify decode parity against known instruction fixtures.
2. **JNI surface size** — keep it minimal (disasm, details, version) to limit maintenance; all analysis stays in Java.
3. **Large files** — stream via `RandomAccessFile` windows; cap disassembly per request; never map the whole file; cancel checks between blocks.
4. **UI thread** — all parsing/analysis on background executors with progress + cancel; results posted to the main thread in batches.
5. **minSdk 23** — no Java 17 APIs at runtime beyond desugaring already configured; verify bytecode desugaring for any new APIs.
6. **Native lib size** — Capstone per ABI is roughly 1–3 MB stripped; acceptable next to existing native libs but must be documented.
7. **LineageOS/older devices with 16 KB pages** — ensure `.so` alignment compatible with 16 KB page devices (NDK 29 default is fine; verify).
8. **Decompiler expectation management** — the decompile tab names its engine and version and appears only for supported AArch64 ELF files on 64-bit ABIs; the structural pseudocode tab keeps its disassembly-derived label.
