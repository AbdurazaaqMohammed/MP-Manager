# APK hardening (slices 1–2 — manifest tightening + string encryption)

One action that writes a hardened copy of an APK next to the original.
Reachable from an APK row's **More → Harden APK** menu. The source APK is
never modified; output is `name-hardened.apk` (with `-1`, `-2` … appended if
that name is taken).

Slice 1 tightens the manifest. Slice 2 adds optional DEX string-literal
encryption; both run in one pass and produce a single output. Later slices add
the remaining transforms (ResGuard resource renaming, R8 rules, native library
stripping) on the same report/signing shell.

## Rules

Each rule is a checkbox; unchecked rules are left exactly as they are.

| Rule | Behaviour |
| --- | --- |
| Drop `android:debuggable` | Removes the attribute from `<application>` only when its value is `true`. A `false` value stays. |
| Drop `android:testOnly` | Same: removed only when `true`. |
| Force `android:allowBackup` | Sets the attribute to `false`, adding it when absent. |
| Force `android:usesCleartextTraffic` | Sets the attribute to `false`, adding it when absent. |
| Encrypt string literals | Replaces every `const-string` in the APK's DEX files with a decoder call, one per-string key. Off by default. |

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
   `StringEncryptor`, then feed the encrypted APK into the manifest step. With
   no manifest rules selected, the encrypted APK becomes the output directly.
7. Optionally hand the result to the existing `SignatureKeyDialog`, which
   zipaligns (again, idempotent) and signs with the selected profile.

`ApkHardener.apply` and `StringEncryptor.apply` run on the IO executor behind
a `ProgressManager`; failures surface through `ErrorUtil`.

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

Host tests (`ManifestHardeningTest`, 11 cases) cover: dropping true flags,
keeping false flags, forcing the two booleans, adding missing attributes,
idempotency of a second pass, preservation of unrelated attributes and child
elements, per-change reporting, empty rule set, and rejection of
non-manifest roots, malformed XML and empty input.

Host tests (`StringEncryptorTest`) cover: every fixture literal
replaced and the helper injected, plaintext absent from the rewritten DEX,
Unicode encode/decode roundtrip, per-key payload differences, `minLength`
skipping, refusal of a second pass, helper construction/intern calls, and an
APK-level roundtrip that keeps unrelated zip entries intact. UTF-16 regression
cases include a fixed payload vector, NUL and surrogate edges under all 256
keys, every code unit in `0..65535`, 1024 seeded random sequences, interned
identity across calls/keys, and DEX roundtrips built directly from code units.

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

## Files

- `feature/hardening/ManifestHardening.java` — pure policy (no Android APIs).
- `feature/hardening/ApkHardener.java` — decode/encode/repack orchestration.
- `feature/hardening/StringEncryptor.java` — DEX string rewrite + helper injection.
- `feature/hardening/HardeningDialog.java` — rule checkboxes, progress, signing handoff.
- `feature/apk/ApkMoreMenuOrder.java` — `harden` action id, label, icon, order.
- `feature/apk/ApkInfoDialogs.java` — dispatch for the menu entry.
- `feature/hardening/StringEncryptorTest.java` — JVM tests.
- `feature/hardening/StringEncryptorInstrumentedTest.java` — injected DEX execution on ART.
