# Three-layer architecture standard

Status: mandatory design direction for future MP-Manager changes.

Read this standard before editing UI, editor, or storage code.
Apply this standard to every new feature and every repaired flow.
Do not wait for a full application rewrite before applying it.

## 1. Architecture goal

Separate UI, business rules, and data access completely.
Give every state exactly one authoritative owner.
Make each dependency point toward the business layer.
Keep platform details outside business rules.

The three layers are:

| Layer | Responsibility |
| --- | --- |
| UI | Display state and collect user input |
| Business | Apply rules and own document state |
| Data | Load and save external state |

## 2. Technology boundaries

Keep MP-Manager UI in Java and XML.
Do not introduce Kotlin or Compose into UI pages.
Business code may use Java, Kotlin, or C++.
Choose the language that fits the existing business engine.
Do not rewrite working business code only to change its language.
Keep Kotlin and C++ implementation details behind business APIs.
Do not expose JNI types or native handles to UI code.
Do not introduce a new dependency-injection framework.

## 3. Package ownership

```text
ui/                 Java Activities, Fragments, Adapters, and UI bindings. Maps to :mp-ui.
res/layout/         XML page, row, and dialog layouts. They live under mp-ui/src/main/res/layout.
domain/             Business models, use cases, and repository interfaces. Maps to :mp-core.
data/               Repository implementations and storage adapters. Maps to :mp-data.
app/                Composition root and object wiring. Stays in :app.
feature/ re/ mcp/ privilege/ plugins/ and pure util/
                    Business engines and services without screens. They map to :mp-core.
ui/viewer/elf/      SO editor screens, CFG views, and function detail screens. Maps to :mp-ui.
re/api/             Re-family gateway services, contracts, and shared data classes.
re/cfg/             Adapter for legacy CFG models used by the gateway.
                    It now lives in :mp-core at re/api/CfgLegacyAdapter.java.
ui/apk/             APK tool screens, including ARSC editor and query screens. Maps to :mp-ui.
mcp/                Business services exposed through ports; keep them screen-free. Maps to :mp-core.
util/               Pure helpers live in :mp-core. UI-bound helpers live in :mp-ui.
                    Example: RenameUtil lives in :mp-ui.
```

Put every Activity, Fragment, Dialog, and screen interaction under `ui/`.
Keep business engines in their owning domain.
Expose domain capabilities through public APIs.
Do not let feature modules own screens.

Serve `ui/viewer/elf/` screens from `re.api` gateway services only.
Do not import `re.elf` internals into UI code.
Keep the ARSC editor, querier, config UI, and tree adapter under `ui/apk/`.

## 4. Dependency rules

UI code may call business APIs.
Data code may implement business repository interfaces.
Business code must not import UI or data implementation code.
Business code must not import Android UI types.
Data code must not import UI code.
UI code must not import data implementation classes.

Only the composition root may know both UI and data implementations.
Use the existing composition root for wiring.
Do not place business rules in the composition root.

Enforce these rules in `ArchRulesTest`.
Do not add allow-list entries for new violations.

## 5. UI rules

Convert business results into UI text at the UI boundary.
Keep business error codes out of resource files.
Keep storage keys and file formats out of UI controllers.

Treat `CodeEditor` as a display and input control.
Route undo actions through the business session.
Do not use the widget as the owner of business history.

## 6. Business rules

Use business models for text, ranges, revisions, and results.
Do not pass `Context`, `Intent`, `View`, or `Activity` into business APIs.
Do not pass storage implementation types into UI APIs.
Do not return UI strings from business use cases.
Return typed results such as `Success`, `NotFound`, or `SaveFailed`.

Run business operations against an immutable document snapshot.
Validate a candidate result before applying it.
Leave the document unchanged when validation fails.
Leave history unchanged when validation fails.

Use Java for the current editor session and undo implementation.
Keep existing Kotlin and C++ business engines behind their public APIs.

## 7. Data rules

Implement business repository interfaces in the data layer.
Convert storage records into business models at this boundary.
Convert storage failures into business results.
Keep file formats, preference keys, and database details in this layer.
Run storage work away from the UI thread.
Do not display feedback from the data layer.

## 8. Editor document ownership

Use `EditorDocument` as the only authoritative state for an open document.

```text
EditorDocument
├── DocumentId
├── TextBuffer
├── revision
├── savedRevision
└── UndoHistory
```

`TextBuffer` must support the existing paged editor implementation.
Do not require every document to become one full in-memory `String`.
Increment `revision` after every successful document change.
Record the revision of the last successful save in `savedRevision`.
Derive the dirty state from document revisions.
Do not maintain a second independent dirty flag in the UI.

Treat editor widgets as projections of the document.
Treat tab titles as projections of document state.
Treat navigation panels as projections of document content.
Do not treat `tab.content` as another authoritative document.
Do not treat `ClassTree` as the owner of open-tab editor history.

Keep one undo history owner.
Do not maintain parallel business and Sora histories.
Disable Sora history with `CodeEditor.setUndoEnabled(false)`.
Read `canUndo` and `canRedo` from the business session.
Route toolbar undo and redo actions through the business session.

Use one `ContentListener` to convert view edits into business batches.
Suppress business recording during initial attachment and session replay.
Do not record the initial `setText` event as an edit.
Apply view-originated session changes synchronously on the UI thread.
Do not write a view-originated edit back into the same view.
Mark session-originated replay explicitly so its listener cannot record it again.
Keep business history when the view recreates its `Content`.

Retain the business session across view recreation.
Do not persist undo history across process death in this slice.
Give Sora only the current page projection for paged documents.
Do not construct one full `Content` for a large paged document.

## 9. Editing rules

Use `EditorSession` for every document mutation.

```java
session.apply(batch);
session.undo();
session.redo();
```

