# Domain boundaries — high cohesion, low coupling

Status: **adopted**. The `re/` domain is built and enforced. This document
describes the structure on `re/domain-boundary`. It also records the rules for
extending it.

See [`MODULE_SPLIT_PLAN.md`](../MODULE_SPLIT_PLAN.md) for the companion plan.
It has the same goals. It uses package boundaries inside the single module.
It does not add new Gradle modules.

UI relocation during domain moves obeys the freeze rule. See the
[UI consistency plan](UI_THEME_CONSISTENCY_PLAN.md) ("Module split
interaction"). See also AGENTS.md §4.12.

Updated: 2026-12-26.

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

> **Amendment 2026-12-26 (central UI).** This amendment supersedes the
> vertical-slice UI placement. A domain owns its engines and supplies
> capability through its `api` package. All screens — Activities,
> Fragments, Dialogs and screen interaction — live under `ui/`. Features
> and domains do not own main UI. See `docs/UI_STANDARD.md` §17 and
> `docs/PUBLIC_APIS.md`. The historical wording below stays for the
> record; the screen clause is superseded.

1. A domain is a vertical slice of capability. Its engines live in the
   domain. Its screens live under `ui/` per the central-UI rule. Code
   outside the domain may only touch it through its `api`
   package. (The earlier wording "engines **and** screens live together"
   is superseded 2026-12-26.)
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
| `re/arm64` | 16 | Shared ARM64/ARM32 engine & ELF32 support (14 main + 2 tests; legacy UI removed in favor of `SOEditorActivity`) |
| `re/apk` | 70 + 4 sub-packages | Arsc editor family, Jiagu unpack/dump, dex tool engines, signing trio, Il2Cpp dumper, `frida/`, `loginjection/`, `deepopt/`, `privacy/` |
| `re/compare` | 9 | CompareDex/Axml/Hex/Text screens + dialogs, ElfComparer |
| `re/diff` | 9 | Hex/Axml diff engines + text-source abstraction |
| `re/translation` | 9 | Arsc translation activity/engine, dictionary UI, JSON engine |
| `re/cfg` / `re/decompile` / `re/disasm` / `re/elf` / `re/pseudocode` | 12 | NativeRe engine family: control-flow graph, Ghidra decompiler, Capstone bridge/analyzer, ELF analysis, pseudocode |
| `re/ui` | 6 | NativeRe screens: NativeReActivity, CfgDialog/CfgView, ElfCompareActivity chrome, FunctionDetailDialog — **placement superseded 2026-12-26**: screens centralize under `ui/`; the engines stay in the domain |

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

Current ratchet state (2026-12-26 re-scan): the gate records exact
`source -> target` pairs. `RULE1_ALLOWED` holds 94 pairs across 42 files.
`RULE2_ALLOWED` holds 9 pairs across 8 files. The new counts are not
comparable with the 2026-12-22 numbers. The scanner now also reads inline
fully qualified names and string constants. Every pair names its resolving
batch. A pair with no live violation fails as stale.

The 2026-12-26 waves pruned 22 resolved pairs. `re/` holds one real
`ui.main` edge: `ApkSignatureTools` → `SignatureKeyDialog` (W3/D3). The
`DexTools` renderer edge remains. `re.api` imports no `feature.*` type. The
parser classes live in the shared `nativelib/` package.

### Re-scan 2026-12-26

The 2026-12-22 gap is closed. Rule 2 now bans `feature.apk`. The gate scans
inline fully qualified names and string constants.

The parser classes moved to the shared `nativelib/` package on 2026-12-26.
All 14 production consumers and 2 test consumers re-pointed. The old
`feature/apk/nativelib` tree is deleted. No manifest, layout or reflection
reference remains.

The 2026-12-26 waves also moved `FileIconSpec`, `MyDrawerLayout` and
`UIHelper` to `ui/common` and inverted the five `MainActivity` dialogs to
`ReHost`. `re/` → `ui.main` measures one real edge:
`ApkSignatureTools` → `SignatureKeyDialog`. That edge waits for the W3/D3
dialog split.

The remaining Rule 2 pairs are the W3 riders and the two `DexTools` edges.
The W3 riders are `ApkEditorSwitcher`, `ApkInstallAnalysis`,
`ApkPermissionAnalyzer`, `DocumentsProviderInjector`, and `FlutterToolsDialog`
in `DefaultReGateway`.

An audit checked every `RULE1_ALLOWED` pair against the source tree on
2026-12-26. The gate fails on any pair with no live violation, so the list
stays honest by construction.

The remediation plan and the resequenced order live in
[`MODULE_SPLIT_PLAN.md`](../MODULE_SPLIT_PLAN.md) §5, "Code-state review,
2026-12-22". Do not resolve this gap in this document.

## Extending the domain

### Adding a capability to re/

1. **Affinity check.** Do the candidate's engines and tests form one
   family? Do its only outside consumers belong to the same feature? Then
   it belongs in the domain. Its screens move to `ui/` per the central-UI
   rule; they do not enter the domain.
2. **Move, don't rewrite.** Do a `git mv` (rename detection keeps history),
   the package declaration, intra-family imports, manifest entries, facade
   call-sites. Under the UI freeze that is the entire diff. Do not edit
   rendering or interaction. See AGENTS.md §4.12.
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
