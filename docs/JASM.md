# Jasm — class-file browsing and method editing

Read-only view for JVM `.class` files plus a restricted method-body editor.
The viewer opens from the file lists and from entries inside an archive; the
editor is one toolbar action away and writes the class back in place.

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

- The viewer is a summary, not a full bytecode listing; the method editor is
  the bytecode surface.
- Modules (`module-info.class`) parse but their `Module` attribute payload is
  not decoded; only the attribute name is listed.
- The viewer is read-only and does not write back to the archive. Method
  edits save to the file on disk.

# Jasm — method editing (part 2)

`Edit method body` in the class-viewer toolbar opens the method editor:
spinner of methods, a monospace body editor, and a save action.

## Format

The body is one instruction per line, javap-shaped operands:

```text
.method run ()V
    .locals 2
    .stack 3
L0:
    new java/util/ArrayList
    dup
    invokespecial java/util/ArrayList.<init>()V
    astore 1
L1:
    aload 1
    aload 0
    getfield BenchDemo.name:Ljava/lang/String;
    invokeinterface java/util/List.add(Ljava/lang/Object;)Z
    return
.end method
```

- `.method <name> <descriptor>` must keep the original name and descriptor;
  renaming or changing arity is rejected.
- `.locals N` is required, `.stack N` is advisory (recomputed on save).
- `.catch <type|all> from <label> to <label> using <label>` defines handlers.
- Labels are `NAME:` lines; jumps take a label: `goto L0`, `ifle L1`.
- Method and field references are `owner.name(descriptor)` and
  `owner.name:type`.
- `ldc` accepts quoted strings, integers, `12.5f`, `12L`, `12.5d`.

Methods containing `tableswitch`, `lookupswitch` or `invokedynamic` (string
concatenation with `+`, lambdas) are listed with a reason and stay read-only.
So do abstract and native methods.

## Assembly

`feature/jasm/ClassAssembler` reads the class with ASM 9.8 (`asm`,
`asm-tree`, `asm-util`, BSD-3-Clause), swaps the one `MethodNode` instruction
list and try/catch list, then re-emits with `COMPUTE_FRAMES | COMPUTE_MAXS`.
Frames must be recomputed because offsets move; common superclasses resolve
reflectively and fall back to `java/lang/Object` when a target class is not
on this process's classpath.

- Interface call flags (`itf`) are carried over from the original body, since
  the text form does not encode them.
- The edited method's debug line table and local-variable table are dropped:
  they describe offsets that no longer exist. Other methods keep theirs.
- The result is re-read before writing; if any instruction is missing the
  save is refused and the file is untouched.
- First save copies the original to `name.class.bak`. The new bytes go to a
  sibling temp file and are moved onto the original (atomic where the
  filesystem supports it).

## Verification

`ClassAssemblerTest` builds classes with ASM, edits bodies, saves, and loads
the result in a throwaway `URLClassLoader`:

- straight-line body edit returns the new constant;
- branch fixture keeps labels and returns both paths;
- constructor round-trip produces an instance;
- try/catch method preserves its `.catch` range and returns;
- `invokeinterface` call still dispatches after assembly;
- bad mnemonic and unknown label are rejected with line numbers, file bytes
  unchanged;
- `invokedynamic` method is reported read-only;
- header rename through body text is rejected.

Emulator smoke: open `BenchDemo.class`, edit `run()`, save (backup created),
pull the rewritten file and run it on a desktop JVM — output and
`invokeinterface` dispatch unchanged.
