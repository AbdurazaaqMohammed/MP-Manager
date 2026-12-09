# Native Reverse Engineering — architecture

The module inspects ELF shared objects (`.so`) statically: bytes are parsed and
decoded, never executed. All work runs on background executors; results are
posted to the UI in `NativeReActivity`.

## Layers

```
NativeReActivity            UI: tabs, search, menus, reports, export
  NativeReRowAdapter        list rows (address, name, subtitle, tag, tap)
  FunctionDetailDialog      disassembly + pseudocode + actions for one function
ElfAnalysis                 ELF wrapper: symbols, imports/exports, JNI names,
  ElfRelocation             relocations, versions, PLT/GOT, build id
  ElfVersionInfo
  FileFacts                 MD5/SHA-1/SHA-256 + byte entropy, streaming
NativeAnalyzer              function discovery, basic blocks, xrefs,
                            instruction classification (ARM/x86)
Pseudocode                  structural pseudocode from decoded instructions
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
   versions), Functions, Symbols, Imports, Exports, Strings, Xrefs and Report.
6. Function tap opens `FunctionDetailDialog`: disassembly with `L_<addr>`
   labels plus a "Pseudocode" tab. The pseudocode tab carries a note that the
   text is reconstructed from disassembly, not decompiler output.

## Determinism and limits

- Capstone is pinned to 5.0.9 with vendored source, so decoding does not depend
  on device libraries.
- Sweeps are capped (`MAX_INSTRUCTIONS`/byte caps); the Overview marks results
  as capped rather than implying full coverage.
- `FileFacts` streams in 64 KB chunks and keeps only 256 counters plus digests.
- Output is read-only; the module never writes to the inspected file.

## Threading

`NativeReActivity` loads and analyses on `AppExecutors.io()`, publishes status
updates, and closes the `ElfAnalysis` handle when replaced or destroyed. Menu
actions that open another activity reuse the already-prepared working copy;
no part of the module executes imported code.
