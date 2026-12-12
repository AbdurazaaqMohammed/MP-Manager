# APK hardening (slices 1–4 — manifest tightening, string encryption, branch padding, debugger check)

One action that writes a hardened copy of an APK next to the original.
Reachable from an APK row's **More → Harden APK** menu. The source APK is
never modified; output is `name-hardened.apk` (with `-1`, `-2` … appended if
that name is taken).

Slice 1 tightens the manifest. Slice 2 adds optional DEX string-literal
encryption. Slice 3 adds optional never-taken branches in DEX methods.
Slice 4 adds an optional debugger check in the application class. All run in
one pass, chained string encryption → branch padding → debugger check →
manifest, and produce a single output. Later slices add the remaining
transforms (ResGuard resource renaming, R8 rules, native library stripping)
on the same report/signing shell.

## Rules

Each rule is a checkbox; unchecked rules are left exactly as they are.

| Rule | Behaviour |
| --- | --- |
| Drop `android:debuggable` | Removes the attribute from `<application>` only when its value is `true`. A `false` value stays. |
| Drop `android:testOnly` | Same: removed only when `true`. |
| Force `android:allowBackup` | Sets the attribute to `false`, adding it when absent. |
| Force `android:usesCleartextTraffic` | Sets the attribute to `false`, adding it when absent. |
| Encrypt string literals | Replaces every `const-string` in the APK's DEX files with a decoder call, one per-string key. Off by default. |
| Add never-taken branches | Inserts an opaque predicate at every eligible method entry and before every return. Off by default. |
| Insert a debugger check | Calls a helper at the top of the application class's static initializer; the helper throws when a debugger is connected. Off by default. |

`debuggable` and `testOnly` are removed rather than set to `false` so the
manifest stays as close to the source as possible when the flag is already
tight. The two forced flags are written explicitly because their platform
default varies with target SDK; pinning them makes the result predictable.

## Flow

1. Decode `AndroidManifest.xml` with the existing `aXMLDecoder`, using the
   APK's `resources.arsc` (`ResourceTableParser`) so symbolic references
   survive re-encoding. A malformed resource table is tolerated: attribute
   references then fall back to raw `@` values.
2. Run `ManifestHardening.plan(xml, rules)` on the text form: a secured DOM
   parser (`disallow-doctype-decl`, no external entities, rejecting entity
   resolver) walks `<application>` and applies the rules, recording one
   `Change(rule, attribute, before, after)` per edit. Non-manifest roots,
   malformed XML and empty input are rejected with a readable message.
3. If nothing changed, stop: no output file, a "nothing to change" toast.
4. Re-encode with `aXMLEncoder` using the same resource table and the
   original string-pool encoding (read from the binary chunk flags, so a
   UTF-8 pool is not rewritten as UTF-16).
5. Rebuild the zip with `ApkZipAlignUtil.rebuildApk`, replacing only
   `AndroidManifest.xml`; every other entry is copied byte for byte and
   alignment padding is regenerated.
6. String encryption (optional): rewrite every `classes*.dex` with
   `StringEncryptor`, then feed the encrypted APK into the next step.
7. Branch padding (optional): run `DexControlFlowObfuscator` on the result of
   step 6 (or the source when step 6 is off), then feed that APK into the
   next step.
8. Debugger check (optional): resolve the application class from the manifest
   and run `DexDebugGuard` on the result of step 7 (or the last earlier DEX
   stage when steps 6–7 are off).
9. Manifest step: apply the selected manifest rules. With no manifest rules
   selected, the last DEX-stage APK becomes the output directly.
10. Optionally hand the result to the existing `SignatureKeyDialog`, which
    zipaligns (again, idempotent) and signs with the selected profile.

`ApkHardener.apply`, `StringEncryptor.apply`, `DexControlFlowObfuscator.apply`
and `DexDebugGuard.apply` run on the IO executor behind a `ProgressManager`;
failures surface through `ErrorUtil`. Each DEX stage writes a cache APK; the
final file is moved to `name-hardened.apk` and the cache APKs are deleted.

## Branch padding

Every transformed method receives this at its entry and immediately before
every `return`:

```
const/16 vS, 0x0
if-eqz vS, :target        # always taken; one dead nop behind it
nop
:target
```

- `vS` is the highest local register that no return instruction in the method
  reads. The verifier merges register types at the branch target, so writing
  the register that carries a return value (or the second half of a
  `return-wide` pair) would poison that merge and reject the class at load
  time. Methods whose only locals are return registers are left untouched.
- `const/16` + `if-eqz` address v0–v255. An earlier `const/4` version was
  rejected on device once a method's scratch register went past v15.
