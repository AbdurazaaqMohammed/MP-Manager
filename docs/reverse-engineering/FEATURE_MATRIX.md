# Native Reverse Engineering — feature matrix

Status legend: **Shipped** = in this branch, **Partial** = implemented with a
documented limit, **Out of scope** = deliberately not implemented.

| Feature | Status | Where | Notes |
| --- | --- | --- | --- |
| Open an ELF `.so` from storage or another app screen | Shipped | `NativeReActivity` | Read-only working copy; path passed as `re_path`. |
| ELF header facts (class, endianness, machine, entry, build id) | Shipped | `ElfParser`, `ElfAnalysis` | Entry 0 shown for shared objects as parsed. |
| Sections and segments | Shipped | ELF tab | Flags, addresses, sizes, offsets. |
| Dynamic symbols, exports, imports | Shipped | Symbols / Imports / Exports tabs | C++ names demangled for display via `CppDemangler`. |
| JNI entry points | Shipped | JNI tab, Overview | `Java_*` names decoded by `JniNames` to class.method(args); raw symbol kept beside it. |
| Needed libraries | Shipped | ELF tab | `DT_NEEDED` list. |
| Relocations, PLT/GOT classification | Shipped | ELF tab | Typed relocation names. |
| GNU symbol versions (needs/definitions) | Shipped | ELF tab | Parsed from version sections. |
| Strings | Shipped | Strings tab | Length/limit bounded scan. |
| Multi-arch disassembly | Shipped | Functions, dialog | Capstone 5.0.9 (ARM/Thumb, AArch64, x86, x86-64); Java fallback when unavailable. |
| Function discovery | Shipped | `NativeAnalyzer` | Symbol seeds + entry points + branch-target promotion. |
| Basic blocks and cross-references | Shipped | Functions, Xrefs | Direct branches/calls only; indirect targets are not invented. |
| Function detail: disassembly, pseudocode, decompile | Shipped | `FunctionDetailDialog` | Pseudocode is labeled disassembly-derived; the Ghidra tab is offered only for supported AArch64 ELF files. |
| Real decompilation (C-like output) | Shipped (AArch64, 64-bit ABIs) | `GhidraDecompiler` | Ghidra 11.3.2 native core for `arm64-v8a`/`x86_64`; 32-bit ABIs keep structural pseudocode. |
| Control-flow graph rendering | Shipped | `CfgGraph`, `CfgView`, `CfgDialog` | Layered Canvas graph with pan/zoom, back-edge marking and DOT export. |
| ELF comparison | Shipped | `ElfCompareActivity`, `ElfComparer` | Summary, Sections, Symbols, Functions; copy/export report; byte diff stays in the hex-diff screen. |
| Section address → hex | Shipped | ELF tab | Tapping a section opens the hex view at its virtual address. |
| String cross-reference counts | Shipped | Strings, Xrefs | Rows with data references annotate the count and jump to filtered Xrefs. |
| Go to address | Shipped | Menu → Go to address | Hexadecimal input; resolves to a containing function. |
| Hex view at address | Shipped | Menu, function dialog | Maps virtual address to file offset through sections. |
| File hashes and entropy | Shipped | Overview, Report | MD5, SHA-1, SHA-256, Shannon entropy. |
| Copy/export analysis report | Shipped | Menu | Text report built from loaded analysis. |
| Decoder provenance in UI | Shipped | Overview | Shows `Capstone 5.0` or the Java fallback. |
| Dynamic execution, debugging, emulation | Out of scope | — | Static analysis only; imported code is never executed. |
| DEX/APK analysis | Out of scope here | Existing APK tooling | Not duplicated in this module. |
| Write/patch the ELF | Out of scope | — | The module does not modify the inspected file. |

## Limits

- Sweeps are capped at 2,000,000 instructions and 32 MB of executable bytes;
  the Overview marks capped results.
- Function count is capped at 50,000 and a single function at 1 MB.
- Capstone is trimmed to ARM, AArch64 and x86; MIPS/PPC/RISC-V files fall back
  to the Java decoder (ARM/x86 only) or show no instruction listing.
- x86 uses Intel syntax.
- Indirect calls/jumps are shown as annotated comments or `goto *reg` in
  pseudocode; targets are never guessed.
- The Ghidra decompiler ships only for `arm64-v8a` and `x86_64` and accepts
  only 64-bit little-endian AArch64 ELF files. Other ABIs and machines keep the
  structural pseudocode view. Per-call instruction budget defaults to 20,000
  and is clamped to 64–100,000.
- CFG rendering is bounded to 800 blocks; larger functions show the analysed
  prefix and mark the graph as truncated.
- Comparison matches sections by name and symbols by kind + name; changed
  lists are capped at 2,000 entries per category.
- Hash computation reads the whole file once on a worker thread; very large
  files delay the Overview rows but do not block the UI.
