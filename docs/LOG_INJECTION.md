# Log Injection

Entry and exit logging for APK methods, in the same family as MT Manager's log
injection. The patch adds a call at the start of selected methods and, optionally,
before every normal return, then reassembles the DEX, so the running app prints
one line per entry and per exit to logcat.

## Entry point

`Log injection` appears in the APK "more" menu (`ApkMoreMenuOrder.LOG_INJECT`,
icon `code_24px`). The flow is scan first, options second, patch third:

1. `LogInjector.scan` counts eligible classes, methods and DEX files without
   writing anything.
2. The dialog shows the counts and five switches.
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

The tag is `MP/` plus the simple class name, truncated to 23 characters so it
stays legal on older devices. The message is the method name plus pretty-printed
parameter types; array types get `[]` suffixes and inner classes use `.` instead
of `$`.

Constructors are instrumented after their `invoke-direct {p0}, ...-><init>`
call, not before it. An object cannot log before its superclass constructor has
run, and the verifier rejects reads of an uninitialized `this` in some shapes.
Static initializers are opt-in because they run during class loading and can
flood the log.

Methods with a `.registers` directive are skipped. Growing a `.registers` count
would shift the parameter mapping, so only `.locals` methods are patched; the
assembler recomputes parameter registers from the declarations either way.

The filter switches:

| Switch | Default | Effect |
| --- | --- | --- |
| Log constructors | on | Include `<init>` |
| Log static initializers | off | Include `<clinit>` |
| Skip platform and library packages | on | Drop `android/`, `androidx/`, `kotlin/`, `java/`, Google, OkHttp, Apache, BouncyCastle, reandroid and other framework prefixes |
| Include synthetic and bridge methods | off | Include compiler-generated methods and bridges |
| Log method exits | on | Add the same log call before every `return*` |

Entry logging can be turned off by setting `Options.logEntry = false` (the
dialog keeps entry on; the engine supports exit-only patches for callers that
want them).

## Register safety

The patch appends locals instead of guessing free registers. A method that
declares `.locals N` is rewritten to `.locals N+2` for entry logging and
`.locals N+4` when both entry and exit logging are on. Entry uses `vN` and
`vN+1`; exit uses `vN+2` and `vN+3`, which exist only after the entry pair.

The exit registers are fresh locals that no existing instruction writes or
reads, so writing them immediately before any return cannot clobber a live
value, and the verifier already sees them as uninitialized above the old local
range. Returns are inserted bottom-up so earlier line indices stay valid.
Parameter references use `pN` in Smali, so growing the local range never aliases
`p0`. This matches the invariant used by
[Almavj/android-instrument](https://github.com/Almavj/android-instrument)
(`smali_utils.py`): the new locals always sit above the existing local range.

`const-string/jumbo` plus `invoke-static/range` are used because a plain
`const-string` needs a string index below 65536 and a non-range invoke caps out
at five register arguments; neither limit matters here.

## Helper class

`Lmpmanager/inject/AutoLog` is assembled from Smali and merged into the first
patched DEX. It contains a private constructor and one static method:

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
   the entry anchor and, with exit logging on, three lines before every
   eligible return.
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
- disabling both directions is rejected;
- a second run refuses the already patched APK.

The emulator smoke test pulls a real APK, injects, signs, installs, and checks
that the `MP/` lines appear in logcat, including `exit` lines for methods that
return.

## Limits

- Field read/write logging is not implemented; method entry and exit are.
- `.registers` methods are skipped by design.
- Methods without debug info still work: the injection point is derived from
  the Smali directives, not from line tables.
- Very large APKs take time proportional to the number of affected classes; the
  scan pass reports the count before anything is written.