- The taken branch lands directly on the original instruction; the
  fall-through executes one unreachable `nop`. No live state changes on the
  reachable path.
- Methods without code, without a free local, or that would exceed the
  60,000 code-unit budget keep their original body. A conditional branch that
  can no longer reach its target also reverts the whole method, so the rebuilt
  DEX always verifies.
- The pass counts transformed methods across all `classes*.dex` files and
  reports them as `N methods padded` in the result message.

## Debugger check

The manifest's `<application android:name>` is resolved to a DEX type
descriptor (relative names gain the package). A helper class is injected into
the DEX that defines that application class:

```
.method public static check()V
    .registers 2
    invoke-static {}, Landroid/os/Debug;->isDebuggerConnected()Z
    move-result v0
    if-eqz v0, :ok
    new-instance v0, Ljava/lang/IllegalStateException;
    const-string v1, "debugger attached"
    invoke-direct {v0, v1}, Ljava/lang/IllegalStateException;-><init>(Ljava/lang/String;)V
    throw v0
    :ok
    return-void
.end method
```

- The application class's `<clinit>` starts with
  `invoke-static {}, Lmpmanager/inject/DebugGuard;->check()V`; the original
  initializer body follows unchanged.
- When the class has no `<clinit>`, one is created with
  `static constructor` access flags, an empty parameter list and a `void`
  return.
- An application class that is missing from every DEX leaves the APK
  untouched and reports no guard part. An app that relies on the platform
  default application class therefore needs no special handling.
- A `<clinit>` whose first instruction is already the guard call is left
  alone, so a second pass does not stack calls.
- The helper is injected into the same DEX as the application class; every
  other zip entry is copied byte for byte.

## String encryption

Each `const-string`/`const-string/jumbo` becomes:

```
const-string/jumbo vX, "3a1b2c..."        # two hex key digits + XOR payload
invoke-static/range {vX .. vX}, Lmpmanager/inject/AutoCrypt;->d(Ljava/lang/String;)Ljava/lang/String;
move-result-object vX
```

- The decoder class is injected into the first rewritten DEX. Payloads contain
  two hex key digits followed by four hex digits per UTF-16 code unit: high
  byte first, with both bytes XORed with the key. The helper reconstructs a
  `char[]` directly, preserving NUL, surrogate pairs and isolated surrogates
  without a charset conversion, then returns `new String(chars).intern()`.
- Each rewritten site reuses its destination register for the helper's single
  argument. The range invoke supports v0–v255 without a register bump.
- Payloads use a deterministic per-string key in `1..255`; the same literal in
  different methods encodes differently.
- Methods that would exceed the DEX 64K code-unit limit keep their literals.
- An APK that already contains `Lmpmanager/inject/AutoCrypt;` is refused, so a
  second pass cannot double-encode payloads.
- Decoded literals retain `const-string` reference identity, including across
  calls, sites, per-string keys and unchanged static string field values.
  The rest of the APK (manifest, resources, native libs) is copied byte for byte.

## Verification

Host tests (`ManifestHardeningTest`, 15 cases) cover: dropping true flags,
keeping false flags, forcing the two booleans, adding missing attributes,
idempotency of a second pass, preservation of unrelated attributes and child
elements, per-change reporting, empty rule set, rejection of non-manifest
roots, malformed XML and empty input, plus application-class resolution for
relative names and the platform-default case.

Host tests (`StringEncryptorTest`) cover: every fixture literal
replaced and the helper injected, plaintext absent from the rewritten DEX,
Unicode encode/decode roundtrip, per-key payload differences, `minLength`
skipping, refusal of a second pass, helper construction/intern calls, and an
APK-level roundtrip that keeps unrelated zip entries intact. UTF-16 regression
cases include a fixed payload vector, NUL and surrogate edges under all 256
keys, every code unit in `0..65535`, 1024 seeded random sequences, interned
identity across calls/keys, and DEX roundtrips built directly from code units.

`DexControlFlowObfuscatorTest` (4 cases) covers: entry plus every return
padded with the expected instruction shape and register, entry branch offset,
the spare register never colliding with a return register, methods without
locals/code and methods whose only local is a return register left
byte-for-byte identical, an all-ineligible DEX producing no output file, and an
APK-level roundtrip that keeps unrelated zip entries intact.
`DexDebugGuardTest` (4 cases) covers: creating `<clinit>` with the guard as its
first instruction and the expected static-constructor flags, idempotency of a
second pass, prepending the guard to an existing `<clinit>` while keeping its
body and field write, an absent application class producing no output file,
and an APK-level roundtrip that keeps unrelated zip entries intact.

