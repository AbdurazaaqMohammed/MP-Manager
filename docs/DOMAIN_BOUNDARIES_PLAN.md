# Domain boundaries — high cohesion, low coupling

Status: **adopted**. The `re/` domain is built and enforced. This document
describes the structure on `re/domain-boundary`. It also records the rules for
extending it.

See [`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md) for the companion plan.
It has the same goals. It uses package boundaries inside the single module.
It does not add new Gradle modules.

UI relocation during domain moves obeys the freeze rule. See the
[UI consistency plan](UI_THEME_CONSISTENCY_PLAN.md) ("Module split
interaction"). See also `agent.md` §0 rule 12.

Updated: 2026-12-22.

## Why

Every cross-domain `import` is a promise that the importing code knows the
exporting code's internals. Measured on this checkout (source-import scan,
2026-12-13, pre-relocation):

| Dependency | Files | Verdict |
| --- | --- | --- |
| feature → util / ui / data / privilege | 129 / 116 / 46 / 38 | healthy (downward) |
| ui → util / data | 68 / 25 | healthy (downward) |
| **ui → feature** | **40** | UI reaches into feature internals |
| **util → ui** | **9** | infrastructure reaches up into UI (ProgressManager, EditorTasks) |
| **util → feature** | **6** | infrastructure reaches sideways into features |
| **data → feature** | **3** | data layer back-edges into features (should be 0) |

The practical effect is coupling. No domain can change, move, test or delete
alone. Any such change drags the other domains along. This is the
"edit one thing, break everything" failure mode.

On the pre-move tree, `ApkInfoDialogs` (2,566 lines) still mixes
file-management dialogs with the decompilation surface. Its thirty imports of
relocated classes are ratcheted. They flip to the gateway in the follow-up
slice. The class itself remains a split candidate.

`util/misc/EditorTasks` imports feature classes. Nine files under `ui/main`
still import relocated `re.*` classes directly. Before the move, twelve files
constructed Activities directly. All these call-sites are ratcheted for the
gateway flip.

## The rule (two sentences)

1. A domain is a vertical slice. Its engines **and** its screens live
   together. Code outside the domain may only touch it through its `api`
   package.
2. Dependencies point downward only. Every domain may use the shared layer:
   `ui/common`, the generic editors in `ui/editor`, `util`, `data`,
   `privilege`, `plugins`. Nothing may reach *up* or *sideways* into another
   domain's internals.

## The re/ domain as it exists today

`re/` is one Gradle-invisible module: sixteen packages, one facade, one gate.

| Package | Files | Contents |
| --- | --- | --- |
| `re/api` | 5 | `ReGateway` (the facade), `ReHost` (host-capability callbacks), `ReContract` (extras/request-code constants), `DexToolsFacade`, `ReGatewayHolder` |
| `re/impl` | 1 | `DefaultReGateway` — bound in the composition root (`App.java`) |
| `re/dex` | 10 | DexTools, jadx loader/decompile helpers, DexCompareEngine, DexBrowser*, control-flow cleaner |
| `re/bytecode` | 6 | BytecodeViewerActivity + the Class-edit family (access/method/annotation editors, ClassTextActions) |
| `re/jasm` | 11 | ClassFileParser/ClassAssembler, bytecode disassembler, jasm method parser/writer |
| `re/arm64` | 14 | Arm64DisassemblerActivity + ELF32 support (incl. tests) |
| `re/apk` | 70 + 4 sub-packages | Arsc editor family, Jiagu unpack/dump, dex tool engines, signing trio, Il2Cpp dumper, `frida/`, `loginjection/`, `deepopt/`, `privacy/` |
| `re/compare` | 9 | CompareDex/Axml/Hex/Text screens + dialogs, ElfComparer |
| `re/diff` | 9 | Hex/Axml diff engines + text-source abstraction |
| `re/translation` | 9 | Arsc translation activity/engine, dictionary UI, JSON engine |
| `re/cfg` / `re/decompile` / `re/disasm` / `re/elf` / `re/pseudocode` | 12 | NativeRe engine family: control-flow graph, Ghidra decompiler, Capstone bridge/analyzer, ELF analysis, pseudocode |
| `re/ui` | 6 | NativeRe screens: NativeReActivity, CfgDialog/CfgView, ElfCompareActivity chrome, FunctionDetailDialog |

Outside the domain, the RE half of the old `feature/apk` tree is gone. The
file-management half stays: `APKExtractorActivity`, `ApkInfoDialogs`,
`Aapt2*`, install/framework/overlay tooling, `flutter/`, `nativelib/`.
`dumper/` stays beside `feature/system`. The 2026-12-13 decision kept both out
of `re/`.

Every moved screen keeps its manifest entry, prefs keys, intent extras and
strings. No stored class name survives the move. The `forName`/string-FQN
scan is clean. The relocation touched imports, package declarations, manifest
entries and facade call-sites. It also widened a small set of package-private
helpers to public. The compare screens already used these shared-editor
helpers as package siblings.

## Enforcement without Gradle modules

A host-side JVM test (`ArchRulesTest`) scans source imports and fails on:

- **Rule 1** — anything outside `re/` importing `re.*` other than `re.api.*`;
- **Rule 2** — anything inside `re/` importing `ui.main`, `feature.files`,
  `ui.viewer` or `feature.system`;
- **Rule 3** (ratchet sketch, disabled until the UI freeze lifts) — raw
  `MaterialAlertDialogBuilder` / `new EditText(` outside `ui/common`.

Violations present at adoption are recorded in explicit allow-lists inside
the test. The lists are a **ratchet**. They shrink, never grow. Every entry
names the batch that resolves it: a relocation or a gateway flip. The entry
dies in that batch's commit. The gate runs on the existing PR CI
workflow — the boundary is enforced by machines, not review vigilance.

Current ratchet state (2026-12-22 re-scan): `RULE1_ALLOWED` records 39
entries. They cover the retained apk file-management half, the
shell/util/data/mcp consumers of relocated classes, and the composition root.
`RULE2_ALLOWED` records 10 entries: the DexTools renderer import, the compare
picker's FileIconSpec read, and eight apk-family screens. The eight screens
still reach the host shell for signature/install/arsc/frida/privacy flows.

A source-import scan on this checkout measures 35 outside files importing re
internals other than `re.api`. The raw grep matches 41 files; 6 of them import
only `re.api.*` and stay legal. The scan measures 12 `re/` → `ui.main` import
lines across 9 files, all covered by `RULE2_ALLOWED`. It measures 12
`re/` → `feature.apk` import lines across 12 files. Rule 2 does not forbid
`feature.apk`. The gate does not see these edges.

### Re-scan 2026-12-22

The 2026-12-22 re-scan found a Rule 2 coverage gap. Rule 2 does not list
`feature.apk`. Twelve `re/` → `feature.apk` import lines escape the gate.

`feature/apk/nativelib` supplies `ElfParser` and `InstructionDecoder`. Seven
of the twelve lines import these two classes. re/ consumers sit in
`disasm`, `compare`, `ui`, `arm64` and `elf`. The files domain and mcp also
consume the package. This spread makes it shared infrastructure. It awaits a
home.

The remaining five lines ride on rider classes: `DocumentsProviderInjector`,
`ApkInstallAnalysis`, `ApkEditorSwitcher`, `ApkPermissionAnalyzer`,
`FlutterToolsDialog`. `FlutterToolsDialog` is imported by `DefaultReGateway`.

An audit checked every `RULE1_ALLOWED` path against the source tree. 35 of
39 entries match live imports. Two entries are retired in waiting:
`SystemImageEngine`, `SystemImageMountManager`. They no longer reference re
internals. `App.java` and `DexEditorActivity` use fully qualified re
references. The import scan does not see those.

The remediation plan and the resequenced order live in
[`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md) §5, "Code-state review,
2026-12-22". Do not resolve this gap in this document.

## Extending the domain

### Adding a capability to re/

1. **Affinity check.** Do the candidate's engines, screens and tests form one
   family? Do its only outside consumers belong to the same feature? Then it
   belongs in the domain.
2. **Move, don't rewrite.** Do a `git mv` (rename detection keeps history),
   the package declaration, intra-family imports, manifest entries, facade
   call-sites. Under the UI freeze that is the entire diff. Do not edit
   rendering or interaction. See `agent.md` §0 rule 12.
3. **Consumers.** Outside call-sites flip to `re.api`. The preferred path
   grows `DefaultReGateway`. Otherwise take a ratchet entry. The entry names
   the resolving batch.
4. **Ratchet bookkeeping.** Entries that the move resolves die in the same
   commit series. Entries the move surfaces get added with their batch named.
5. **Verify.** Run the five-source-set compile. Run both unit-test flavors.
   Run `ArchRulesTest` 3/3. When the move touches Activities, also run a
   `forName`/string-FQN/prefs scan.

### Spinning up a second domain

The `re/` pilot doubles as the template (viewer/ and tools/ are sketched in
the table below):

1. Create `x/api` (facade interface + contract constants + host callbacks).
   Create `x/impl` (composition-root binding). Copy the shape of `re/api` +
   `re/impl`.
2. Extend `ArchRulesTest` with the same two rules scoped to the new domain.
   Add an `insideXDomain()` predicate and the matching import checks. Seed
   them with an honest allow-list.
3. Move families one batch at a time, per the checklist above.
4. Keep the shared layer shared: `ui/common`, generic `ui/editor`, `util`,
   `data`, `privilege`, `plugins` stay open to every domain.

### Anti-patterns

- Importing domain internals from outside — CI fails; route through the api
  package instead.
- Cross-domain imports (`re/` → `viewer/` internals and so on) — domains talk
  through facades, not each other's internals.
- Logic edits riding in a move commit. Moves are reviewable only when the
  diff is honestly mechanical. Refactors land as their own commits.
- FQN-ifying call-sites in retained files to survive a move. Update the
  import instead. The body text should read exactly as before.
- Growing a ratchet list without naming the resolving batch.

| Domain | Contents | api surface |
| --- | --- | --- |
| `re/` | built — see the table above | `ReGateway` (nine methods + `DexToolsFacade` + `DexPreExtractHandle`), `ReHost`, `ReContract` |
| `viewer/` (later) | document/image/media families in `ui/viewer` | `ViewerFacade` |
| `tools/` (later) | `feature/system` hubs, database/sqlite viewers | per-hub facades |
| shared layer | `ui/common`, `ui/editor` generic editors, `util`, `data`, `privilege`, `plugins` | open to all; depends on nothing above |

## What the project gains

- **Blast radius**: a change inside one domain cannot compile-break another;
  refactoring `re/dex` cannot touch `ui/main`.
- **Review speed**: PRs become single-domain diffs; ownership and regression
  triage get unambiguous.
- **Extraction options stay open**: `MODULE_SPLIT_PLAN.md`'s Gradle-module,
  pack and split-APK futures all become mechanical moves. The `api` package
  is exactly the seam each of them needs. This beats rewrites.
- **Tests land where they run**: engine code inside domains is JVM-testable
  today; boundaries make that the norm.
- **No user-visible change**: same APK, same applicationId, same behavior;
  strings, prefs keys and intent contracts are preserved.

## Sequence

1. ✅ **`re/` domain** — facade + gate + seven relocation batches (feature/re,
   dex, the four leaf packages, bytecode+compare, the apk layer). An upstream
   UI-wave rebase sits in between. `ArchRulesTest` enforces the boundary end
   to end.
2. **Follow-up slices inside `re/`** — flip the ratcheted consumers to the
   gateway. Decouple the eight apk screens from the host shell. Retire their
   ratchet entries.
3. **Second domain** — the viewer families or the tools hubs, one domain per
   PR, using the template above.
4. **Shared-layer hygiene** — drain the `util → ui`, `util → feature` and
   `data → feature` back-edges and absorb the stray `utils` package.

## Non-goals

No Gradle modules in this change. No behavior changes. No split APKs. Under
the UI freeze, no screen redesigns. Moved surfaces relocate verbatim and keep
their existing wave gates. Rebuilding them against `MpFields` / `UiButtons` /
`BaseDialog` happens in later coordinated slices. Those slices come after the
owning wave closes. Vendored trees are untouched.
