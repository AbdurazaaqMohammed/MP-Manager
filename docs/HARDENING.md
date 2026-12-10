# APK hardening (slice 1 — manifest tightening)

One action that writes a tightened copy of an APK next to the original.
Reachable from an APK row's **More → Harden APK** menu. The source APK is
never modified; output is `name-hardened.apk` (with `-1`, `-2` … appended if
that name is taken).

This is the first slice of the hardening pipeline (roadmap R2 #7). Later
slices add the remaining transforms (ResGuard resource renaming, R8 rules,
native library stripping) on the same report/signing shell.

## Rules

Each rule is a checkbox; unchecked rules are left exactly as they are.

| Rule | Behaviour |
| --- | --- |
| Drop `android:debuggable` | Removes the attribute from `<application>` only when its value is `true`. A `false` value stays. |
| Drop `android:testOnly` | Same: removed only when `true`. |
| Force `android:allowBackup` | Sets the attribute to `false`, adding it when absent. |
| Force `android:usesCleartextTraffic` | Sets the attribute to `false`, adding it when absent. |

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
6. Optionally hand the result to the existing `SignatureKeyDialog`, which
   zipaligns (again, idempotent) and signs with the selected profile.

`ApkHardener.apply` runs on the IO executor behind a `ProgressManager`;
failures surface through `ErrorUtil`.

## Verification

Host tests (`ManifestHardeningTest`, 11 cases) cover: dropping true flags,
keeping false flags, forcing the two booleans, adding missing attributes,
idempotency of a second pass, preservation of unrelated attributes and child
elements, per-change reporting, empty rule set, and rejection of
non-manifest roots, malformed XML and empty input.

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
- `feature/hardening/HardeningDialog.java` — rule checkboxes, progress, signing handoff.
- `feature/apk/ApkMoreMenuOrder.java` — `harden` action id, label, icon, order.
- `feature/apk/ApkInfoDialogs.java` — dispatch for the menu entry.
