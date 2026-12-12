# Jasm — class-file browsing, disassembly and constant editing

Opening a JVM `.class` file from the file lists, an archive entry or Open With
shows the existing class summary. Its toolbar also offers **Bytecode** and
**Edit method body**; the overflow menu adds **Edit annotations**. The summary
keeps its MaterialToolbar layout and code font.

## Summary and bytecode listing

`ClassFileParser` reads the class header, constant-pool count, fields, methods
and attribute names without third-party code. It retains UTF8/Class constants
and SourceFile metadata and rejects malformed input and files above 64 MiB.

`BytecodeDisassembler` uses ASM 9.8 Textifier/TraceClassVisitor with frames
omitted from the listing. A budget shared by every nested Textifier counts
model characters and nodes **during visitation**, before final printing.
Large individual constants, bootstrap arguments, switches and annotation
arrays are checked before Textifier expands them. Visiting stops on budget
exhaustion; the result has a truncation marker, not an invented total length.
The hard maximum listing is 256 Ki characters plus the marker, even when a
caller requests a larger cap. ConstantDynamic text and excessive annotation
nesting stop the listing conservatively.

Both viewers copy at most 65,536 UTF-16 units without splitting a surrogate
pair and report truncation or clipboard failures through MpFeedback. Share
writes the displayed listing to a unique private cache file off the main
thread and sends a granted FileProvider URI using the existing `.provider`.
The Intent carries no listing text. Shared files remain in cache so recipients
can read them after the viewer closes; normal cache reclamation can remove them.

## Method format and supported saves

The method picker opens a bounded monospace editor:

```text
.method answer ()I
    .locals 0
    .stack 1
    iconst_1
    ireturn
.end method
```

Changing `iconst_1` to `bipush 42` is supported. So are integer, long, float,
double and quoted String constant substitutions of the **same verifier type**.
The parser preserves `#` inside quoted strings, escaped quotes/backslashes,
control escapes and UTF-16 code units. `#` outside a string begins a comment.

Structural edits are rejected before writing: instruction insertion/removal,
branch target changes, calls, types, handlers, `.locals` and `.stack` must stay
unchanged. Abstract/native methods and methods without a supported text form
(including switches, invokedynamic and nonliteral ldc constants) stay read-only.
Method text above 256 Ki characters is also read-only.

`ClassAssembler` retains the edited method's original labels, stack-map frames,
max values, exception handlers and debug metadata. ASM relocates offsets when
a constant instruction changes width. The reader-backed writer directly copies
unrelated method attributes; no hierarchy lookup, COMPUTE_FRAMES or Object
fallback is used. A re-read/instruction-count check catches emission damage;
it is not claimed as JVM verification. Full structural editing needs a target
hierarchy and a verifier and is outside this implementation.

First save keeps `name.class.bak`; bytes go to a unique sibling temporary file
and replace the source atomically when supported. When the class came from an
archive entry, finishing the class viewer returns the staged copy so the
opener can offer to replace the entry; see **Archive entries and write-back**.

## Annotation editing

The class summary's overflow menu offers **Edit annotations**. The activity
lists class, field and method annotations from ASM tree nodes in declaration
order. A header row names the owner and annotation descriptor; element rows
show `name = value`. Header rows are labels and never editable.

Scalar elements are editable: byte, short, int, long, float, double, boolean,
char, String and class literals. The dialog accepts the same text form the
listing shows: quotes for String, `type(descriptor)` for class literals and
`'x'` or `'\uxxxx'` for char. Arrays, enum constants and nested annotations
stay read-only, as does every element of an annotation descriptor that appears
more than once on the same member; those rows carry a reason in their content
description and do not open the dialog.

Saving re-reads the class with ASM, matches the call site (class, field
name+descriptor or method name+descriptor) and the annotation descriptor plus
visibility, and replaces only the named element. The writer keeps unrelated
attributes intact, and a re-read before commit checks the assembled class
reports the new value with the expected element count. A rejected value leaves
the file untouched. First save keeps `name.class.bak` at the original bytes;
later saves do not overwrite it. When the class came from an archive entry,
finishing the class viewer returns the staged copy for the archive update
prompt described below.

## Archive entries and write-back

Tapping a `.class` entry in the built-in archive browser stages it to a cache
file and opens the viewer with the container path and entry name. The method
and annotation editors save that staged copy; when the viewer finishes after a
save it returns the staged file to the opener, which shows the usual file
modified prompt and replaces the entry when the container is zip-family. APKs
keep the archive flow's signing options. Containers the browser can only read
(7z, rar, tar) report that they are not writable in place, and a plain
`.class` file opened from the file list is saved in place with no write-back
request. The one-time `.bak` stays beside the staged copy, not inside the
archive.

## Drafts and lifecycle

The editor tracks a separate baseline and dirty draft. Method switching and
Back/navigation offer Save, Discard and Cancel using BaseDialog/DialogUtil.
Failed saves retain the draft. Successful saves advance only the saved snapshot
baseline. Picker and editor are disabled while a save runs.

A ViewModel owns loading/saving and survives activity recreation. A bounded,
buffered private draft file preserves exact UTF-16 for saved-state restoration;
the Bundle carries only a random token and method signature. Finishing removes
that draft. The editor body never enters the view-hierarchy saved-state parcel.

## Regression sources and validation ownership

- `BytecodeDisassemblerTest`: normal listings, malformed input and caps; a valid
  executable class with 16,000 repeated 30,000-character literals; a bootstrap
  argument expansion and a many-method global-cap fixture.
- `ClassAssemblerTest`: original/rewrite JVM loads, constants, quoted hashes and
  escapes, constructor/branch/handler/interface/negation round trips, unsafe edit
  rejection, and unrelated absent hierarchy plus interface/array frames.
- `ClassMethodDraftTest`: save/discard baselines, exact UTF-16 file restoration,
  failed-save state and newer edits surviving an older save completion.
- `ClassAnnotationEditorTest`: listing order and headers, scalar edits seen by
  reflection, field/method element saves, array/duplicate/header read-only
  rejection, bad values leaving bytes untouched and one-time backup at the
  original content.
- `ClassArchiveEditSessionTest`: write-back gating — plain files never request
  it, empty or partial archive extras count as plain files, a complete context
  still waits for a save, and repeated saves keep the request.
- `ClassMethodEditInstrumentedTest`: actual editor/picker/confirmation paths,
  recreation during editing/saving, persisted saves and rejected-save drafts.
- `ClassArchiveWriteBackInstrumentedTest`: archive-backed viewer reports a
  pending write-back only after an editor save, while a plain file saves in
  place and returns no request.
- `ClassTextActionsInstrumentedTest`: clipboard parcel budget, surrogate edge
  and URI-only share parcel/FileProvider content round trip.

Source integrity is checked locally with direct javac and static checks. The
parent orchestrator owns Gradle compilation, unit execution and Android tests;
no new runtime acceptance is claimed by this repair branch.

Dependencies: `org.ow2.asm:asm`, `asm-tree`, `asm-util` **9.8**, BSD-3-Clause,
already on the dex2jar dependency graph and explicitly pinned here.
