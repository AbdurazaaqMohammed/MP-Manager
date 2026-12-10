# Jasm — class-file browsing (part 1)

Read-only view for JVM `.class` files, opening from the file lists and from
entries inside an archive. This is the browsing half of the planned Jasm
editor; bytecode editing lands separately with the ASM dependency.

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

## Entry points

| Source | Path |
| --- | --- |
| File list tap | `.class` files open the viewer directly (same pattern as ELF files) |
| Archive entry tap | `.class` entries inside a browsable archive are staged and opened the same way |
| Open with | "Class viewer" option in the open-with grid routes any file here; non-class bytes show the magic error |

## Limits and next steps

- No disassembly or editing yet: the viewer is a summary, not a bytecode
  editor. Part 2 adds ASM 9.7.1 (BSD-3-Clause) for method-body inspection and
  emitted-text editing.
- Modules (`module-info.class`) parse but their `Module` attribute payload is
  not decoded; only the attribute name is listed.
- The viewer is read-only and does not write back to the archive.
