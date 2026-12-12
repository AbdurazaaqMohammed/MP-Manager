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
Switch methods get their own lines and keep them exactly:

```text
    tableswitch L3 0 2 L0 L1 L2
    lookupswitch L3 10:L0 100:L1 1000:L2
```

Case bodies are ordinary instructions, so a constant inside a case is edited
like any other constant. The parser preserves `#` inside quoted strings,
escaped quotes/backslashes, control escapes and UTF-16 code units. `#` outside
a string begins a comment.

`invokedynamic` has an editable text form. One line carries the call-site
name, descriptor, bootstrap handle and bootstrap arguments:

```text
invokedynamic run ()Ljava/lang/Runnable; handle(invokestatic,java/lang/invoke/LambdaMetafactory.metafactory(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;) type(()V) handle(invokestatic,com/example/F.body()V) type(()V)
```

Method handles render as `handle(kind,owner.name desc)`, field handles as
`handle(getfield,owner.name:desc)`, and types as `type(desc)`. Kinds are
`getfield`, `getstatic`, `putfield`, `putstatic`, `invokevirtual`,
`invokestatic`, `invokespecial`, `newinvokespecial` and `invokeinterface`,
with an optional `|itf` suffix. Class-literal `ldc` values use the same
`type(desc)` token. Bootstrap arguments are limited to 64; `ConstantDynamic`
stays read-only.

Editing a call site may change constant content only: the name, descriptor,
handle kind and each argument's verifier class must stay the same. Changing
the call-site name or a handle kind is rejected before the file is written.

Structural edits are rejected before writing: instruction insertion/removal,
branch target changes, calls, types, handlers, `.locals` and `.stack` must stay
unchanged. `tableswitch` and `lookupswitch` are part of the text form, one
line each with their exact case shape; their cases may not be added, removed,
reordered or retargeted, and a switch above 4,096 cases stays read-only.
`invokedynamic` is editable within the name/descriptor/handle/argument-class
invariants above; `ConstantDynamic` and nonliteral `ldc` constants stay
read-only. Abstract and native methods, and methods without a supported text
form, stay read-only.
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

## Access flags

The class viewer also offers **Edit access flags**. It lists the class header,
every field and every method in declaration order. Tapping a row opens a
checkbox dialog for that one target; OK rewrites the class file.

Only flags that leave existing code and register use untouched are editable:

| Target | Editable |
| --- | --- |
| Class | `public`, `final`, `synthetic` |
| Field | `public`/`private`/`protected`, `volatile`, `transient`, `synthetic` |
| Method | `public`/`private`/`protected`, `final`, `synchronized`, `bridge`, `varargs`, `strictfp`, `synthetic` |

`static`, `abstract` and `native` are preserved unchanged: clearing or setting
them changes register layout or whether a `Code` attribute exists, and this
editor does not run a verifier. Abstract and native methods are listed but
read-only. At most one visibility flag is accepted; the dialog clears the other
two when one is chosen and the engine rejects a conflicting set.

`ClassAccessEditor` merges the requested bits through the target's editable
mask, so unknown and protected bits pass through untouched. It uses the
reader-backed `ClassWriter` and copies unrelated members and code attributes
byte-for-byte. Before writing it re-reads the emitted bytes and checks the
target's flags; a mismatch aborts without touching the file. The save keeps the
same one-time `.bak` and atomic replacement as method edits.

Device check (realme C63, Android 16): a `javac`-built class with a `private
int answer()` was edited to `protected`. Pulling the file back showed
`protected int answer()` in `javap`, the class header changed from `public` to
`public final` after a second edit, and the `.bak` still held the original
`private answer()` and non-final header. Both files stayed 364 bytes.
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
  rejection, unrelated absent hierarchy plus interface/array frames, and switch
  text round trips, a constant edit inside a switch case, swapped switch targets
  rejected before writing, and an above-limit switch staying read-only.
- `ClassMethodDraftTest`: save/discard baselines, exact UTF-16 file restoration,
  failed-save state and newer edits surviving an older save completion.
- `ClassAccessEditorTest`: row listing, native rejection, class `final` with
  identical method text, method visibility change loading and running, field
  `transient`, visibility conflicts, preserved `static`, and one-time backup.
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
