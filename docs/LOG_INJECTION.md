# Log Injection

Entry, exit, parameter, return-value and field-access logging for APK methods, in
the same family as MT Manager's log injection. The patch adds a call at the start
of selected methods, optionally log lines for each parameter, lines before every
normal return (optionally with the returned value), and lines around field reads
and writes, then reassembles the DEX, so the running app prints the accesses to
logcat. The `android.util.Log` priority is chosen in the dialog and baked into
the generated helper.

## Entry point

`Log injection` appears in the APK "more" menu (`ApkMoreMenuOrder.LOG_INJECT`,
icon `code_24px`). The flow is scan first, options second, patch third:

1. `LogInjector.scan` counts candidate classes, methods and DEX files without
   writing anything. Register and constructor safety checks run when patching;
   the scan is an upper bound, not a promise that every method can be patched.
2. The dialog shows the counts and seven switches.
3. `LogInjector.inject` writes `name_logged.apk` next to the input and the
   normal autosign setting applies.

## What gets injected

Every selected method receives three instructions at its entry:

```
const-string/jumbo vX, "MP/ClassName"
const-string/jumbo vY, "->method(int, java.lang.String)"
invoke-static/range {vX .. vY}, Lmpmanager/inject/AutoLog;->d(Ljava/lang/String;Ljava/lang/String;)V
```

With exit logging on, the same three-instruction block is also placed before
every `return*` instruction in the method:

```
const-string/jumbo vZ, "MP/ClassName"
const-string/jumbo vW, "->method(int, java.lang.String) exit"
invoke-static/range {vZ .. vW}, Lmpmanager/inject/AutoLog;->d(Ljava/lang/String;Ljava/lang/String;)V
return v0
```

Catch handlers are protected: if a handler's very first instruction is a
return, the exit block is not inserted there, because the DEX verifier requires
the handler to start with `move-exception`. Returns reached by a normal path are
always instrumented, including multiple return sites in one method.

Field logging is opt-in and works on the four access families:

```
iget vA, vB, Lowner;->name:T      # read, logged after the load
iput vA, vB, Lowner;->name:T      # write, logged before the store
sget vA, Lowner;->name:T          # static read, logged after the load
sput vA, Lowner;->name:T          # static write, logged before the store
```

Reads copy the destination register to a fresh high local after the access;
writes copy the value register before the store. The message names the field:

```
field com.example.Sample.count:int = 42
field com.example.Sample.name:java.lang.String = box
field com.example.Sample.total:long = 6767
```

The value is passed to a typed helper (`i` int-like, `j` long, `f` float,
`x` double, `l` object/array) so primitives are not boxed. Arrays print their
identity string (`[I@...`), not their contents.

Parameter and return-value logging reuse the same typed helpers:

```
->Sample.add(int, int) arg0=41
->Sample.add(int, int) arg1=1
->Sample.add(int, int) return=42
```

Parameter values are copied from their `pN` registers right after the entry log;
`this` is not logged. Each argument gets its own line, numbered in declaration
order. Return values are copied from the return instruction's register; a
`return-void` keeps the plain `... exit` line. Primitive wrappers are not used:
a boolean prints as `1`/`0`, a char as its integer code, and an object or array
through `String.valueOf`. These switches default off, so an instrumented app
logs exactly what it did before unless values are requested.

The tag is `MP/` plus the simple class name, truncated to 23 characters so it
stays legal on older devices. The message is the method name plus pretty-printed
parameter types; array types get `[]` suffixes and inner classes use `.` instead
of `$`.

Constructor entry logging follows the one direct super/this constructor call
whose receiver is `p0` (including `/range`). Calls that initialize other objects
do not move this anchor. Constructors with aliased receivers or multiple possible
initialization calls are skipped. The supported prefix must be straight-line
code that does not use or alias `p0` before that call. If a requested field log
would precede this initialization, the entire constructor is skipped to avoid passing an
uninitialized value to the helper.
Static initializers are opt-in because they run during class loading and can
flood the log.

Methods with a `.registers` directive are skipped. Growing either `.locals` or
`.registers` shifts the parameter window; `.locals` methods are patched only
after the checks below succeed.

The filter switches:

| Switch | Default | Effect |
| --- | --- | --- |
| Log constructors | on | Include `<init>` |
| Log static initializers | off | Include `<clinit>` |
| Skip platform and library packages | on | Drop `android/`, `androidx/`, `kotlin/`, `java/`, Google, OkHttp, Apache, BouncyCastle, reandroid and other framework prefixes |
| Include synthetic and bridge methods | off | Include compiler-generated methods and bridges |
| Log method exits | on | Add the same log call before every `return*` |
| Log parameter values | off | Log each argument value on entry through the typed helpers |
| Log return values | off | Log the returned value through the typed helpers; requires exits |
| Log level | Debug | `v`, `d`, `i`, `w` or `e`; baked into the generated helper |
| Log field reads | off | Log `iget*`/`sget*` after the access |
| Log field writes | off | Log `iput*`/`sput*` before the access |

Entry logging can be turned off by setting `Options.logEntry = false` (the
dialog keeps entry on; the engine supports exit-only patches for callers that
want them).

## Register safety

The patch appends two locals for entry, four for parameter values, two or four
for exits (four when return values are logged), and four for field logging when
those sites exist. These are separate scratch windows, shared by all sites of the
same kind. No original opcode or register operand is rewritten.

Before changing a method, the engine checks:

- `const-string/jumbo` destinations and field `move*/from16` destinations must
  fit in 8 bits (`v0` through `v255`). Jumbo widens the string index only.
  A wide copy may start at `v255` and occupy `v256` as its implicit high word;
  the reserved locals and range invocation must include that word.
- The total register count, including the receiver and both words of each
  non-array `long`/`double` parameter, must fit the DEX limit of 65535.
- If a method has parameters (including `this`), every shifted parameter must
  remain below `v16`. This deliberately conservative rule protects existing
  compact invokes, field operations, moves and other 4-bit operands. It also
  skips methods whose individual instructions could have used larger registers.
- Explicit `vN` references into the original parameter window are rejected.
  A wide instruction that could straddle the locals/parameters boundary is
  rejected too; its implicit high word can alias a parameter even when its
  written operand names a local.
- A `/range` spanning locals and parameters is rejected, because adding scratch
  locals would insert extra argument words into that range.

Unsupported methods remain unchanged while other methods can be patched. Each
skip logs the class, signature and reason; `Result.methodsSkipped` and the final
dialog report the total. A run that skips every candidate fails without writing
an output APK. Exit and field site counts include only inserted logging calls.

## Helper class

`Lmpmanager/inject/AutoLog` is assembled from Smali and merged into the first
patched DEX. It contains a private constructor, the entry/exit method `d`, and
the typed value helpers `i`, `j`, `f`, `x`, `l`. Each value helper builds
`prefix + value` through a `StringBuilder` and calls `Log.<level>`; the value is
never boxed for primitive types. The chosen level is written into the helper at
assembly time, so no priority register is added to any call site.

```smali
.method public static d(Ljava/lang/String;Ljava/lang/String;)V
    .locals 0
    invoke-static {p0, p1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
    return-void
.end method
```

The result APK has no dependency on MP Manager at runtime; the helper is a
plain wrapper around `android.util.Log`. The class name is checked before
patching, so re-running the tool on an already injected APK refuses instead of
duplicating calls. The same check makes the operation idempotent per class.

## Pipeline

The engine reuses the existing patch primitives:

1. Enumerate `classes*.dex` (sorted by number) inside the APK.
2. Load each DEX with dexlib2 and count eligible methods.
3. Disassemble only the affected classes with `FastDexPatch.disassembleClasses`.
4. Rewrite the Smali text of each file: bump `.locals`, insert three lines at
   the entry anchor plus a four-line block per parameter, three (or four) lines
   before every eligible return, and four-line blocks around every selected
   field access.
5. Assemble the patch directory into a mini DEX, add the helper on first use.
6. Merge the mini DEX into the original with `FastDexPatch.mergeDex`.
7. Replace the DEX entries with `ApkZipAlignUtil.rebuildApk`, which keeps the
   zip structure, alignment and other entries untouched.
8. Delete the scratch directory.

Text-level injection is deliberate. The assembler recalculates try/catch
offsets, debug line tables and instruction widths; a binary rewrite would have
to patch all of those by hand.

## Logcat

