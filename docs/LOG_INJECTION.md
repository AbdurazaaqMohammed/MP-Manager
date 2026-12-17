# Log Injection

Entry, exit, parameter, return-value and field-access logging for APK methods, in
the same family as MT Manager's log injection. The patch rewrites each selected
method in memory with dexlib2. The patch adds a call at the start of the method.
The patch optionally logs each parameter. The patch adds lines before every normal
return, optionally with the returned value. The patch adds lines around field
reads and writes. The patch writes the full DEX through DexPool. The running app
prints the accesses to logcat. The dialog chooses the `android.util.Log` priority.
The engine bakes the priority into the generated helper.

## Entry point

`Log injection` appears in the APK "more" menu (`ApkMoreMenuOrder.LOG_INJECT`,
icon `code_24px`). The flow is scan first, options second, patch third:

1. `LogInjector.scan` counts candidate classes, methods and DEX files without
   writing anything. Register and constructor safety checks run when patching.
   The scan is an upper bound. The scan does not promise that the engine
   patches every method.
2. The dialog shows the counts and seven switches.
3. `LogInjector.inject` writes `name_logged.apk` next to the input and the
   normal autosign setting applies.

## What gets injected

Every selected method receives three instructions at its entry:

```
const-string/jumbo vX, "MP/ClassName"
const-string/jumbo vY, "->method(int, java.lang.String)"
invoke-static {vX, vY}, Lmpmanager/inject/AutoLog;->d(Ljava/lang/String;Ljava/lang/String;)V
```

The engine uses `invoke-static` when every register fits in v0 through v15.
The engine uses `invoke-static/range` when a register is above v15.

With exit logging on, the same three-instruction block is also placed before
every `return*` instruction in the method:

```
const-string/jumbo vZ, "MP/ClassName"
const-string/jumbo vW, "->method(int, java.lang.String) exit"
invoke-static {vZ, vW}, Lmpmanager/inject/AutoLog;->d(Ljava/lang/String;Ljava/lang/String;)V
return v0
```

Catch handlers are protected. The engine does not insert an exit block at a
handler start. The DEX verifier requires a handler to start with
`move-exception`. Returns reached by a normal path are always instrumented.
The rule includes multiple return sites in one method.

Field logging is opt-in and works on the four access families:

```
iget vA, vB, Lowner;->name:T      # read, logged after the load
iput vA, vB, Lowner;->name:T      # write, logged before the store
sget vA, Lowner;->name:T          # static read, logged after the load
sput vA, Lowner;->name:T          # static write, logged before the store
```

The engine passes the access register directly to the typed helper when the
direct form fits. The engine copies the register to a scratch register only
when the direct form does not fit. The message names the field:

```
field com.example.Sample.count:int = 42
field com.example.Sample.name:java.lang.String = box
field com.example.Sample.total:long = 6767
```

The value passes to a typed helper. Use `i` for int-like types. Use `j` for
long. Use `f` for float. Use `x` for double. Use `l` for object/array types.
Primitives are not boxed. Arrays print their identity string (`[I@...`), not
their contents.

Parameter and return-value logging reuse the same typed helpers:

```
->Sample.add(int, int) arg0=41
->Sample.add(int, int) arg1=1
->Sample.add(int, int) return=42
```

Parameter values pass directly from their parameter registers right after the
entry log. `this` is not logged. Each argument gets its own line, numbered in
declaration order. Return values pass directly from the return register. A
`return-void` keeps the plain `... exit` line. Primitive wrappers are not used.
A boolean prints as `1` or `0`. A char prints as its integer code. An object
or array passes through `String.valueOf`. These switches default off. An
instrumented app logs exactly what it did before unless values are requested.

The tag is `MP/` plus the simple class name, truncated to 23 characters so it
stays legal on older devices. The message is the method name plus pretty-printed
parameter types; array types get `[]` suffixes and inner classes use `.` instead
of `$`.

