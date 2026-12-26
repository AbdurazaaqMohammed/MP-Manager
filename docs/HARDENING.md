# APK hardening

One action writes a hardened copy of an APK next to the original. Reachable from an
APK row's **More → Harden APK** menu. Never modify the source APK; output is
`name-hardened.apk` (with `-1`, `-2` … appended if taken). Slices 1–4 run in one
pass, chained string encryption → branch padding → debugger check → manifest, and
produce a single output.

## Rules

Each rule is a checkbox; unchecked rules leave the APK exactly as it is.

| Rule | Behaviour |
| --- | --- |
| Drop `android:debuggable` | Removes the attribute from `<application>` only when its value is `true`. A `false` value stays. |
| Drop `android:testOnly` | Same: removed only when `true`. |
| Force `android:allowBackup` | Sets the attribute to `false`, adding it when absent. |
| Force `android:usesCleartextTraffic` | Sets the attribute to `false`, adding it when absent. |
| Encrypt string literals | Replaces every `const-string` in the APK's DEX files with a decoder call, one per-string key. Off by default. |
| Add never-taken branches | Inserts an opaque predicate at every eligible method entry and before every return. Off by default. |
| Insert a debugger check | Calls a helper at the top of the application class's static initializer; the helper throws when a debugger is connected. Off by default. |

Remove `debuggable` and `testOnly` rather than setting them to `false` so the
manifest stays close to the source. Write the two forced flags explicitly because
their platform default varies with target SDK.

## Flow

1. Decode `AndroidManifest.xml` with the existing `aXMLDecoder`, using the APK's
   `resources.arsc` (`ResourceTableParser`) so symbolic references survive
   re-encoding. Tolerate a malformed resource table: attribute references then fall
   back to raw `@` values.
2. Run `ManifestHardening.plan(xml, rules)` on the text form. A secured DOM parser
   (`disallow-doctype-decl`, no external entities, rejecting entity resolver) walks
   `<application>`. It records one `Change(rule, attribute, before, after)` per
   edit. Reject non-manifest roots, malformed XML and empty input with a readable
   message.
3. If nothing changed, stop: no output file, a "nothing to change" toast.
4. Re-encode with `aXMLEncoder` using the same resource table and the original
   string-pool encoding. Read that encoding from the binary chunk flags, so a UTF-8
   pool is not rewritten as UTF-16.
5. Rebuild the zip with `ApkZipAlignUtil.rebuildApk`, replacing only
   `AndroidManifest.xml`. Copy every other entry byte for byte and regenerate
   alignment padding.
6. String encryption (optional): rewrite every `classes*.dex` with
   `StringEncryptor`.
7. Branch padding (optional): run `DexControlFlowObfuscator` on the result of step
   6 (or the source when step 6 is off).
8. Debugger check (optional): resolve the application class from the manifest. Run
   `DexDebugGuard` on the result of step 7 (or the last earlier DEX stage).
9. Manifest step: apply the selected manifest rules; with none selected, the last
   DEX-stage APK becomes the output.
10. Optionally hand the result to the existing `SignatureKeyDialog`, which
    zipaligns (idempotent) and signs with the selected profile.

Run every stage on the IO executor behind a `ProgressManager`; surface failures
through `ErrorUtil`. Each DEX stage writes a cache APK; move the final file to
`name-hardened.apk` and delete the cache APKs.

## Branch padding

Every transformed method receives this at its entry and immediately before every
`return`:

```
const/16 vS, 0x0
if-eqz vS, :target        # always taken; one dead nop behind it
nop
:target
```

- Pick `vS` as the highest local register that no return instruction in the method
  reads. The verifier merges register types at the branch target. Writing the
  register that carries a return value would poison that merge. This includes the
  second half of a `return-wide` pair. The class is then rejected at load time.
  Leave methods whose
  only locals are return registers untouched. (An intermediate build wrote its
  predicate into the return register and failed at load with `VerifyError ...
  return-object returns a non-reference type`; this scratch-register rule is the
  fix.)
- `const/16` + `if-eqz` address v0–v255; an earlier `const/4` version was rejected
  on device past v15.
- The taken branch lands directly on the original instruction; the fall-through
  executes one unreachable `nop`. No live state changes on the reachable path.
- Keep methods without code, without a free local, or that would exceed the 60,000
  code-unit budget unchanged. Revert the whole method when a conditional branch can
  no longer reach its target, so the rebuilt DEX always verifies.
- Count transformed methods across all `classes*.dex` files and report them as
  `N methods padded`.

## Debugger check

Resolve the manifest's `<application android:name>` to a DEX type descriptor
(relative names gain the package). Inject this helper into the DEX that defines the
application class:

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