Filter by tag prefix:

```
adb logcat -s "MP/*" -v brief
```

or in a logcat viewer, filter `tag:MP/`.

## Verification

`LogInjectorTest` builds small DEX fixtures at test time, injects, and asserts:

- the scan counts match the fixture;
- the first instructions of a method are the two constants and the helper call;
- constructors get the injection after the super call;
- try/catch methods keep their try blocks and the injection stays outside the
  protected range;
- every normal return is preceded by the exit block, with the `exit` suffix in
  the message;
- a branching method with two returns gets two exit calls;
- entry-only leaves returns untouched, exit-only leaves the body first;
- field reads insert the typed helper after `iget`/`sget` and field writes
  insert it before `iput`/`sput`, with the field name in the prefix;
- object, long and static-wide sites pick the matching helper and move width;
- parameter values are copied from `pN` registers with the matching typed helper,
  including a wide parameter, and the message carries `arg0=`/`arg1=`;
- return values use the typed helper selected from the method descriptor, and a
  `return-void` keeps the plain `exit` label;
- an object-returning method logs every return path through the object helper;
- the selected log level is present in every helper method;
- field logging coexists with entry/exit without register overlap;
- disabling all directions is rejected;
- a second run refuses the already patched APK.

`LogInjectorRegisterTest` also loads the checked-in Smali fixtures under
`app/src/test/resources/loginjection/`. It passes both original source and actual
`patchClass` output through the vendored `smaliFlexLexer`, `smaliParser`,
`smaliTreeWalker` and `DexBuilder`, writes DEX bytes and inspects the resulting
instructions. The cases cover entry/exit destinations at `v255` and beyond,
every typed field helper including a wide copy into `v255`/`v256`, combined
scratch windows, shifted compact operands, explicit and implicit parameter
aliases, mixed ranges, wide/array parameter counts, constructor entry and field
paths, and unchanged rejected methods. An APK pipeline fixture checks skip
accounting through disassembly, patch assembly and merge.

Both suites are green on the branch (`:app:testFullDebugUnitTest --tests
"io.github.abdurazaaqmohammed.feature.apk.loginjection.*"`, 38 tests), and
`:app:assembleFullDebug` builds.

Device check on a realme C63 (Android 16): a minimal demo APK with `add(int,
int)`, `twice(long)`, `name(String)` and an `onCreate` was injected from the
dialog with **Arguments**, **Return values** and **Warn** selected. After
installing the autosigned `demo_logged.apk` and launching it, logcat showed the
full chain at `W` priority:

```
W MP/MainActivity: -><init>()
W MP/MainActivity: -><init>() exit
W MP/MainActivity: ->onCreate(android.os.Bundle)
W MP/MainActivity: ->onCreate(android.os.Bundle) arg0=null
W MP/MainActivity: ->add(int, int)
W MP/MainActivity: ->add(int, int) arg0=20
W MP/MainActivity: ->add(int, int) arg1=22
W MP/MainActivity: ->add(int, int) return=42
W MP/MainActivity: ->twice(long)
W MP/MainActivity: ->twice(long) arg0=21
W MP/MainActivity: ->twice(long) return=42
W MP/MainActivity: ->name(java.lang.String)
W MP/MainActivity: ->name(java.lang.String) arg0=box
W MP/MainActivity: ->name(java.lang.String) return=box
W MP/MainActivity: ->onCreate(android.os.Bundle) exit
```

The autosigned output used the app's own debug certificate, so the earlier
build-signed copy had to be uninstalled before the logged one would install.

## Limits

- `.registers` methods are skipped by design.
- Methods requiring parameter opcode widening/remapping, explicit parameter
  aliases, mixed register ranges and ambiguous constructors are skipped; the
  engine does not perform register allocation or constructor control-flow analysis.
- Arrays log their identity string, not their contents.
- Argument and return values are appended through `String.valueOf` for objects;
  booleans and chars appear as numbers because no boxing helper is generated.
- Reads inside a try block keep their log call inside the same protected range;
  an exception thrown by `Log.d` itself would be caught by the app handler.
- Methods without debug info still work: the injection point is derived from
  the Smali directives, not from line tables.
- Very large APKs take time proportional to the number of affected classes; the
  scan pass reports the count before anything is written.
