# Domain boundaries plan — high cohesion, low coupling

Status: **plan for discussion — no code moves until the maintainer agrees with
the direction.** Companion to [`MODULE_SPLIT_PLAN.md`](MODULE_SPLIT_PLAN.md):
same goals, achieved with package boundaries inside the single module instead
of new Gradle modules. UI relocation during this work is governed by the
freeze rule in the [UI consistency plan](UI_THEME_CONSISTENCY_PLAN.md)
("Module split interaction") and `agent.md` §0 rule 12.

Updated: 2026-12-13.

## Why

Every cross-domain `import` is a promise that the importing code knows the
exporting code's internals. Measured on this checkout (source-import scan,
2026-12-13):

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
mode. Concrete examples on main today: `ApkInfoDialogs` (2,564 lines) mixes
file-management dialogs with the decompilation surface; `util/misc/EditorTasks`
imports feature classes; twelve files under `ui/main` construct
reverse-engineering Activities directly.

## The rule (two sentences)

1. A domain is a vertical slice: its engines **and** its screens live together,
   and code outside the domain may only touch it through its `api` package.
2. Dependencies point downward only: every domain may use the shared layer
   (`ui/common`, the generic editors in `ui/editor`, `util`, `data`,
   `privilege`, `plugins`); nothing may reach *up* or *sideways* into another
   domain's internals.

## Domains

| Domain | Contents today | api surface |
| --- | --- | --- |
| `re/` | RE engines + RE screens: `feature/{re,dex,arm64,jasm,translation,dumper,diff}`, the RE half of `feature/apk`, the BytecodeViewer and Compare families from `ui/viewer`/`ui/editor` | `ReFacade` (six methods), `ReCapabilities`, `ReContract` |
| `viewer/` (later) | document/image/media families in `ui/viewer` | `ViewerFacade` |
| `tools/` (later) | `feature/system` hubs, database/sqlite viewers | per-hub facades |
| shared layer | `ui/common`, `ui/editor` generic editors, `util`, `data`, `privilege`, `plugins`, `domain` | open to all; depends on nothing above |

Package paths inside `re/` shorten (`feature.dex` → `re.dex`): one-time import
rewrite now instead of perpetual depth, and the boundary rule becomes one
sentence — outside code imports `re.api.*` and nothing else of `re`.

## Enforcement without Gradle modules

A host-side JVM test (`ArchRulesTest`) scans source imports and fails on:

- anything outside `re/` importing `re.*` other than `re.api.*`;
- anything inside `re/` importing `ui.main`, `feature.files`, `ui.viewer` or
  `feature.system`.

Violations present at adoption are recorded in an explicit allow-list inside
the test; each PR must shrink that list, never grow it. A UI ratchet
(forbidden raw `MaterialAlertDialogBuilder` / `new EditText(` outside
`ui/common`) joins after the UI freeze lifts; it is sketched in the test but
disabled until then. The gate runs on the existing PR CI workflow — the
boundary is enforced by machines, not by review vigilance.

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
  strings, prefs keys and intent contracts are preserved. Redundancy cleanup
  riding along is limited to the moved code (the runtime-library provisioning
  pattern exists seven times; the first consolidation lands inside the `re/`
  move, the remaining copies migrate in later dedicated PRs).

## Sequence

1. `re/` pilot: `re/api` facade + `ArchRulesTest` + the twelve seam call-sites
   migrated, then five move batches with the inventoried redundancy cleanup
   riding along.
2. After `re/` proves the pattern: the same treatment for the viewer families
   and the tools hubs, one domain per PR.
3. Shared-layer hygiene: drain the `util → ui`, `util → feature` and
   `data → feature` back-edges (18 files) and absorb the stray `utils` package.

## Non-goals

No Gradle modules in this change, no behavior changes, no split APKs, and —
under the UI freeze — no screen redesigns: moved surfaces relocate verbatim
and keep their existing wave gates; rebuilding them against `MpFields` /
`UiButtons` / `BaseDialog` happens in later coordinated slices after the
owning wave closes. Vendored trees are untouched.
