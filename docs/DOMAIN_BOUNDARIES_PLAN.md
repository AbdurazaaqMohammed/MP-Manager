# Domain boundaries — high cohesion, low coupling

Status: **adopted** — the `re/` domain is built and enforced; this document
describes the structure as it exists on `re/domain-boundary` and the rules for
extending it. Companion to [`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md):
same goals, achieved with package boundaries inside the single module instead
of new Gradle modules. UI relocation during domain moves is governed by the
freeze rule in the [UI consistency plan](UI_THEME_CONSISTENCY_PLAN.md)
("Module split interaction") and `agent.md` §0 rule 12.

Updated: 2026-12-13.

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

The practical effect: no domain can be changed, moved, tested or deleted
without dragging others along — the "edit one thing, break everything" failure
mode. Concrete examples on the pre-move tree: `ApkInfoDialogs` (2,566 lines)
still mixes file-management dialogs with the decompilation surface — its
thirty imports of relocated classes are ratcheted and flip to the gateway in
the follow-up slice, but the class itself remains split-candidate;
`util/misc/EditorTasks` imports feature classes; nine files under `ui/main`
still import relocated `re.*` classes directly (down from twelve constructing
Activities pre-move) — all ratcheted for the gateway flip.

## The rule (two sentences)

1. A domain is a vertical slice: its engines **and** its screens live together,
   and code outside the domain may only touch it through its `api` package.
2. Dependencies point downward only: every domain may use the shared layer
   (`ui/common`, the generic editors in `ui/editor`, `util`, `data`,
   `privilege`, `plugins`); nothing may reach *up* or *sideways* into another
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
| `re/ui` | 6 | NativeRe screens: NativeReActivity, CfgDialog/CfgView, ElfCompareActivity chrome, FunctionDetailDialog |

Outside the domain, the RE half of the old `feature/apk` tree is gone; the
file-management half stays (`APKExtractorActivity`, `ApkInfoDialogs`,
`Aapt2*`, install/framework/overlay tooling, `flutter/`, `nativelib/`) together
with `dumper/` beside `feature/system` — both decided out of `re/` (2026-12-13).

Every moved screen keeps its manifest entry, prefs keys, intent extras and
strings; no stored class name survives the move (`forName`/string-FQN scan is
clean). The relocation touched imports, package declarations, manifest
entries, facade call-sites and a small set of package-private → public
visibility widenings on shared-editor helpers the compare screens already
used as package siblings.

## Enforcement without Gradle modules

A host-side JVM test (`ArchRulesTest`) scans source imports and fails on:

- **Rule 1** — anything outside `re/` importing `re.*` other than `re.api.*`;
- **Rule 2** — anything inside `re/` importing `ui.main`, `feature.files`,
  `ui.viewer` or `feature.system`;
- **Rule 3** (ratchet sketch, disabled until the UI freeze lifts) — raw
  `MaterialAlertDialogBuilder` / `new EditText(` outside `ui/common`.

Violations present at adoption are recorded in explicit allow-lists inside
the test. The lists are a **ratchet**: they shrink, never grow — every entry
names the batch that resolves it (a relocation, or a gateway flip), and the
entry dies in that batch's commit. The gate runs on the existing PR CI
workflow — the boundary is enforced by machines, not review vigilance.

Current ratchet state (2026-12-13): Rule 1 records the retained apk
file-management half, the shell/util/data/mcp consumers of relocated
classes, and the composition root; Rule 2 records the DexTools renderer
import, the compare picker's FileIconSpec read, and eight apk-family screens
whose signature/install/arsc/frida/privacy flows still reach the host shell.
All of these resolve in dedicated follow-up slices.

## Extending the domain

### Adding a capability to re/

1. **Affinity check.** The candidate's engines, screens and tests form one
   family? Its only outside consumers belong to the same feature? Then it
   belongs in the domain.
2. **Move, don't rewrite.** `git mv` (rename detection keeps history), package
   declaration, intra-family imports, manifest entries, facade call-sites.
   Under the UI freeze that is the entire diff — no rendering or interaction
   edits ride along (agent.md §0 rule 12).
3. **Consumers.** Outside call-sites flip to `re.api` (preferred, grows
   `DefaultReGateway`) or take a ratchet entry naming the resolving batch.
4. **Ratchet bookkeeping.** Entries that the move resolves die in the same
   commit series; entries the move surfaces are added with their batch named.
5. **Verify.** Five-source-set compile, both unit-test flavors green,
   `ArchRulesTest` 3/3, plus a `forName`/string-FQN/prefs scan when the move
   touches Activities.

### Spinning up a second domain

The `re/` pilot doubles as the template (viewer/ and tools/ are sketched in
the table below):

1. Create `x/api` (facade interface + contract constants + host callbacks) and
   `x/impl` (composition-root binding) — copy the shape of `re/api` +
   `re/impl`.
2. Extend `ArchRulesTest` with the same two rules scoped to the new domain
   (an `insideXDomain()` predicate and the matching import checks), seeded
   with an honest allow-list.
3. Move families one batch at a time, per the checklist above.
4. Keep the shared layer shared: `ui/common`, generic `ui/editor`, `util`,
   `data`, `privilege`, `plugins` stay open to every domain.

### Anti-patterns

- Importing domain internals from outside — CI fails; route through the api
  package instead.
- Cross-domain imports (`re/` → `viewer/` internals and so on) — domains talk
  through facades, not each other's internals.
- Logic edits riding in a move commit — moves are reviewable only when the
  diff is honestly mechanical; refactors land as their own commits.
- FQN-ifying call-sites in retained files to survive a move — update the
  import instead; the body text should read exactly as before.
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
  pack and split-APK futures all become mechanical moves — the `api` package
  is exactly the seam each of them needs — instead of rewrites.
- **Tests land where they run**: engine code inside domains is JVM-testable
  today; boundaries make that the norm.
- **No user-visible change**: same APK, same applicationId, same behavior;
  strings, prefs keys and intent contracts are preserved.

## Sequence

1. ✅ **`re/` domain** — facade + gate + seven relocation batches (feature/re,
   dex, the four leaf packages, bytecode+compare, the apk layer), upstream
   UI-wave rebase in between; enforced by `ArchRulesTest` end to end.
2. **Follow-up slices inside `re/`** — flip the ratcheted consumers to the
   gateway, decouple the eight apk screens from the host shell, then retire
   their ratchet entries.
3. **Second domain** — the viewer families or the tools hubs, one domain per
   PR, using the template above.
4. **Shared-layer hygiene** — drain the `util → ui`, `util → feature` and
   `data → feature` back-edges and absorb the stray `utils` package.

## Non-goals

No Gradle modules in this change, no behavior changes, no split APKs, and —
under the UI freeze — no screen redesigns: moved surfaces relocate verbatim
and keep their existing wave gates; rebuilding them against `MpFields` /
`UiButtons` / `BaseDialog` happens in later coordinated slices after the
owning wave closes. Vendored trees are untouched.
