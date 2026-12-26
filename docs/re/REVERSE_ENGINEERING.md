# Reverse engineering tools

Class-file editing, method log injection, Xposed patching and Jiagu unpacking.
Consolidates JASM.md, LOG_INJECTION.md, XPOSED_PATCHER.md and jiagu-unpacker.md.

## Jasm — class-file browsing, disassembly and constant editing

Opening a JVM `.class` file shows the class summary. **Bytecode** and **Edit
method body** are in the toolbar. **Edit annotations** is in the overflow menu.

`ClassFileParser` reads the class header, constant pool, fields, methods and
attribute names without third-party code. It rejects malformed input and files
above 64 MiB. `BytecodeDisassembler` uses ASM 9.8 Textifier/TraceClassVisitor with
frames omitted. A budget shared by every nested Textifier counts model characters
and nodes **during visitation**. Visiting stops on exhaustion. The result
carries a truncation marker rather than an invented total. The hard maximum is
256 Ki characters plus the marker. ConstantDynamic text and excessive annotation
nesting stop the listing conservatively. Both viewers copy at most 65,536 UTF-16
units without splitting a surrogate pair. Share writes the listing to a unique
private cache file off the main thread. It sends a granted FileProvider URI using
the existing `.provider`. The Intent carries no listing text.

### Method format and supported saves

The method picker opens a bounded monospace editor:

```text
.method answer ()I
    .locals 0
    .stack 1
    iconst_1
    ireturn
.end method
```

Integer, long, float, double and quoted String constant substitutions of the
**same verifier type** are supported. Switch methods keep their exact lines:

```text
    tableswitch L3 0 2 L0 L1 L2
    lookupswitch L3 10:L0 100:L1 1000:L2
```

The parser preserves `#` inside quoted strings, escapes and UTF-16 code units; `#`
outside a string begins a comment. `invokedynamic` has an editable text form: one
line carries the call-site name, descriptor, bootstrap handle and arguments.
Handles render as `handle(kind,owner.name desc)`, field handles as
`handle(getfield,owner.name:desc)`, types as `type(desc)`. Kinds are `getfield`,
`getstatic`, `putfield`, `putstatic`, `invokevirtual`, `invokestatic`,
`invokespecial`, `newinvokespecial`, `invokeinterface`, with an optional `|itf`
suffix. Bootstrap arguments are limited to 64; `ConstantDynamic` stays read-only.
Editing a call site may change constant content only. The name, descriptor, handle
kind and each argument's verifier class must stay the same.

Reject structural edits before writing: instruction insertion/removal, branch
target changes, calls, types, handlers, `.locals` and `.stack` must stay unchanged.
Switch cases may not be added, removed, reordered or retargeted; a switch above
4,096 cases stays read-only. Abstract and native methods stay read-only. Method
text above 256 Ki characters is read-only.

`ClassAssembler` retains the original labels, stack-map frames, max values,
exception handlers and debug metadata. ASM relocates offsets when a constant
instruction changes width. The reader-backed writer copies unrelated method
attributes directly — no hierarchy lookup, COMPUTE_FRAMES or Object fallback. A
re-read/instruction-count check catches emission damage; it is not JVM verification.

First save keeps `name.class.bak`. Bytes go to a unique sibling temporary file and
replace the source atomically when supported. When the class came from an archive
entry, finishing the class viewer returns the staged copy. The opener can then
offer to replace the entry.

### Access flags

**Edit access flags** lists the class header, every field and every method in
declaration order. Tapping a row opens a checkbox dialog for that one target; OK
rewrites the class file. Only flags that leave existing code and register use
untouched are editable:

| Target | Editable |
| --- | --- |
| Class | `public`, `final`, `synthetic` |
| Field | `public`/`private`/`protected`, `volatile`, `transient`, `synthetic` |
| Method | `public`/`private`/`protected`, `final`, `synchronized`, `bridge`, `varargs`, `strictfp`, `synthetic` |

