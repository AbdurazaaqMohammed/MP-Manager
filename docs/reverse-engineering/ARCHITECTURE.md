# Native Reverse Engineering — architecture

The module inspects ELF shared objects (`.so`) statically: bytes are parsed and
decoded, never executed. All work runs on background executors; results are
posted to the UI in `NativeReActivity`.

## Layers

```
NativeReActivity            UI: tabs, search, menus, reports, export
  NativeReRowAdapter        list rows (address, name, subtitle, tag, tap)
  FunctionDetailDialog      disassembly + pseudocode + Ghidra decompile tabs
  CfgGraph                  control-flow graph built from decoded instructions
    CfgView / CfgDialog     Canvas-based graph rendering and pan/zoom dialog
  ElfCompareActivity        structural comparison of two ELF files
    ElfComparer             section/symbol/function diff + text report
ElfAnalysis                 ELF wrapper: symbols, imports/exports, JNI names,
  ElfRelocation             relocations, versions, PLT/GOT, build id
  ElfVersionInfo
  JniNames                  Java_* symbol decoding for display
  FileFacts                 MD5/SHA-1/SHA-256 + byte entropy, streaming
NativeAnalyzer              function discovery, basic blocks, xrefs,
                            instruction classification (ARM/x86)
Pseudocode                  structural pseudocode from decoded instructions
GhidraDecompiler            JNI facade for the Ghidra 11.3.2 decompiler core
NativeDisassembler          decode strategy: Capstone first, Java fallback
  CapstoneBridge            JNI facade; reports unavailable in unit tests
InstructionDecoder          pure-Java ARM64/ARM/x86 decoder and formatter
```

`CapstoneBridge` loads `libmp_capstone_jni.so` from the APK. If the library is
missing or cannot decode a machine, `NativeDisassembler` uses the pure-Java
decoder. The UI reports which decoder produced the listing (`Capstone 5.0` or
the Java fallback), so no claim is made about native decoding when it was not
used.

## Native side

`app/src/main/cpp/capstone` is Capstone 5.0.9 with only ARM, AArch64 and x86
kept and tests/cstool/install targets disabled. `app/src/main/cpp/capstone-jni`
builds a small JNI surface:

- architecture/mode constants and version
- `nativeDecode(bytes, address, arch, mode, count)` returning address, size and
  text per instruction

The JNI bridge is built for `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64` by
the app's CMake build; it is statically linked against the trimmed Capstone.

## Decompiler

`libmp_ghidra.so` packages the Ghidra 11.3.2 decompiler C++ core (Apache-2.0)
behind a small JNI surface. It is prebuilt with the NDK for `arm64-v8a` and
`x86_64` only and checked into `app/src/main/jniLibs`; 32-bit ABIs keep the
structural pseudocode view because the core is not packaged for them.

- `GhidraDecompiler` loads the library, validates that the input is a 64-bit
  little-endian AArch64 ELF with program headers, provisions the SLEIGH
  language files (`AARCH64.{ldefs,pspec,cspec,sla}`) into
  `filesDir/ghidra/11.3.2` once per version, and calls the native entry point
  under a class lock. Calls are synchronous and run on `AppExecutors.io()`.
- The native core is given one function address and an instruction budget
  (clamped to 64–100,000, default 20,000); output is C-like pseudocode.
- Analysis is static: PT_LOAD segments are mapped read-only in memory and
  lifted; nothing from the file is executed.
- The `Decompile` tab appears only when the library loaded and the file is a
  supported AArch64 ELF. Every other case keeps the disassembly and structural
  pseudocode tabs, with the tab absent rather than failing at tap time.

## Control-flow graph

`CfgGraph` derives blocks and edges from decoded instructions: direct branch
targets become leaders, conditional branches produce true/false edges, and a
depth-first pass marks back edges. Indirect branches and returns terminate a
path without inventing targets. `CfgView` draws the layered graph on a Canvas
with pan/zoom; `CfgDialog` hosts it. Both the native analysis screen and the
standalone ARM64 disassembler share this engine.

## Comparison

`ElfCompareActivity` takes two files through SAF, analyses both on device, and
shows Summary, Sections, Symbols and Functions tabs. `ElfComparer` matches
sections by name and symbols by kind + name; functions match by symbol name
(or synthesized `sub_*` address). Reports mark added, removed and changed
entries and can be copied or exported as text. Byte-level diffing remains in
the existing hex-diff screen.

## Analysis pipeline

1. Parse the ELF header/sections/segments with `ElfParser` (existing Java
   engine), wrapped by `ElfAnalysis` for symbols, relocations and versioning.
2. Seed functions from executable symbols (dynamic symbols, JNI names,
   exported symbols) and from entry points.
3. Linear-sweep executable sections through `NativeDisassembler`; branch and
   call targets are promoted to function seeds. Sweeps have instruction and
   byte caps and stop cleanly when a cap is reached.
4. Build basic blocks from branch boundaries, then cross-references from direct
   branches/calls.
5. Render tabs: Overview, ELF (sections, segments, relocations, symbol
   versions), Functions, Symbols, Imports, Exports, Strings, Xrefs, JNI and
   Report. Section rows open the hex view at their address; string rows with
   data references jump to the filtered Xrefs tab.
6. Function tap opens `FunctionDetailDialog`: disassembly with `L_<addr>`
   labels, a "Pseudocode" tab, and a "Decompile" tab when the Ghidra core is
   available for the file. The pseudocode tab carries a note that the text is
   reconstructed from disassembly; the decompile tab states its engine and
   version.

## Determinism and limits

- Capstone is pinned to 5.0.9 with vendored source, so decoding does not depend
  on device libraries.
- Sweeps are capped (`MAX_INSTRUCTIONS`/byte caps); the Overview marks results
  as capped rather than implying full coverage.
- `FileFacts` streams in 64 KB chunks and keeps only 256 counters plus digests.
- Output is read-only; the module never writes to the inspected file.
- The Ghidra decompiler is packaged for `arm64-v8a` and `x86_64` only and only
  accepts 64-bit little-endian AArch64 ELF files; other inputs fall back to the
  structural pseudocode view with the tab absent. The decompiler runs under a
  global lock with a per-call instruction budget.
- The CFG renders at most `CfgGraph.MAX_BLOCKS` (800) blocks; larger functions
  show the analysed prefix. Unreachable islands are labelled, not hidden.

## Threading

`NativeReActivity` loads and analyses on `AppExecutors.io()`, publishes status
updates, and closes the `ElfAnalysis` handle when replaced or destroyed. Menu
actions that open another activity reuse the already-prepared working copy;
no part of the module executes imported code.