Constructor entry logging follows the one direct super/this constructor call
whose receiver is `p0` (including `/range`). Calls that initialize other objects
do not move this anchor. Constructors with aliased receivers or multiple possible
initialization calls are skipped. The supported prefix must be straight-line
code that does not use or alias `p0` before that call. A field log before this
initialization skips the entire constructor. The skip avoids passing an
uninitialized value to the helper.
Static initializers are opt-in because they run during class loading and can
flood the log.

The engine reads the register count from the method implementation. The engine
grows the register count by the scratch window size. Growing the count shifts
the parameter window. Methods are patched only after the checks below succeed.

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

Set `Options.logEntry = false` to turn off entry logging. The dialog keeps
entry on. The engine supports exit-only patches for other callers.

## Register safety

The patch adds one shared scratch window to each patched method. The window
needs two registers for the tag and the message. A copied wide value needs two
more registers. The engine grows the window to four registers only for a copied
value. All sites of one method share the window.

Before changing a method, the engine checks:

- The total register count must fit the DEX limit of 65535. The check includes
  the receiver and both words of each non-array `long`/`double` parameter.
- `const-string/jumbo` destinations must fit in 8 bits (`v0` through `v255`).
  Jumbo widens the string index only. A wide copied value may start at `v255`.
  The implicit high word then occupies `v256`.
- The engine shifts every register operand at or above the old locals count.
  The shift amount is the scratch window size. The engine widens an operand
  only when a wider encoding exists. `move/from16` forms and `const/16` cover
  many operands. Invoke-range forms cover consecutive invoke operands.
- A method stays unchanged when no wider encoding exists for a shifted
  operand. A conditional register above `v15` is one example. A field register
  above `v15` is another example.
- A `/range` spanning locals and parameters stays unchanged. The scratch
  registers would enter the range and change the argument words.
- The engine rejects a method when a conditional branch exceeds the signed
  16-bit offset after insertion. The builder widens `goto` forms automatically.
  The builder does not widen conditional branches.

Unsupported methods remain unchanged while other methods can be patched. Each
skip logs the class, signature and reason; `Result.methodsSkipped` and the final
dialog report the total. A run that skips every candidate fails without writing
an output APK. Exit and field site counts include only inserted logging calls.

## Helper class

The engine builds `Lmpmanager/inject/AutoLog` once per run.
The engine interns the helper into the first patched DEX.
By default, `AutoLog` extends `java.lang.Thread`.
`AutoLog` queues entries in a bounded background queue.
The queue holds a maximum of 4096 entries.
Each entry holds a timestamp, a tag, and a message.
`AutoLog` formats the timestamps.
`AutoLog` writes `.log` files asynchronously.
An `8 KiB` `BufferedOutputStream` buffers the writes.
The default path is `[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log`.
The helper uses `getExternalFilesDir("mp_logs")` as the first fallback.
The helper uses `getFilesDir()/mp_logs` as the second fallback.
The helper tries direct legacy paths last.
The helper calls `ActivityThread.currentApplication()` for the fallbacks.
The fallbacks apply on Android 11 and later versions.
`AutoLog` also forwards each call to `Log.<level>`.
The `OUTPUT_FILE_ONLY` mode omits the `android.util.Log` call.
The `OUTPUT_LOGCAT_ONLY` mode builds a lightweight `Object` wrapper.
The wrapper uses only `android.util.Log` calls.

The result APK has no dependency on MP Manager at runtime.
The engine checks the class name before patching.
A run on an injected APK refuses new calls.
The refusal keeps the operation idempotent per class.

## Pipeline

The engine uses the in-memory patch primitives:

1. Enumerate `classes*.dex` (sorted by number) inside the APK.
2. Load each DEX with dexlib2 and count eligible methods.
3. Rewrite each candidate class in memory with `MutableMethodImplementation`.
4. Intern each class into a `DexPool`. Intern untouched classes unchanged.
5. Intern the helper into the first patched DEX only.
6. Write the pool to an in-memory DEX. Preserve the original DEX when a
   conditional branch overflows during the write.
7. Replace the DEX entries with `ApkZipAlignUtil.rebuildApk`, which keeps the
   zip structure, alignment and other entries untouched.