Preserve `static`, `abstract` and `native` unchanged: clearing or setting them
changes register layout or whether a `Code` attribute exists. Accept at most one
visibility flag; the dialog clears the other two and the engine rejects a
conflicting set. `ClassAccessEditor` merges the requested bits through the target's
editable mask. It uses the reader-backed `ClassWriter`. It re-reads the emitted
bytes before writing; a mismatch aborts without touching the file.

### Annotation editing

**Edit annotations** lists class, field and method annotations from ASM tree nodes
in declaration order. Scalar elements are editable: byte, short, int, long, float,
double, boolean, char, String and class literals. These use the same text form the
listing shows (`type(descriptor)` for class literals, `'x'` or `'\uxxxx'` for
char). Arrays, enum constants and nested annotations stay read-only. Elements of
a descriptor that appears more than once on the same member stay read-only.
Read-only rows carry a reason in their content description.

Saving re-reads the class with ASM. It matches the call site and the annotation
descriptor plus visibility. It replaces only the named element. A re-read before
commit checks the new value and element count. First save keeps `name.class.bak` at
the original bytes; later saves do not overwrite it.

### Archive entries and write-back

Tapping a `.class` entry in the archive browser stages it to a cache file. It opens
the viewer with the container path and entry name. When the viewer finishes after a
save it returns the staged file to the opener. The opener shows the usual
file-modified prompt and replaces the entry when the container is zip-family. APKs
keep the archive flow's signing options. Read-only containers (7z, rar, tar) report that
they are not writable in place. A plain `.class` file saves in place. The one-time
`.bak` stays beside the staged copy, not inside the archive.

### Jasm tests

`BytecodeDisassemblerTest`, `ClassAssemblerTest`, `ClassMethodDraftTest`,
`ClassAccessEditorTest`, `ClassAnnotationEditorTest`, `ClassArchiveEditSessionTest`
and the instrumented write-back/editor/share suites cover listings and round
trips. They cover unsafe-edit rejection, read-only limits, save/discard baselines
and write-back gating. Dependencies: `org.ow2.asm:asm`, `asm-tree`, `asm-util` **9.8**,
BSD-3-Clause.

## Log injection

Entry, exit, parameter, return-value and field-access logging for APK methods. The
patch rewrites each selected method in memory with dexlib2 and writes the full DEX
through DexPool. The running app prints accesses to logcat. **Log injection**
appears in the APK "more" menu (`ApkMoreMenuOrder.LOG_INJECT`, icon `code_24px`).
The flow is scan first, options second, patch third. `LogInjector.scan` counts
candidates without writing. The dialog shows the counts and switches.
`LogInjector.inject` writes `name_logged.apk` next to the input under the normal
autosign setting.

### What gets injected

Every selected method receives three instructions at its entry:

```
const-string/jumbo vX, "MP/ClassName"
const-string/jumbo vY, "->method(int, java.lang.String)"
invoke-static {vX, vY}, Lmpmanager/inject/AutoLog;->d(Ljava/lang/String;Ljava/lang/String;)V
```

Use `invoke-static` when every register fits in v0 through v15; use
`invoke-static/range` above v15. With exit logging on, place the same block before
every `return*` with an ` exit` suffix. Never insert an exit block at a handler
start; the DEX verifier requires a handler to start with `move-exception`.

Field logging is opt-in on `iget`/`iput`/`sget`/`sput`. Log a read after the load
and a write before the store. Name the field
(`field com.example.Sample.count:int = 42`). The value passes to a typed helper.
Use `i` for int-like types, `j` for long, `f` for float, `x` for double, and `l`
for object/array types. Primitives are not boxed; arrays print their identity string.

Parameter and return-value logging reuse the same helpers
(`->Sample.add(int, int) arg0=41`, `... return=42`). Parameter values pass from
their registers right after the entry log; `this` is not logged. A `return-void`
keeps the plain `... exit` line. A boolean prints as `1` or `0`; a char prints as
its integer code; an object passes through `String.valueOf`.

The tag is `MP/` plus the simple class name, truncated to 23 characters. The
message is the method name plus pretty-printed parameter types. It carries `[]`
suffixes for arrays and `.` instead of `$` for inner classes.

Constructor entry logging follows the one direct super/this constructor call whose
receiver is `p0` (including `/range`). Skip constructors with aliased receivers or
multiple possible initialization calls. Skip the constructor when a field log
lands before the anchor call. Static initializers are opt-in because they can flood
the log.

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

