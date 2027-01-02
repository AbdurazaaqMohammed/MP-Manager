# Shell-coupled util methods — remediation plan

Status: plan only. No work starts from this file alone. Each item lands as
its own PR with tests.

Related: `docs/REDUNDANCY_REDUCTION_PLAN.md` slice 6.
`docs/COMPLETED_PLANS.md` records the module split that this plan unblocks.

## 1. Problem

Three util methods hold real behavior coupling to `MainActivity`. They call
shell navigation members. Param widening cannot fix them. This plan records
the fix shape per item.

Counted 2026-12-25 on `feat/settings-section-rebuild`. The mechanical
upward-import fixes landed first. These three items remain. When they land,
the Layer-0 upward rule reaches zero exceptions.

## 2. Item S1 — `StorageUtil.populateStorageUI`

`util/io/StorageUtil.java` line 223. The method takes `MainActivity` and
calls `ctx.runFromDrawer`, `ctx.loadFolderInPane`, `ctx.rss`, and
`ctx.lastPaneSelected`. This is shell UI orchestration. It sits in the
wrong layer.

Steps:

1. Grep for callers. A 2026-12-25 scan found none outside the shell.
2. If no caller exists, delete the method. Record the deletion in the PR.
3. If the shell calls it, move the method into `MainActivity` verbatim.
   Keep the row layout logic unchanged. Leave the storage-info queries in
   `StorageUtil`.

Verification: `./gradlew :app:compileLiteDebugJavaWithJavac` exit 0. A
focused instrumented run of the sidebar storage row shows the same rows.

## 3. Item S2 — `RenameUtil` multi-rename chain

`util/io/RenameUtil.java` holds 13 `MainActivity` references. The chain
`showMultiRenameDialog` → `showRenamePreview` → `executeRename` calls
`rss`, `loadFolderInPane`, `refreshPaneAfterChange`, `flashPaneItem`, and
`runFromDrawer`. These are shell navigation calls.

Two fix shapes. Pick one per PR:

- Shape A (move): move the three methods into `MainActivity`. The methods
  are rename logic, not shell logic, so the file grows. Keep the diff
  mechanical.
- Shape B (interface): extend `PaneNavigationController.Host` in
  `feature/files` with the members the chain needs. `MainActivity` already
  implements that interface. `RenameUtil` then takes a `Host` parameter.
  Prefer Shape B. It keeps rename logic out of the shell.

Constraint: behavior stays identical. Dialog order, sort behavior, and
error paths do not change.

Verification: full JVM suite exit 0. A device smoke of the multi-rename
dialog on a folder and inside a zip.

## 4. Item S3 — gate the layer rule

After S1 and S2 land, add Rule 3 to `ArchRulesTest`:

- Forbid imports of `ui.main.*` and `feature.*` from `util/`, `data/`,
  and `privilege/`.
- Seed the allow-list at the count measured on the day of the change.
- Shrink only. A grown list fails the test.

Record the measured count in the test comment with the date.

## 5. Non-goals

No behavior changes. No DI framework. No new abstraction beyond the Host
interface members. Vendored trees stay out of scope.