Create one history entry for each `EditBatch`.
Keep every edit in a batch atomic.
Do not save files during `apply`, `undo`, or `redo`.
Do not update external class models during those operations.
Do not write temporary files as a hidden side effect.

## 10. Save rules

Use `SaveDocument` for every explicit save.
Pass the current document snapshot to `DocumentRepository`.
Perform the storage mutation in the data implementation.
Update `savedRevision` only after a successful save.
Compare the current revision with the submitted revision first.
Keep the document dirty when the user edited during the save.
Keep the document and history unchanged after a failed save.
Retain in-flight save completion and result delivery across recreation.

Distinguish model commits, recovery writes, source replacement, and archive write-back.
Give each operation its own business contract.
Do not label a staging-file write as a source-document save.
Keep DEX model commits separate from final DEX image commits.
Keep archive confirmation and archive updates outside document saving.
Keep recovery storage separate from the source-document repository.
Keep save-copy operations separate from saving the source document.
Introduce a family-specific repository only when its vertical slice starts.

## 11. Clear-method contract

Implement `ClearMethod` as a business use case.
Accept only the document identity, method name, and method signature.
Read the current document snapshot for every calculation.
Do not derive method signatures or registers from a stale `ClassDef`.

Locate the `.method` and `.end method` lines in that snapshot.
Compute the empty body from the current method declaration.
Generate one method-range `EditBatch`.
Run the existing smali validation against the candidate result.
Reject abstract and native methods.

Apply the candidate through `EditorSession`.
Do not call `saveClassDef` during this operation.
Do not call `saveSmali` during this operation.
Do not write the smali file during this operation.
Do not mark the tab as saved after this operation.
Remove the legacy direct-save path when the new flow lands.

## 12. Navigation and temporary files

Generate navigation data from the current document snapshot.
Use `SmaliNavigationQuery` for method, field, and string lists.
Use the same snapshot for method-body and flow views.
Refresh those projections after apply, undo, and redo.

Do not let `clearMethod` refresh a temporary file.
Do not use a temporary file as authoritative document state.
Generate a temporary parser input only when a legacy parser requires it.
Let the navigation data adapter own that temporary input.
Regenerate it from the current snapshot for every read.

## 13. Concurrency and lifecycle

Compute business edits away from the UI thread when needed.
Use the existing execution adapters.
Do not create ad-hoc threads in business or UI code.
Check the document revision before applying a background result.
Discard stale results instead of overwriting newer user input.

Retain `EditorSession` through the existing UI state holder.
Keep cursor, selection, and IME state in the UI layer.
Keep document text and history in the business layer.

## 14. Clear-method acceptance tests

Verify every condition with an executed test:

1. Clear one method through one atomic edit batch.
2. Undo restores the exact original text.
3. Redo applies the empty body again.
4. Clear and undo perform zero repository writes.
5. Navigation content follows clear, undo, and redo.
6. Failed validation changes neither text nor history.
7. Calculations use the current snapshot, not an old class model.
8. Save persists only after an explicit user action.
9. A failed save preserves the dirty state.
10. A concurrent edit during save preserves the dirty state.
11. View recreation preserves the undo history.
12. A font change does not modify the document or its history.

Run plain JUnit tests for business rules.
Use fake repositories for business tests.
Run instrumented tests for the real editor binding.
Run the architecture gate with every change.

## 17. Editor-family rollout

Apply this standard to every editor.
Cover text, paged text, DEX, hex, ARSC, translation, bytecode, and native editors.
Cover web workspaces, databases, manifest, image, organizer, and theme editors too.
Keep viewer-only surfaces outside the editor migration.
Do not add undo to an editor that did not offer it.
Do not change intentional auto-save into manual save during layering.
Run auto-save through the same business save use case and repository.
Never let a control write storage directly.
Do not create a separate architecture for each editor.

Share the document, session, edit-batch, revision, and history rules.
Keep parser rules inside each editor's business package.
Give each editor family only the repository interface it needs.
Do not create one giant storage API for every editor.

Complete the DEX clear-method slice as the reference implementation.
Freeze the shared contracts before starting parallel editor migrations.
Assign each editor family a separate vertical slice.
Keep shared-kernel edits with one owner.
Use separate worktrees when independent lanes need conflicting shared files.
Reconcile every lane before the final verification gate.

## 18. Architecture verification

Extend the existing `ArchRulesTest` scanner.
Scan Java and Kotlin sources.
Do not add another source parser or test library.
Cover imports, inline qualified names, and reflection strings.

Apply the domain-independence rule to every new business package immediately.
Apply the data-to-UI ban to every new data adapter immediately.
Apply the UI-to-data ban to every migrated screen immediately.
Expand each rule as slices migrate.
Do not add legacy allow-lists to make unfinished slices pass.
Do not claim full separation until the rules cover the whole tree.

Allow repository wiring only in the existing application composition root.
Use `App.java` and the existing `ServiceLocator` for object assembly.
Do not treat editor ViewModels or screens as composition roots.

Run business tests as plain JUnit tests.
Use fake repositories for apply, undo, redo, save, and failure tests.
Test concurrent edits with JDK latches and references.
Do not add Mockito or Robolectric for this work.

Run real editor binding tests on the emulator.
Cover recreation, typeface changes, dirty state, and visible save failures.
Record the exact instrumented command and test count.
Do not claim that PR CI executed emulator coverage.
The current PR workflow runs JVM tests only.


## 21. Gradle module ownership

The module split is complete.
Verify every change with the gate scan.

Keep dependencies one-way: `:mp-ui -> :mp-core <- :mp-data`.
Do not add a direct `:mp-ui -> :mp-data` edge.
Make `ServiceLocator` in `:app` the single meeting point for composition.