Set `Options.logEntry = false` to turn off entry logging; the engine supports
exit-only patches for other callers.

### Register safety

The patch adds one shared scratch window to each patched method. Two registers hold
tag and message; two more hold only a copied wide value. Before changing a method:

- The total register count must fit the DEX limit of 65535. This includes the
  receiver and both words of each non-array `long`/`double` parameter.
- `const-string/jumbo` destinations must fit in 8 bits (`v0` through `v255`). A
  wide copied value may start at `v255` with the implicit high word at `v256`.
- Shift every register operand at or above the old locals count by the scratch
  window size. Widen an operand only when a wider encoding exists (`move/from16`,
  `const/16`, invoke-range forms). A method stays unchanged when no wider encoding
  exists for a shifted operand. A conditional or field register above `v15` is an
  example.
- A `/range` spanning locals and parameters stays unchanged; the scratch registers
  would enter the range and change the argument words.
- Reject a method when a conditional branch exceeds the signed 16-bit offset after
  insertion. The builder widens `goto` forms automatically but not conditional
  branches.

Unsupported methods remain unchanged while other methods can be patched. Each skip
logs the class, signature and reason; `Result.methodsSkipped` and the final dialog
report the total. A run that skips every candidate fails without writing an output
APK.

### Helper class

The engine builds `Lmpmanager/inject/AutoLog` once per run and interns it into the
first patched DEX. By default `AutoLog` extends `java.lang.Thread` and queues
entries in a bounded background queue (maximum 4096 entries). It writes `.log`
files asynchronously through an 8 KiB `BufferedOutputStream`. The default path is
`[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log`. It falls back to
`getExternalFilesDir("mp_logs")` then `getFilesDir()/mp_logs` on Android 11+.
`AutoLog` also forwards each call to `Log.<level>`. `OUTPUT_FILE_ONLY` omits the
logcat call. `OUTPUT_LOGCAT_ONLY` builds a lightweight wrapper using only
`android.util.Log`. The result APK has no dependency on MP Manager at runtime. A
run on an already-injected APK refuses new calls, keeping the operation idempotent
per class.

### Pipeline

1. Enumerate `classes*.dex` (sorted by number) inside the APK.
2. Load each DEX with dexlib2 and count eligible methods.
3. Rewrite each candidate class in memory with `MutableMethodImplementation`.
4. Intern each class into a `DexPool`; intern untouched classes unchanged.
5. Intern the helper into the first patched DEX only.
6. Write the pool to an in-memory DEX. Preserve the original DEX when a conditional
   branch overflows during the write.
7. Replace the DEX entries with `ApkZipAlignUtil.rebuildApk`, which keeps the zip
   structure, alignment and other entries untouched.
8. Delete the scratch directory.

Run DEX tasks on a bounded pool when the heap allows; a byte budget caps DEX bytes
in flight. In-memory rewriting is deliberate: no Smali file is written to disk and
no Smali parser runs. The builder recomputes try/catch ranges and `goto` widths and
emits jumbo strings for injected constants.

Filter logcat by tag prefix: `adb logcat -s "MP/*" -v brief` (or `tag:MP/` in a
logcat viewer).

### Log injection verification and limits

`LogInjectorTest` builds small DEX fixtures at test time. It asserts scan counts,
entry block shape and constructor injection after the super call. It asserts
try/catch preservation and exit blocks before every normal return. It asserts
entry-only/exit-only modes, typed field helpers, parameter and return values, and
the baked log level. It asserts rejection of all-disabled directions and refusal of
a second run. `LogInjectorRegisterTest` assembles the Smali fixtures under
`app/src/test/resources/loginjection/` to DEX. It patches with `patchClassDef`,
serializes through `DexPool` and inspects instructions. Coverage includes `v255`
and beyond, every typed helper, wide copies into `v255`/`v256`, widening and
constructor paths. It also covers branch offset limits and skip accounting.

