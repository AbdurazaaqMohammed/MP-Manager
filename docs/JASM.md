# Jasm — class-file browsing and disassembly (parts 1–2)

Read-only view for JVM `.class` files, opening from the file lists and from
entries inside an archive, plus a javap-style bytecode listing of every method.
This covers the inspection half of the planned Jasm editor; emitted-text
editing lands separately.

## What it shows

Tapping a `.class` file (or a `.class` entry inside a jar/zip/archive) opens
the class viewer with a javap-style summary:

- class name, source file, class-file version with the Java release it maps to
- access flags (public / abstract / final / interface / enum / module ...)
- superclass and implemented interfaces
- constant-pool entry count
- fields with type, name, access flags and attribute names
- methods with rendered parameter and return types, access flags and
  attribute names
- class-level attribute names

The whole text is selectable and can be copied or shared from the toolbar.

## Parser

`feature/jasm/ClassFileParser` reads the JVMS chapter-4 structure in one
pass: magic, version, constant pool (all 17 tags, long/double take two
slots), class header, field table, method table and class attributes.

- Only `Utf8` and `Class` constants are retained; numeric and reference
  entries are skipped. Attribute payloads are skipped too, except
  `SourceFile`, whose value is shown.
- Parsing is strict: a wrong magic, an unknown constant-pool tag, a truncated
  file or an out-of-range index raises `IOException`; the viewer shows the
  message instead of partial output.
- Files larger than 64 MB are rejected before reading.
- No third-party libraries. Offsets and sizes are read as unsigned values
  where the format requires it.

## Bytecode listing (part 2)

The class viewer's toolbar gains a **Bytecode** action. It opens
`BytecodeViewerActivity`, which reads the same file with ASM and prints:

- class version, access flags, name, superclass and interfaces;
- field declarations with descriptors;
- every method with its signature, `MAXSTACK`/`MAXLOCALS`, labels, line-number
  directives and full instruction mnemonics (`ALOAD`, `INVOKEVIRTUAL`,
  `TABLESWITCH`, ...);
- try/catch ranges and their handler labels.

Stack-map frames are skipped (`ClassReader.SKIP_FRAMES`) so the listing stays
close to `javap -c`. The text is selectable and can be copied or shared from
the toolbar.

### Engine

`feature/jasm/BytecodeDisassembler`:

- Accepts a `File` or a `byte[]`; files over 64 MB are rejected up front.
- Reuses ASM `Textifier` through a capped `StringWriter`, so memory stays
  bounded by the 2 MiB character cap even when a class expands enormously.
  Truncated listings carry a marker naming the cap and the real length.
- ASM reports malformed input as unchecked exceptions; the engine converts
  them to `IOException` with a `Cannot read class file:` prefix, matching the
  parser's strictness.

Dependency: `org.ow2.asm:asm`, `asm-tree`, `asm-util` **9.8**, BSD-3-Clause,
pinned in `app/build.gradle`. The dex2jar dependency already pulls
`asm-util` 9.8 transitively (`d2j-jasmin`), so the explicit pins keep the
whole graph on one line instead of mixing versions. The earlier top-level
exclusions only dropped `asm`, `asm-tree` and `asm-commons`, which is why
`asm-util` was already present.

## Entry points

| Source | Path |
| --- | --- |
| File list tap | `.class` files open the viewer directly (same pattern as ELF files) |
| Archive entry tap | `.class` entries inside a browsable archive are staged and opened the same way |
| Open with | "Class viewer" option in the open-with grid routes any file here; non-class bytes show the magic error |
| Bytecode | Toolbar action in the class viewer opens the ASM listing for the same file |

## Limits and next steps

- Read-only: neither the summary nor the listing writes back to the file or
  the archive. Emitted-text editing (edit→assemble→save) is the next slice.
- Modules (`module-info.class`) parse but their `Module` attribute payload is
  not decoded; only the attribute name is listed.
- The listing cap is a fixed 2 MiB per view; larger classes show the first
  part and the truncation marker.
