# Native Reverse Engineering — Stage 2 engines

Stage 2 adds four engines on top of the Stage 1 ELF/Capstone analysis:

1. AArch64 decompilation via the Ghidra decompiler core.
2. Control-flow graph rendering.
3. Structural comparison of two ELF files.
4. JNI entry-point decoding.

All of it is static. Inputs are parsed and lifted; nothing is executed.

## 1. Ghidra decompiler core

- Upstream: `NationalSecurityAgency/ghidra`, tag `Ghidra_11.3.2_build`,
  commit `3a503048975ac134d9d4efecaa09f143bbc6b3b9`.
- Sources used: `Ghidra/Features/Decompiler/src/decompile/cpp` plus the AArch64
  SLEIGH language definition (`Ghidra/Processors/AARCH64/data/languages`).
- Toolchain: NDK `29.0.14206865`, CMake `3.22.1`, `Release`, C++17.
- ABIs: `arm64-v8a` and `x86_64` only.
- Packaging: stripped `libmp_ghidra.so` in `app/src/main/jniLibs/<abi>/`.
  Stripped sizes at the time of writing: 3,638,832 B (arm64-v8a) and
  3,554,496 B (x86_64).
- Language assets: `AARCH64.ldefs`, `AARCH64.pspec`, `AARCH64.cspec`,
  `AARCH64.sla` in `app/src/main/assets/ghidra/`. On first decompile they are
  copied to `filesDir/ghidra/11.3.2` and a `.extracted-11.3.2` marker is
  written after all four files exist.
- JNI surface: `nativeApiVersion()` and
  `nativeDecompile(path, symbol, address, specsDir, maxInstructions)` in
  `GhidraDecompiler`. The symbol is
  `Java_io_github_abdurazaaqmohammed_feature_re_decompile_GhidraDecompiler_nativeDecompile`.

### Rebuild outline

```
cmake -S <ghidra-proto> -B <build-dir> -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-23 \
  -DCMAKE_BUILD_TYPE=Release -DGHIDRA_CPP=<ghidra-src>/Ghidra/Features/Decompiler/src/decompile/cpp
ninja -C <build-dir>
llvm-strip --strip-unneeded <build-dir>/libmp_ghidra.so
```

The bridge file and source list live outside this repository in the build
workspace; the shipped artifact is the stripped library committed above.

### Runtime behaviour

- `GhidraDecompiler.isAvailable()` is false when the library is absent for the
  device ABI (32-bit) or cannot be loaded.
- `supportsFile()` accepts only 64-bit little-endian AArch64 ELF files with
  program headers.
- Decompilation is serialized with a class lock; the instruction budget is
  clamped to 64–100,000 (default 20,000).
- The function dialog only adds the `Decompile` tab when both checks pass.
  Otherwise the disassembly and structural pseudocode tabs remain.

## 2. Control-flow graph

`CfgGraph` builds leaders from the first instruction, block-terminating
instructions and direct branch targets, then emits unconditional, conditional
(true/false) and fallthrough edges. A depth-first pass marks back edges;
layers come from a breadth-first walk. Indirect branches and returns end a
path without a synthetic target.

`CfgView` renders nodes on a Canvas with pan/zoom; `CfgDialog` hosts the view
and exposes DOT export. The graph is bounded to 800 blocks and marks truncation
in the summary. `NativeReActivity` uses this engine (legacy `Arm64DisassemblerActivity` has been removed in favor of `SOEditorActivity`).

## 3. ELF comparison

`ElfCompareActivity` takes two files through SAF and analyses each with the
same `ElfAnalysis` + `NativeAnalyzer` pipeline used by the main screen.
`ElfComparer` matches:

- sections by name (duplicates get `#index`),
- symbols by `kind:name`,
- functions by symbol name or synthesized `sub_*` address.

The diff lists added, removed and changed entries, caps each list at 2,000
entries, and builds a text report for copy or export. Byte-level differences
stay in the existing hex-diff screen.

## 4. JNI decoding

`JniNames` reverses the VM's `Java_<class>_<method>[__<mangled signature>]`
transform for display: escapes (`_1`, `_2`, `_3`, `_0XXXX`), package
separators, overload descriptors and parameter types. JNI long names encode only
parameters, so the return type of a `Java_*` symbol is unknown. `JNI_OnLoad`
and `JNI_OnUnload` are recognized as special entry points. The JNI tab lists
exported JNI symbols with the decoded Java declaration and the raw symbol; taps
open the matching function.

## Verification

```
./gradlew :app:compileFullDebugJavaWithJavac
./gradlew :app:testFullDebugUnitTest \
  --tests "*CfgGraphTest" --tests "*JniNamesTest" --tests "*ElfComparerTest"
```

Unit tests cover graph shapes (linear, conditional, loop, unknown target),
JNI name decoding (escapes, overloads, arrays, special entries) and comparison
changes/report output.

The #211 repair adds `JniNamesTest` parameter-only overload samples and
`PseudocodeTest` supported/unknown flag cases. The following instrumented tests
are intended for the isolated `editorregression` package:

- `ElfCompareThreadInstrumentedTest`: imports a tiny executable ELF and runs the
  real comparison worker, observing status mutations on the main thread.
- `CfgViewRedrawInstrumentedTest`: checks bitmap stability on redraw, selection
  changes, clearing selection and resetting the graph.
- `NativeReWritebackInstrumentedTest`: stages a document through the app's SAF
  provider, saves through Hex and the disassembler, checks archive edit result
  metadata, and retains original destinations/results across recreation.

The privileged-path test checks destination metadata only; it does not write to
a root/Shizuku destination. Archive tests stop at the result contract owned by
MainActivity, before its archive update prompt. Full writeback validation also
requires device runs with root/Shizuku and completion of the archive update flow.
The external native bridge source described above remains unavailable for review.
