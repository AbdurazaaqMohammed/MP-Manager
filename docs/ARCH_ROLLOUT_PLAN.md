# Architecture Rollout Plan

Status: plan only. Each wave is one PR. This file orders the work. The design
file "Target Architecture Design — 2026-12-22"
([`ARCH_DESIGN_2026-12-22.md`](ARCH_DESIGN_2026-12-22.md)) decides the shape.
Terminology follows [`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md) §5 and the
"Re-scan 2026-12-22" section of [`docs/archive/DOMAIN_BOUNDARIES_PLAN.md`](archive/DOMAIN_BOUNDARIES_PLAN.md).
Do not change those files. Do not start a wave before its gate passes.

## 1. Wave order and gates

Gates are measurable. A gate names a command or a count. The wave starts only
after the gate holds.

| Wave | PR title template | Depends on | Gate to pass before start | Expected size |
| --- | --- | --- | --- | --- |
| W0 | `arch: W0 add LayerRulesTest baseline gate` | none | none | ~1 test file |
| W1 | `arch: W1 close the upward edges` | W0 | W0 `LayerRulesTest` runs green with the baseline lists frozen | ~7 files |
| W2 | `arch: W2 small downward moves` | W1 | W1 landed; upward edges at zero | ~20 files |
| W3 | `arch: W3 reroute through the apkkit api` | W2 | D1 `native/` move landed in W2; `re/`→`feature.apk` ratchet exists (MODULE_SPLIT_PLAN §5 F1/F3) | ~25 files |
| W4 | `arch: W4 verticalize reader and media` | W0 only | W0 baseline recorded; no W3 dependency | ~40 files |
| W5 | `arch: W5 flip files→re to the gateway` | W3 | W3 landed | ~10 files |
| W6 | `arch: W6 optional Gradle physicalization` | W1–W5 | W1–W5 all landed; every cross-domain edge legal | `settings.gradle` + module files |

W4 runs in parallel with W1–W3. It does not wait for W3. W6 is opt-in. W6
starts only on the trigger in section 6.

### 1.1 Baseline edges

Freeze these counts in W0. The design doc matrix is the source of truth for
the file lists.

| Edge | Count | Resolves in |
| --- | --- | --- |
| util→re | 2 | W1 |
| data→apk-mgmt | 3 | W1 or W2 |
| privilege→apk-mgmt | 2 | W1 or W2 |
| re→files | 12 | W5 |
| re→apk-mgmt | 12 | W2 and W3 |
| files→re | 17 (4 legal) | W3 and W5 |
| apk-mgmt→re | 36 | W3 |
| viewer→reader | 28 | W4 |

The design doc measures 130+ edges at baseline. A scan that surfaces an
unknown edge extends the baseline before W1 starts.

## 2. Per-wave work breakdown

The repo declares flavors `full` and `lite` in `app/build.gradle`. The plain
unit test source set is `app/src/test`. `ArchRulesTest` runs there today.
`app/src/androidTestFull` holds the full-flavor instrumented tests. Every
verification block below uses real task names for this graph.

### W0 — LayerRulesTest baseline

Objective: freeze every measured cross-domain edge in a machine-checked gate.

Tasks:

1. Create `app/src/test/java/io/github/abdurazaaqmohammed/arch/LayerRulesTest.java`.
2. Model the five layers and the ports from the design doc.
3. Add one rule per measured edge. Cover both import directions.
4. Seed every allow-list with the exact file list from the baseline scan.
5. Extend `ArchRulesTest` Rule 2 with `feature.apk` (MODULE_SPLIT_PLAN §5 F1).
   Seed it with the 12 measured `re/`→`feature.apk` lines.
6. Name the resolving wave in every allow-list entry.

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew testLiteDebugUnitTest
git diff --check
```

Expect exit 0 from every command. Expect `ArchRulesTest` green and the new
`LayerRulesTest` green. Expect no output from `git diff --check`.

Rollback: revert the single W0 PR. W0 changes test code only.

Ratchet delta: baseline freeze. No count drops and no count rises. Every
entry names its resolving wave.

### W1 — upward edges to zero

Objective: bring the seven known upward edges to zero.

Tasks:

1. util→re 2 edges: flip both call-sites to `re.api.ReGateway`. Add facade
   methods first when the operations are missing.
2. data→apk-mgmt 3 edges: break each edge through a port or a downward
   dependency. Move the shared type into `data` when the type causes the edge.
3. privilege→apk-mgmt 2 edges: reroute through the privilege api. Or move the
   consumer down into apk-mgmt.
4. Kill the matching allow-list entries in the same commit series.
5. Re-scan after each fix. Record a newly surfaced edge with its resolving
   wave before the PR lands.

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew assembleFullDebug
./gradlew assembleLiteDebug
git diff --check
```

Expect exit 0 everywhere. Expect the seven upward edges at zero in the
`LayerRulesTest` report.

Rollback: revert the single W1 PR. Each fix is one commit, so the revert is
clean.

Ratchet delta: upward edges 7→0. util→re 2→0. data→apk-mgmt 3→0.
privilege→apk-mgmt 2→0.

### W2 — small downward moves

Objective: land D1 and D6 so W3 can start.

Tasks:

1. D1: move the foundation classes into `native/` per the design doc.
2. Relink the `nativelib` consumers per MODULE_SPLIT_PLAN §5 F2. The consumers
   are `FileOpener`, `McpNativeTools` and 7 `re/` files.
3. D6: move `FileIconSpec`, `MyDrawerLayout` and `UIHelper` into `ui/common`.
   The design doc names the exact file set.
4. Close the `re/`→`ui.main` edges. Move each consumer down or reroute it
   through `re.api`.
5. Kill the `RULE2_ALLOWED` `ui.main` entries in the same commit series.
6. Apply the UI freeze to every moved screen (AGENTS.md §4.12). Relocation is
   not migration.

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew testLiteDebugUnitTest
./gradlew assembleFullDebug
git diff --check
```

Expect exit 0. Expect the `ui.main` ratchet at zero.

Rollback: revert the single W2 PR. Moves are `git mv` plus package edits, so
the revert is mechanical.

Ratchet delta: `re/`→`ui.main` 12→0. The nativelib consumers relink to the
new home. D1 and D6 land.

### W3 — apkkit api reroute

Objective: route apk-mgmt and re through the extended `:apkkit` api (D2).

Tasks:

1. Extend the `:apkkit` api surface. Do not add a parallel apkcore module.
2. Decide wrapper types or move-by-value up front. The api must not leak
   reandroid types into its surface.
3. Split `ApkInfoDialogs` first (MODULE_SPLIT_PLAN §5 F4). The family division
   waits for that slice.
4. Reroute the 36 apk-mgmt→re internals call-sites. Use the apkkit api or the
   `re.api` facade.
5. Close the 5 remaining `re/`→`feature.apk` rider lines. The riders are
   `DocumentsProviderInjector`, `ApkInstallAnalysis`, `ApkEditorSwitcher`,
   `ApkPermissionAnalyzer` and `FlutterToolsDialog`.
6. Drive the `feature.apk` ratchet and the `ui.main` ratchet to zero
   (MODULE_SPLIT_PLAN §5 F3).

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew testLiteDebugUnitTest
./gradlew assembleFullDebug
git diff --check
```

Expect exit 0. Expect the gate to report zero apk-mgmt↔re internal edges.

Rollback: revert the single W3 PR. Each flip is one commit, so the revert
restores the direct imports.

Ratchet delta: apk-mgmt↔re internals 33→0 measured by the new gate. The
`re/`→`feature.apk` ratchet reaches zero.

### W4 — reader and media verticalization

Objective: build the reader and media domains (D4) and shrink the viewer to a
preview router (D5).

Tasks:

1. Move the reader engines from `feature/reader` into the reader domain.
2. Point the `viewer→reader` call-sites at the new api.
3. Verticalize the media family per D4.
4. Shrink `ui/viewer` to the preview router per D5.
5. Preserve manifest activity names and intent filters verbatim.
6. Run the `forName` and string-FQN scan per the DOMAIN_BOUNDARIES_PLAN
   playbook.
7. Run one instrumented smoke per family after the move.

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew testLiteDebugUnitTest
./gradlew assembleFullDebug
./gradlew assembleLiteDebug
git diff --check
```

Optional, on an attached device or emulator:

```bash
./gradlew connectedFullDebugAndroidTest
```

Record a skipped device run as a scope limit (AGENTS.md §4.10). Expect exit 0
from the executed commands.

Rollback: revert the single W4 PR. The revert restores the manifest and the
moved screens.

Ratchet delta: viewer→reader 28→0. Reader and media edges point down or pass
through ports.

### W5 — files→re gateway flip

Objective: flip the illegal files→re internals call-sites to `re.api`.

Tasks:

1. Enumerate the illegal call-sites. The scan measures 17 lines. 4 lines
   import `re.api` and stay legal. 13 lines flip.
2. Flip each of the 13 call-sites to `re.api.ReGateway`.
3. Grow `DefaultReGateway` where a facade method is missing.
4. Kill the matching `RULE1_ALLOWED` entries in the same commit series.
5. Keep the 4 legal `re.api` imports unchanged.

Verification:

```bash
./gradlew testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*'
./gradlew testLiteDebugUnitTest
./gradlew assembleFullDebug
./gradlew assembleLiteDebug
git diff --check
```

Expect exit 0. Expect files→re internals at zero.

Rollback: revert the single W5 PR.

Ratchet delta: files→re internals 13→0. `RULE1_ALLOWED` shrinks by the
flipped entries.

### W6 — optional Gradle physicalization

Objective: turn the package walls into Gradle module walls on request.

Tasks:

1. Consult [`RELEASE_OPTIMIZATION.md`](RELEASE_OPTIMIZATION.md) before any
   split-APK work.
2. Keep `-Pmp.abiSplits=true` opt-in at the root level.
3. Extract `:libs/native-lib` first as the rehearsal (MODULE_SPLIT_PLAN §5 F2).
4. Extract `:feature-re-tools` as a pure `settings.gradle` change (§5
   Resequence step 4).
5. Map the vendor roots before extraction (§5 F7): `android`, `com`,
   `mpmanager`, `mt`, `rikka`.

Verification:

```bash
./gradlew assembleFullDebug
./gradlew assembleLiteDebug
./gradlew testFullDebugUnitTest
./gradlew testLiteDebugUnitTest
./gradlew assembleFullRelease -Pmp.abiSplits=true
git diff --check
```

Expect exit 0 from every command.

Rollback: revert the `settings.gradle` change. The package-level gates stay
green without modules.

Ratchet delta: no edge count changes. The gate matrix stays green. Module
walls now match the package walls.

## 3. Risk register

| Wave | Top risk | Mitigation |
| --- | --- | --- |
| W0 | The baseline scan exposes unknown edges. | Freeze the scan at baseline. Triage every new edge before W1 starts. Extend the baseline first. |
| W1 | A port breaks a callback contract. | Keep one fix per commit. Revert the single commit that fails. |
| W2 | The ReHost inversion touches 9 signing and frida dialogs. | Keep the flip behavior-identical. Run instrumented smoke on one dialog per family. Record skipped device runs as scope limits. |
| W3 | The apkkit api leaks reandroid types into its surface. | Decide wrapper types or move-by-value before the first reroute. |
| W4 | The move breaks reader deep links. | Preserve manifest activity names and intent filters verbatim. Run the `forName` and string-FQN scan per the DOMAIN_BOUNDARIES_PLAN playbook. |
| W5 | A gateway method misses a caller need. | Grow `DefaultReGateway` first. Flip the caller second. |
| W6 | ABI splits and flavors interact with the module splits. | Consult RELEASE_OPTIMIZATION.md. Keep `-Pmp.abiSplits=true` opt-in at the root level. |

## 4. Batch discipline

1. One wave is one PR. One PR is one commit series.
2. Apply the UI freeze from AGENTS.md §4.12. Move screens verbatim. Do not
   restyle a moved screen.
3. Record only executed checks (AGENTS.md §4.9). Do not claim coverage you
   did not execute (§4.10).
4. Run `python tools/check-ste100.py` on every touched Markdown document.
5. Add the design review statement from AGENTS.md §5.4 to every PR text.
   State which section 5 rules the change satisfies.
6. Keep every ratchet monotone. An allow-list grows only with a named
   resolving wave.
7. Re-scan the counts after each merged batch (MODULE_SPLIT_PLAN §5 F5).
   Record the scan date.

## 5. Success criteria

1. Every cross-domain edge points down or passes through a port.
2. The `LayerRulesTest` matrix runs fully green.
3. The allow-lists are empty or near-empty. Every survivor names its
   resolving wave.
4. The `:feature-re-tools` extraction becomes a pure `settings.gradle` change.
5. `ui/viewer` is pack-ready per the preview-handler claim (§5 Resequence
   step 5).
6. The design doc end-metric holds: 130+ measured edges at baseline, all
   legal at the end.
7. No user-visible change: same APK, same applicationId, same behavior.

## 6. Open decisions

| Decision | Owner confirms before |
| --- | --- |
| W3 apkkit api location: package inside `:apkkit` or a sibling module | W3 starts |
| W4 timing against the UI freeze | W4 starts |
| W6 trigger: who asks for Gradle physicalization, and when | W6 starts |
| D8 vendor roots with no sole consumer: the `android/` and `com/*` tails | Any W6 extraction |
| ApkInfoDialogs split slice owner (MODULE_SPLIT_PLAN §5 F4) | W3 family work |

Record each decision in the wave PR text. A wave starts only after its
decisions close.

## 7. Evidence

Commands run on this checkout on 2026-12-22 while writing this file. All
exits were 0.

```bash
ls docs/                                        # flavors doc set present
grep -n productFlavors app/build.gradle         # flavors full + lite, dimension "version"
ls app/src/                                     # test, androidTestFull, debug, full, lite, main
find app/src -name 'LayerRulesTest*'            # no match before W0
find app/src -path '*abdurazaaqmohammed/arch*'  # ArchRulesTest.java only
grep -n namespace apkkit/build.gradle           # io.github.abdurazaaqmohammed.apkkit
sed -n 107,220p docs/MODULE_SPLIT_PLAN.md       # §5 F1-F7 + Resequence 0-5
sed -n 100,210p docs/archive/DOMAIN_BOUNDARIES_PLAN.md  # Re-scan 2026-12-22
grep -n abiSplits docs/RELEASE_OPTIMIZATION.md  # opt-in flag, line 56
cat settings.gradle                             # explicit modules incl. :apkkit
```

The design doc was not on disk at write time. This plan links it by exact
title. The ste100 check on this file runs at the end of the writing step and
must exit 0:

```bash
python tools/check-ste100.py docs/ARCH_ROLLOUT_PLAN.md
```