8. Delete the scratch directory.

The engine runs DEX tasks on a bounded pool when the heap allows. A byte
budget caps the total size of DEX files in flight. Low-memory hosts keep the
sequential path. One task claims the helper slot. An overflow releases the
claim for a later DEX or a redo pass.

In-memory rewriting is deliberate. No Smali file is written to disk. No Smali
parser runs. The builder recomputes try/catch ranges and `goto` widths. The
writer promotes string references to jumbo form when the index needs it. The
engine emits jumbo strings for injected constants directly.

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
- field reads insert the typed helper after `iget`/`sget`;
- field writes insert the typed helper before `iput`/`sput`;
- the field name is in the prefix;
- object, long and static-wide sites pick the matching helper;
- parameter values pass from `pN` registers through the matching typed helper;
- a wide parameter uses the wide helper;
- the message carries `arg0=` and `arg1=`;
- return values use the typed helper selected from the method descriptor, and a
  `return-void` keeps the plain `exit` label;
- an object-returning method logs every return path through the object helper;
- the selected log level is present in every helper method;
- field logging coexists with entry/exit without register overlap;
- disabling all directions is rejected;
- a second run refuses the already patched APK.

`LogInjectorRegisterTest` also loads the checked-in Smali fixtures under
`app/src/test/resources/loginjection/`. The test assembles each fixture to DEX
bytes. The test patches the class in memory with `patchClassDef`. The test
serializes the result through `DexPool` and inspects the instructions. The
cases cover entry and exit destinations at `v255` and beyond. The cases cover
every typed field helper. One case uses a wide copy into `v255` and `v256`.
The cases cover combined scratch windows and shifted operands with widening.
The cases cover mixed ranges and wide/array parameter counts. The cases cover
constructor entry and field paths. The cases cover branch offset limits and
unchanged rejected methods. An APK pipeline fixture checks skip accounting
through the in-memory patch and the pool write.

`LogInjectorTest` and `LogInjectorRegisterTest` pass together in the Lite unit
test task with 39 tests. `:app:assembleLiteDebug` builds. The Android test APK
also builds with `:app:assembleLiteDebugAndroidTest`.

Device check on a realme C63 (Android 16). A minimal demo APK has `add(int,
int)`, `twice(long)`, `name(String)` and an `onCreate` method. The dialog
injected the demo with **Arguments**, **Return values** and **Warn** selected.
After installation and launch, logcat showed the full chain at `W` priority:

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

The autosigned output used the app debug certificate. The earlier
build-signed copy needed uninstallation before the logged copy.

Emulator check on API 37: a one-class demo APK was injected with arguments,
return values and field logging on. The demo has a counter field, a branching
method, a try/catch method and a 14-locals method. JVM injection took 169 ms
with zero skipped methods. After installation and launch, logcat showed the
constructor, parameter, return and field lines. The try/catch handler exit line
appeared after the caught exception. The demo process stayed alive.

NOTE: The 47 MB LiteDebug APK injected with all switches on in about 21 s on
the desktop JVM. The measurement is scan plus patch with the reused selection.
The dialog reuses the scan selection for the patch pass. The same parallel
output was installed on the API 37 emulator and launched without a crash.

## Limits

- Methods stay unchanged when a shifted operand has no wider encoding.
  Conditional branch and field registers above `v15` are examples.
- Methods stay unchanged when a range spans the locals/parameters boundary.
- Methods stay unchanged when a conditional branch exceeds its signed offset.
- Arrays log their identity string, not their contents.
- Objects pass through `String.valueOf` for arguments and return values.
  Booleans and chars appear as numbers. No boxing helper is generated.
- Reads inside a try block keep their log call in the protected range. An
  exception from `Log.d` itself goes to the app handler.
- Methods without debug info still work. The engine derives each injection
  point from the instruction list, not from line tables.
- NOTE: DexPool rewrites each patched DEX in full. Unpatched DEX files keep
  their original bytes. Do not expect MT Manager rewrite speed on huge APKs.