Limits: methods stay unchanged when a shifted operand has no wider encoding. They
also stay unchanged when a range spans the locals/parameters boundary. They also
stay unchanged when a conditional branch exceeds its signed offset. Arrays log identity strings. Reads inside a try block keep
their log call in the protected range. Methods without debug info still work.
DexPool rewrites each patched DEX in full; unpatched DEX files keep their original
bytes. Do not expect MT Manager rewrite speed on huge APKs.

## Xposed patcher (LSPatch integrated mode)

MP-Manager embeds the [JingMatrix/LSPatch](https://github.com/JingMatrix/LSPatch)
fork (`LSPatch-master/`) as its integrated-mode Xposed patcher engine. The entry
sits in the APK dialog's "Xposed patcher" item. It patches an APK with Xposed
modules baked in, so the result runs standalone without a manager app. The engine
runs **in-process** on-device.

> **Note:** `LSPatch-master/` is not included in this repository. Only prebuilt
> artifacts are tracked: `app/libs/lspatch-patcher.jar`,
> `app/libs/patcher-common.jar`, `app/src/full/assets/lspatch/…`. Fetch the
> source to rebuild them.
>
> ```bash
> git clone --recursive https://github.com/JingMatrix/LSPatch LSPatch-master
> ```

`tools/build-lspatch-artifacts.sh` fails immediately if the tree is missing.

The NPatch engine has been removed: the `top/nkbe/npatch/**` classes, its loader
assets and `tools/build-npatch-artifacts.sh` are gone. The shared vendored classes
both engines link against live on in `app/libs/patcher-common.jar`. These are the
aXML manifest editor and the NeoApk signer.

The user's MP-Manager signing key (Sign Settings) is **handed to the engine**.
`SignWrapper.exportKey` writes it into a keystore the engine reads. The keystore
type is `KeyStore.getDefaultType()`, with a BKS fallback. The engine signs its
output in place with it. When "Auto Sign" is unchecked the engine's built-in
keystore is used instead. Never re-sign a patcher output with apksig afterwards.
LSPatch *data-multiplexes* its APKs: unchanged entries are links into the stored
nested origin APK. Any zip re-serialization materializes those links and roughly
doubles the file size.

### What lives where

| Artifact | Purpose |
|---|---|
| `LSPatch-master/` | JingMatrix LSPatch source tree (master, 2026-10-27). `core/` = JingMatrix/LSPosed clone with its own submodules. No git metadata: the build script seeds a throwaway repo in the build copy. |
| `app/libs/lspatch-patcher.jar` | LSPatch patcher engine classes. Keeps `org/lsposed/**` and `com/android/tools/build/apkzlib/**`; everything else is excluded. |
| `app/libs/patcher-common.jar` | Shared vendored classes: `com/wind/meditor/**` + `pxb/android/**` (aXML manifest editor) and `top/nkbe/nza/**` (NeoApk raw-file V2/V3 signer). gson / jcommander / commons-io / bcprov come from MP-Manager; kotlin-stdlib is pinned for NeoApk's Kotlin 2.4.20 bytecode. |
| `app/src/full/assets/lspatch/…` | Loader runtime: `loader.dex` (unminified), `metaloader.dex`, `so/<abi>/liblspatch.so` (4 ABIs). The built-in keystore goes to the zip root as `assets/keystore`, matching `KeystoreSpec.builtIn()`. |
| `app/src/full/assets/public.xml` | Android framework attribute-ID table used by the vendored manifest editor. Without it, injected attributes can get resource-id `-1` and patched APKs fail to parse on Android 9/10+ package parsers. |
| `app/src/full/java/.../XposedPatcherDialogs.java` | UI; "Xposed patcher" entry in the APK info dialog's "More" list (menu id `"npatch"` in `ApkMoreMenuOrder` — the id is persisted in user prefs, so it stays). |
| `tools/build-lspatch-artifacts.sh` | Rebuilds the LSPatch artifacts from `LSPatch-master`. |

The engine loads its runtime resources via
`getClass().getClassLoader().getResourceAsStream("assets/…")`. On Android this
reads entries straight out of the host APK's zip. Keep the assets at those exact
zip paths, which placing them in `app/src/full/assets/` does.

### How a patch runs

`XposedPatcherDialogs.startPatch()` resolves the user's signing key first
(`SignWrapper.requireAuth`, UI thread, may password-prompt). It exports the key to
cache (`SignWrapper.exportKey`). It then runs the engine with
`-k <exported keystore>` on a worker thread. The engine signs in place (V2 via its
apkzlib `SigningExtension`),
preserving the multiplexed layout. The exported keystore lives in the app-private
cache and is deleted on exit. The engine writes `<name>-<verCode>-lspatched.apk`
into the output directory. The dialog picks the newest and normalizes the name
(dedup with `_2`, `_3`…).

### Updating LSPatch

Fetch or refresh the source, including core's own submodules:

```bash
git clone --recursive https://github.com/JingMatrix/LSPatch LSPatch-master
```

If you re-clone `core`, remember its own submodules. Otherwise the build fails.
Expect `cannot find symbol` in `core/external/apache/local/MemberUtilsX.java`.
Expect `package com.android.tools.build.apkzlib…` errors too.

Re-apply the local source patches:

1. **`build.gradle.kts` (root)** — make the CMake define a real string literal:
   `"-DVERSION_NAME=\"${verName}\""`. Upstream's `"-DVERSION_NAME='\"$verName\"'"'`
   loses its quotes. AGP invokes cmake without a shell. CMake strips
   quotes from `-D` values.
2. **`core/native/include/common/config.h`** — stringify the incoming value so
   either form works:

   ```cpp
   #define LSPATCH_STR2(x) #x
   #define LSPATCH_STR(x) LSPATCH_STR2(x)
   const char *const kVersionName = LSPATCH_STR(VERSION_NAME);
   ```

   If a future upstream fixes either side, theirs wins.

Rebuild:

```bash
JAVA_HOME="<jdk-21+>" bash tools/build-lspatch-artifacts.sh
```

The script mirrors the tree to `C:\lspatch-build\LSPatch-master`. It syncs with a
**delete + `cp -r` pass and a file-count check**; OneDrive placeholders make
robocopy skip files. The path must be **space-free**; clang splits the unquoted
`-Wl,--thinlto-cache-dir=<path>`. It seeds a minimal git repo there. The build
reads its version via JGit and NPEs without `.git`. It runs `:jar:buildRelease`
(chaining the loader/so copy tasks). It repackages the fat jar to
`app/libs/lspatch-patcher.jar`. It copies the 4-ABI loader assets + `keystore`
into `app/src/full/assets/lspatch/`.

If classes were added or renamed upstream, do these checks. Extend `keep_prefixes`
in `tools/build-lspatch-artifacts.sh` for the slim jar. Rebuild `patcher-common.jar`
from updated `com/wind/**` + `pxb/**` sources if upstream changes them. Re-check the
dependency pins in `app/build.gradle`: `kotlin-stdlib` ≥ NeoApk's Kotlin; gson /
jcommander / commons-io / bcprov must stay.

### APK data multiplexing

The APK dialog's "Multiplex APK (deduplicate)" entry runs MP-Manager's own
`ApkDataMultiplexer` (full flavor). It detects the stored embedded APK. The probe
list is `assets/lspatch/origin.apk`, `assets/npatch/origin.apk` and
`assets/base.apk`. The last resort is the largest stored ZIP entry whose central
directory parses. For every outer
entry byte-identical to an entry inside the host blob, it drops the outer local
header + data. It repoints the central-directory offset at the matching local
header inside the blob. Keep the `assets/npatch/origin.apk` probe so standalone
NPatch Manager outputs still multiplex. Copy the host bytes verbatim and re-align
them to 4096. Pad the entry region to 4096 before the central directory. Then the
raw-file V2/V3 signer (NeoApk) can sign the result in place. That is the only
signing that preserves the multiplexed layout. Never redirect entries that need page alignment (`lib/*.so`,
`resources.arsc`, stored `assets/*.so`); only re-align them. Works on materialized
and already-multiplexed outputs.

### Full / lite build variants

The engine is large (~4 MB of assets + classes). The app ships in two flavors.
**Full** bundles the engine and **lite** has no engine. In lite, tapping "Xposed
patcher" explains that the feature needs the full version. "Multiplex APK" still
works. The seam is `features/apk/XposedPatcherLauncher`, which exists in both
`src/full` and `src/lite` with the same signature. Builds: `./gradlew
:app:assembleFullDebug` / `:app:assembleLiteDebug` (release: `assembleFullRelease`
/ `assembleLiteRelease`).

### Build environment and limitations

- JDK 21+. The vendored jar is Java-21 bytecode. `gradle/gradle-daemon-jvm.properties`
  pins the daemon to JDK 25 because javac 17 cannot read Java-21 class files.
- Android SDK with accepted licenses. AGP auto-installs NDK 29.0.13846066 and
  CMake 3.31.6 on the first engine build. Network access for the first Gradle run.
- Patched apps require **Android 9+** (the manifest gets `minSdkVersion=28`).
- Integrated mode only: no manager mode, no keystore choice — the final signature
  always comes from MP-Manager's Sign Settings.
- Signature bypass levels 0–3 (level 3 instruments raw syscalls and can be
  detected — LSPatch docs recommend 2).
- The engine loads `assets/public.xml`, the keystore and the loader assets via the
  classloader. Those files **must** stay in `app/src/full/assets/` at their exact
  paths.
- LSPatch's loader mmaps its native lib straight out of the patched APK. Those
  entries must be stored uncompressed **and** 4096-aligned (`Z_FILE_OPTIONS`
  handles that). If any flow re-serializes such an APK, `ApkZipAlignUtil.alignFor`
  (apkkit module) keeps `assets/**/*.so` and `origin.apk` aligned too. Do not
  narrow it back to `lib/*.so` only.
- Key format quirk: `KeyStore.getDefaultType()` is **JKS** on some Android versions
  and **BKS** on others. Export in the default type, falling back to BKS if that
  fails.
- Output naming: `<basename>-lspatched.apk` next to the source APK.

## Jiagu dumper and unpacker (360加固 unpacking)

Two features for unpacking APKs protected with 360 "Jiagu" (`com.stub.StubApp`).

**Jiagu Dumper** (Tools Hub → Jiagu Dumper, root required) reads the unpacked DEX
files out of a running protected app's memory:

1. Launch the target package (`monkey -p <pkg> 1`). Wait for the stub to decrypt
   the real dexes (configurable wait, default 15s).
2. Read `/proc/<pid>/maps` through `su`. Scan every readable
   `dalvik`/`dex`/anonymous region (up to 2 GB each) in 4 MB chunks. Look for dex
   headers (`dex\n03X\0`, header size 112).
3. Carve each valid dex with `dd if=/proc/<pid>/mem skip=… count=…`. When the
   memory read fails on file-backed pages (vdex), fall back to reading the backing
   file directly.
4. Save `dump_NNN.dex` + `report.txt` to
   `Android/data/<this app>/files/jiagu_dump/<package>/<timestamp>/`.

The "Pick from installed apps" button lists third-party packages with their labels.
An optional APK path rebuilds the unpacked APK right after the dump. Also exposed
over MCP as `mp_apk_jiagu_dump`.

**Jiagu Unpacker** (APK dialog → More → Jiagu Unpacker, offline) rebuilds an
installable APK from the original file + a dump folder. It auto-discovers the
newest dump of the APK's package:

1. Validate and de-duplicate the dumped dexes (dexlib2 parse).
2. NOP-patch the injected `Lcom/stub/StubApp;->…` hook invocations in the binary
   dex model. Replace every removed invoke with the same number of 1-unit NOPs so
   try/catch and debug addresses stay valid. NOP the `move-result` consuming
   `getOrigApplicationContext()` as well. Without the packer the context is
   already the real one.
3. Locate the real Application class by walking superclass chains across the dumped
   dexes (concrete, non-stub, topmost). Patch the manifest `application
   android:name` via the app's own axml decoder/encoder.
4. Rebuild the zip. Drop the old dexes, `assets/libjiagu*` and signature files.
   Add the rewritten dexes. Align (`ApkZipAlignUtil`). Sign with the configured key.

Exposed over MCP as `mp_apk_jiagu_unpack`.