`StringEncryptorInstrumentedTest` loads original and rewritten fixture DEX
files with separate `DexClassLoader`s, executes the actual injected helper,
and compares code units and object identity. It covers isolated surrogates,
all UTF-16 code units, 128 random literal sites, v255, unchanged static field
values, DEX `if-ne` reference comparisons, repeated calls, a fixed payload
vector, every key and another 256 random decoder inputs. The new host and
instrumentation regression tests have not been run as part of this repair.

Earlier on-device check of the original UTF-8 helper (arm64): patched fixture DEX executed with
`app_process` printed `main-encrypted-6767` and `hello-bench-6767` from
encrypted literals; a helper-only fixture printed `A`, `AB`, `ABC`, `ABCD`
for one-byte increments, proving the pair-index arithmetic.

Emulator pass (API 35) on a 49.7 MB APK with `debuggable="true"` and
`usesCleartextTraffic="true"`:

- output `sample-hardened.apk`: `debuggable` gone,
  `allowBackup=false`, `usesCleartextTraffic=false` (checked with
  `aapt2 dump xmltree`); entry count 2617 = 2617; `aapt2 dump badging`
  parses.
- source APK still shows `debuggable="true"` afterwards.
- signing the output with `twoalias.jks` produced a v2/v3-signed APK
  (`apksigner verify` clean, certificate `CN=Zeta Key`), manifest flags
  intact.
- running hardening again on the already-hardened, signed APK reports
  nothing to change and writes no file.

Realme C63 (Android 16), slice 3 with only **Add never-taken branches**
checked on the 55.2 MB debug APK (24 DEX files):

- output `sample-hardened.apk` written; all 24 `classes*.dex` entries grew
  (e.g. `classes.dex` 10,267,412 → 10,479,108 bytes); every DEX opens in
  `dexdump` with a valid checksum and `aapt2 dump badging` parses.
- baksmali of a 160 KB DEX shows 1,143 padded entry sequences of the
  `const/16 / if-eqz / nop` shape.
- the output was signed with the debug key (`apksigner verify` clean),
  installed, and launched cold: no `VerifyError`, file listing worked, and
  opening a text file in the editor showed its content and cursor.
- an intermediate build that wrote its predicate into the return register
  failed at load with `VerifyError ... return-object returns a non-reference
  type BooleanConstant`; the scratch-register rule above is the fix.
Realme C63 (Android 16), debugger check only on the 55.2 MB debug APK:

- output written in about 20 s. `classes17.dex` (997,672 bytes, checksum valid
  in `dexdump`) contains `Lmpmanager/inject/DebugGuard;`, and the application
  class `Lio/github/ratul/topactivity/App;` now has a `<clinit>` whose first
  instruction is the guard call.
- baksmali shows `.method static constructor <clinit>()V` with `.registers 0`,
  `invoke-static {}, Lmpmanager/inject/DebugGuard;->check()V` and
  `return-void`, plus `mpmanager/inject/DebugGuard.smali`.
- the output signed with the debug key installed and cold-launched cleanly,
  so the normal path passes the guard.
- `am start -D` did not hold the process on this build; `am set-debug-app -w`
  did (the system showed *Waiting For Debugger*). Attaching `jdb` with
  `com.sun.jdi.SocketAttach` and resuming produced
  `FATAL EXCEPTION: main` / `java.lang.ExceptionInInitializerError` caused by
  `java.lang.IllegalStateException: debugger attached`, thrown at
  `mpmanager.inject.DebugGuard.check` from
  `io.github.ratul.topactivity.App.<clinit>`.
- the normal debug APK was reinstalled afterwards and cold-launched clean; the
  test directory and temp artifacts were removed.

## Files

- `feature/hardening/ManifestHardening.java` — pure policy (no Android APIs), including application-class resolution.
- `feature/hardening/ApkHardener.java` — decode/encode/repack orchestration, including application-class lookup.
- `feature/hardening/StringEncryptor.java` — DEX string rewrite + helper injection.
- `feature/hardening/DexControlFlowObfuscator.java` — branch padding pass.
- `feature/hardening/HardeningDialog.java` — rule checkboxes, chained runs, progress, signing handoff.
- `feature/apk/ApkMoreMenuOrder.java` — `harden` action id, label, icon, order.
- `feature/apk/ApkInfoDialogs.java` — dispatch for the menu entry.
- `feature/hardening/StringEncryptorTest.java` — JVM tests.
- `feature/hardening/DexControlFlowObfuscatorTest.java` — JVM tests.
- `feature/hardening/DexDebugGuard.java` — debugger-check pass.
- `feature/hardening/DexDebugGuardTest.java` — JVM tests.
- `feature/hardening/StringEncryptorInstrumentedTest.java` — injected DEX execution on ART.