- Start the application class's `<clinit>` with `invoke-static {},
  Lmpmanager/inject/DebugGuard;->check()V`; keep the original initializer body
  unchanged.
- When the class has no `<clinit>`, create one. Use `static constructor` access
  flags, an empty parameter list and a `void` result.
- An application class missing from every DEX leaves the APK untouched and reports
  no guard part.
- Leave a `<clinit>` whose first instruction is already the guard call alone, so a
  second pass does not stack calls.
- Inject the helper into the same DEX as the application class; copy every other
  zip entry byte for byte.

Device-verified on a signed, installed output. `am set-debug-app -w` plus a `jdb`
attach throws `IllegalStateException: debugger attached` from `DebugGuard.check`
in `<clinit>`. The normal path cold-launches cleanly.

## String encryption

Each `const-string`/`const-string/jumbo` becomes:

```
const-string/jumbo vX, "3a1b2c..."        # two hex key digits + XOR payload
invoke-static/range {vX .. vX}, Lmpmanager/inject/AutoCrypt;->d(Ljava/lang/String;)Ljava/lang/String;
move-result-object vX
```

- Inject the decoder class into the first rewritten DEX. A payload holds two hex
  key digits and four hex digits per UTF-16 code unit. The high byte comes first,
  and both bytes are XORed with the key. The helper reconstructs a `char[]`
  directly, preserving NUL, surrogate pairs and isolated surrogates without a
  charset conversion. It then returns `new String(chars).intern()`.
- Reuse each rewritten site's destination register for the helper's single
  argument. The range invoke supports v0–v255 without a register bump.
- Use a deterministic per-string key in `1..255`; the same literal in different
  methods encodes differently.
- Keep methods that would exceed the DEX 64K code-unit limit unchanged.
- Refuse an APK that already contains `Lmpmanager/inject/AutoCrypt;`, so a second
  pass cannot double-encode payloads.
- Decoded literals retain `const-string` reference identity across calls, sites,
  keys and unchanged static string field values. Copy the rest of the APK byte for
  byte.

## Verification

- `ManifestHardeningTest` (15): true-flag drops, false-flag keeps, forced
  booleans, missing attributes, second-pass idempotency, unrelated-attribute
  preservation, per-change reporting. It also covers empty rule sets,
  non-manifest roots, malformed XML, empty input and application-class resolution.
- `StringEncryptorTest` checks: every fixture literal replaced, plaintext absent
  from the rewritten DEX, Unicode round trip, per-key payload differences. It also
  checks `minLength` skipping and second-pass refusal. It also checks helper
  construction/intern calls and the APK-level round trip. UTF-16 regression vectors
  cover a fixed payload and NUL and surrogate edges
  under all 256 keys. They cover every code unit in `0..65535`, 1024 seeded random
  sequences and interned identity.
- `DexControlFlowObfuscatorTest` (4): entry plus every return padded with the
  expected shape and register. The spare register never collides with a return
  register. Ineligible methods stay byte-identical. All-ineligible DEX produces no
  output. It also checks the APK round trip.
- `DexDebugGuardTest` (4): created `<clinit>` with the guard first and the expected
  flags, second-pass idempotency. It also checks prepending to an existing
  `<clinit>` while keeping its body, absent application class producing no output.
  It also checks the APK round trip.
- `StringEncryptorInstrumentedTest` loads original and rewritten fixture DEX with
  separate `DexClassLoader`s. It executes the injected helper. It compares code
  units and object identity.

Device checks: a manifest-only run drops `debuggable`, sets `allowBackup=false`
and `usesCleartextTraffic=false` (`aapt2 dump xmltree` clean). Re-hardening
reports nothing to change. A branch-padding run on a 55.2 MB debug APK pads all 24
DEX files and cold-launches without `VerifyError`.

## Files

- `feature/hardening/ManifestHardening.java` — pure policy, including
  application-class resolution.
- `feature/hardening/ApkHardener.java` — decode/encode/repack orchestration.
- `feature/hardening/StringEncryptor.java` — DEX string rewrite + helper injection.
- `feature/hardening/DexControlFlowObfuscator.java` — branch padding pass.
- `feature/hardening/DexDebugGuard.java` — debugger-check pass.
- `feature/hardening/HardeningDialog.java` — rule checkboxes, chained runs,
  progress, signing handoff.
- `feature/apk/ApkMoreMenuOrder.java` / `feature/apk/ApkInfoDialogs.java` — menu
  entry.
- `feature/hardening/*Test.java`, `StringEncryptorInstrumentedTest.java`.
