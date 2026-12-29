# Developer interface usage guide

Status: internal contributor guide for branch `fix/layer-compliance` (PR #362), before merge into `upstream/main`.
This guide shows how to obtain interfaces, call them, handle results, and test them.
It does not replace mandatory standards or the public SDK contracts.

Read these documents together:

- [Three-layer architecture standard](THREE_LAYER_ARCHITECTURE.md): layer ownership and dependency direction.
- [Interface style standard](INTERFACE_STYLE.md): port naming, signatures, and wiring rules.
- [UI standard](UI_STANDARD.md): screen and dialog component rules.
- [Public API catalog](PUBLIC_APIS.md): searchable entry points and extension locations.
- [Third-party plugin guide](THIRD_PARTY_PLUGINS.md): external plugin and tool-pack development.

## 1. Choose the correct audience and entry point

Internal app code uses host interfaces and composition roots.
External plugins must use only `plugin-sdk/` and public SDK contracts.
Do not expose `ServiceLocator`, `domain/`, or `data/` internals as a plugin ABI.

| Need | Use this entry point | Do not use |
| --- | --- | --- |
| Cross-layer business or storage capability | Domain port interface through `ServiceLocator.get().<port>()` | `new *PortImpl(...)` in UI or business code |
| Pure stateless business rule | Declared factory or singleton handle, then an instance method | Static `*Rules.method(...)` calls from `ui/` |
| Project or repository workflow | Domain port interface and domain model | Storage record classes or UI widgets in the port |
| Host navigation into reverse engineering | `ReGateway` through `ReGatewayHolder.gateway()`, or an existing `ServiceLocator` port | `DefaultReGateway`, `re.impl.*`, or direct activity class lookup |
| Privileged command or file action | `PrivilegeManager` public API (`ShellSession`, `PrivilegeManager.Files`) | `Runtime.exec("su")`, direct `sh`, or `privilege.internal.*` |
| Background work and UI delivery | `AppExecutors` | Raw `new Thread`, ad-hoc executor pools, or unmanaged main handlers |
| Dialog chrome, bounded scroll, or feedback | Existing components in `ui/common` listed in `PUBLIC_APIS.md` | Private copies of font, scroll, or one-line feedback wrappers |
| External plugin feature | `plugin-sdk` interfaces and lifecycle callbacks | Host `ServiceLocator` or concrete app classes |

## 2. Obtain domain ports through `ServiceLocator`

`App.java` calls `ServiceLocator.init(this)` during application startup.
Feature or UI callers call `ServiceLocator.get()` and request an interface.
`ServiceLocator.get()` throws when startup did not initialize the locator.
Callers must never call `init` again or construct a `PortImpl` themselves.

Most locator methods return a stateless adapter and create a new adapter per call.
Do not assume two calls return the same Java object identity.
`ServiceLocator` returns interface types for cross-layer capabilities.

### 2.1 Typed port example

Use `BottomBarItemsPort` instead of raw preference strings for bottom-bar items.

```java
import java.util.List;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;

BottomBarItemsPort port = ServiceLocator.get().bottomBarItems();
List<BottomBarItem> normalItems = port.load(false);
List<BottomBarItem> selectionItems = port.load(true);
List<BottomBarItem> defaults = port.defaults();
port.save(false, normalItems);
```

Keep these rules when using settings ports:

- Pass `selectionBar = true` only for selection-bar state.
- Preserve stored preference keys and serialized item formats.
- Add named typed methods for new settings instead of new raw string keys.
- `AppSettingsPrefsPort` retains generic key methods for legacy and shared settings.
- Do not expand generic string-key access into new typed domain features.

### 2.2 Port defaults and domain types

Some ports expose `default` methods backed by pure rules.
Call those methods on the port instead of duplicating parsing or defaults.
Domain ports return domain models, Java collections, enums, or typed results.
Do not pass display strings, resource IDs, or UI positions across a business boundary.

## 3. Use pure domain rules safely

Pure rules contain no Android dependencies and run in plain JUnit.
Check whether a class exposes a `defaultInstance` field or a `defaultInstance()` method.
Use the form declared by that class and call instance methods on the result.

For UI code, never call a `*Rules` class method statically such as `FooRules.parse(...)`.
The `ArchRulesTest` static-rule gate allows `FooRules.defaultInstance.method(...)` with a normal import.
Never hide a domain reference inside split strings or reflection strings.

### 3.1 Signature and list rules

The following examples exist in this branch and are production-wired:

```java
import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureRules;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinFilterRules;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinFilterRules.SortOrder;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinItem;

import java.util.List;

ApkSignatureRules signatures = ApkSignatureRules.defaultInstance;
boolean v1Only = signatures.isV1Only("V1, V2");              // false
boolean debugCert = signatures.isDebugCert("CN=Android Debug"); // true

RecycleBinFilterRules listRules = RecycleBinFilterRules.defaultInstance;
List<RecycleBinItem> filtered = listRules.filterAndSort(
        items, query, SortOrder.DELETION_TIME);
```

Map UI menu positions to domain enums at the UI boundary.
Do not pass menu indices into domain methods.

```java
private RecycleBinFilterRules.SortOrder sortOrder() {
    switch (sortMode) {
        case SORT_MODIFIED_TIME:
            return RecycleBinFilterRules.SortOrder.MODIFIED_TIME;
        case SORT_NAME:
            return RecycleBinFilterRules.SortOrder.NAME;
        default:
            return RecycleBinFilterRules.SortOrder.DELETION_TIME;
    }
}
```

`filterAndSort` returns a new list and leaves the input list order unchanged.
Selection keys must use `RecycleBinItem.key()` consistently.

## 4. Convert web preview models at the public seam

Get project and workspace data through `WebPreviewPort`.
Use `ServiceLocator.get().webPreviewPort()` to obtain the port.
`WebPreviewDataMapper` belongs to `data/` and remains package-private; UI must not import it.

When a legacy feature engine or picker still expects feature model records, use `WebPreviewModelMapper`.
The mapper lives in `feature/webpreview/model/` and uses no Android types.

```java
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebPreviewModelMapper;

WebPreviewPort port = ServiceLocator.get().webPreviewPort();
WebProject domainProject = port.resolveInitialProject(requestedProjectId);

io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject legacyProject =
        WebPreviewModelMapper.toFeatureProject(domainProject);
```

Choose mapper methods by direction:

| Source object | Target object | Mapper method |
| --- | --- | --- |
| Feature `WebProject` | Domain `WebProject` | `toDomainProject(src)` |
| Domain `WebProject` | Feature `WebProject` | `toFeatureProject(src)` |
| `List<domain WebProject>` | `List<feature WebProject>` | `toFeatureProjects(src)` |
| Domain `ProjectStructureReport` | Feature `ProjectStructureReport` | `toFeatureReport(src)` |
| Feature `ProjectStructureReport` | Domain `ProjectStructureReport` | `toDomainReport(src)` |

Mapper conversions copy list containers and return `null` for a `null` DTO.
They convert null lists to new empty `ArrayList` instances.

## 5. Mutate and save editor documents through `EditorSession`

`EditorSession` is the mutation owner for an open editor document.
Do not keep a second dirty flag or mutate the editor widget as authoritative state.

### 5.1 Atomic text edits

Build `EditBatch` with `EditBatch.of(baseRevision, edits)`.
Each edit uses `[start, end)` ranges in ascending, non-overlapping order.
Pass `session.document().revision()` as the base revision when starting from current state.

```java
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.ApplyResult;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;

static ApplyResult replaceRange(EditorSession session, long start, long end, CharSequence text) {
    EditBatch batch = EditBatch.of(
            session.document().revision(),
            List.of(TextEdit.replace(start, end, text)));
    return session.apply(batch);
}
```

Check both `applied()` and `reason()` on `ApplyResult`.
Handle `REVISION_CONFLICT` by reading a fresh snapshot instead of forcing stale edits.
Treat `EMPTY_BATCH` and `VALIDATION_FAILED` as non-applied outcomes.

Use `suppressRecording(true)` only for initial attachment, alignment, or session replay.
Always restore `suppressRecording(false)` in `finally`.

```java
session.suppressRecording(true);
try {
    session.apply(batch);
} finally {
    session.suppressRecording(false);
}
```

Route user undo and redo through `session.undo()`, `session.redo()`, `canUndo()`, and `canRedo()`.
Derive dirty state from `session.document().isDirty()`.

### 5.2 Explicit save

Use `SaveDocument` with one `EditorSession` and its `DocumentRepository`.
Keep the `SaveDocument` instance scoped to that session.

```java
import java.util.concurrent.CompletableFuture;

import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveDocument;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;

SaveDocument saveUseCase = new SaveDocument(session, repository);
CompletableFuture<SaveResult> future = saveUseCase.save();
```

The session holder must retain the in-flight `CompletableFuture` across configuration changes.
`SaveDocument` calls `session.markSaved(...)` only when the persisted revision still matches current state.
Do not call `markSaved` manually after asynchronous storage work.
Use `repository.saveCopy(snapshot, target)` only for explicit save-copy operations, not source saving.

## 6. Call reverse-engineering capabilities through `ReGateway`

`App.java` binds `ReGateway` at application startup through `ReGatewayHolder.bind(...)`.
Callers use `ReGatewayHolder.gateway()` or an existing `ServiceLocator` method that delegates to it.
Callers must never call `ReGatewayHolder.bind` themselves.

Prefer `ServiceLocator` when an existing locator method already exposes the required port.
Use `ReGateway` directly for navigation Intent factories that it exposes.

Intent factory methods return `null` when unavailable or outside their route contract.
The host controls activity launch and result handling.

```java
import android.app.Activity;
import android.content.Intent;

import io.github.abdurazaaqmohammed.re.api.ReContract;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;

ReGateway gateway = ReGatewayHolder.gateway();
Intent intent = gateway.nativeReIntent(context, file, originalFile, archive, entry);
if (intent != null) {
    activity.startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
}
```

Keep archive-update request codes and result-code handling in the host caller.
Do not import `DefaultReGateway` or other `re.impl.*` classes from consumers.

## 7. Use privilege and concurrency APIs safely

### 7.1 Privileged commands

Use only public types from `privilege/api`.
`PrivilegeManager.shell()` never returns `null`; an unauthorized channel returns an explicit-error session.
Check channel permission before relying on success, and always inspect command results.

```java
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

ShellSession shell = PrivilegeManager.shell();
if (!shell.isGranted()) {
    throw new IllegalStateException("Required privilege channel is not granted");
}
ShellSession.Result result = shell.exec("getprop ro.build.version.sdk", 10L);
if (!result.success) {
    int exitCode = result.exitCode;
    String errorOutput = result.stderr;
}
```

Pass timeout values in seconds to `exec(command, timeoutSeconds)`.
Use `ShellSession.ShellResult` only for APIs that return that record (`exitCode`, `output`, `error`, `isSuccess()`).
Do not mix the two result shapes on one call.

For elevated file work, prefer `PrivilegeManager.Files` operations.
Use `stageForRead(...)` for readable staging and `writeBack(...)` for explicit staged writes.
Never invoke shell `su` or `sh` directly from UI or business code.

### 7.2 Executors and UI delivery

Choose the executor by task lifetime:

| Task shape | API | Lifecycle owner |
| --- | --- | --- |
| Ordinary I/O work | `AppExecutors.io().execute(task)` | Shared pool |
| CPU-bound work | `AppExecutors.cpu().execute(task)` | Shared pool |
| Joinable long-lived worker | `AppExecutors.dedicatedWorker()` | Caller must shut down |
| Bounded parallel fan-out | `AppExecutors.fixedWorkerPool(size)` | Caller must shut down |
| Debounce or periodic work | `AppExecutors.dedicatedScheduler(label)` | Caller must shut down |

Post results back with `AppExecutors.runOnUiIfAlive(activity, action)`.
If the activity is finishing or destroyed when delivery runs, that callback is dropped.

```java
import android.app.Activity;
import android.widget.TextView;
import java.util.function.Supplier;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

static void loadTextAsync(Activity activity, TextView target, Supplier<String> loader) {
    AppExecutors.io().execute(() -> {
        String value = loader.get();
        AppExecutors.runOnUiIfAlive(activity, () -> target.setText(value));
    });
}
```

## 8. Reuse UI and utility contracts without wrapper copies

### 8.1 Dialog construction, font, and scroll

Use `BaseDialog.builder(context)` for new dialogs and `builder.getContext()` for content views.
`DialogUtil.showHorizontal(builder)` shows the dialog and keeps buttons horizontal; it does not apply app fonts by itself.
Call `DialogUtil.applyAppFont(dialog)` after showing an `AlertDialog` when chrome fonts need explicit application.

`KeyboardUtil.boundedScroll(context, body)` creates a `NestedScrollView` with the body attached.
It applies the 55% screen cap, 48dp minimum viewport, window chrome, and button-panel overflow rules.
Do not wrap that result in another `NestedScrollView` or call `addView` on the same child again.

```java
import android.app.Activity;
import android.content.Context;
import androidx.annotation.LayoutRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

static AlertDialog showBoundedForm(Activity activity, @LayoutRes int layoutRes, @StringRes int titleRes) {
    MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
    Context dialogContext = builder.getContext();
    android.view.View body = BaseDialog.inflate(dialogContext, layoutRes);
    NestedScrollView scroll = KeyboardUtil.boundedScroll(dialogContext, body);
    AlertDialog dialog = DialogUtil.showHorizontal(builder
            .setTitle(titleRes)
            .setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok, null));
    DialogUtil.applyAppFont(dialog);
    return dialog;
}
```

For XML dialog roots, use `DialogScrollView` or an existing layout pattern from the screen family.
Custom full-height bodies may use `KeyboardUtil.boundedScroll(context, body, 1.0f)` intentionally.
Call `AppFont.applyTo` on programmatic body text views that the chrome helper does not visit.

### 8.2 Feedback

Call `MpFeedback.show(activity, message, bottomBarAnchor)` directly for activity feedback.
Pass the page bottom bar or `null` when the page has none.
The helper falls back safely for finishing activities, hidden anchors, missing anchors, and keyboard states.

Do not create a new `MpFeedback` overload or a one-line `feedback(...)` wrapper in each class.
Retain a wrapper only when it owns a real policy, such as cross-context resolution, selection guards, or dialog-window anchoring.
Follow `UI_STANDARD.md` section 7 for retained dialog-window and action feedback cases.

### 8.3 Hashing and ELF checks

Do not copy SHA-256 factory or lowercase hex loops into feature classes.

```java
import java.security.MessageDigest;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

static String hashParts(byte[] first, byte[] second) {
    MessageDigest digest = HashUtil.newSha256();
    digest.update(first);
    digest.update(second);
    return HashUtil.toHex(digest.digest());
}

static boolean isLoadableElfCandidate(java.io.File file) {
    return FileUtils.hasElfMagic(file); // strict four-byte magic check
}
```

Choose ELF helpers by contract:

- `FileUtils.hasElfMagic(file)` checks file bytes strictly and never trusts filename extension.
- `FileUtils.isElfFile(file)` keeps filename-extension fallback for general file-opening discovery.
- Use strict magic checking before loading downloaded native libraries.

`HashUtil.newSha256()` throws `IllegalStateException` if the algorithm is unavailable.
Existing database fingerprint APIs may wrap missing algorithms in `IOException`; preserve that public contract.

## 9. Test interfaces at the correct layer

### 9.1 Plain JUnit for rules and ports

Run domain tests on the JVM with JUnit4.
Do not add Mockito or Robolectric for domain tests.
Call pure rules through their declared singleton or factory handle.
Use small fake port implementations for workflow tests that cross repository boundaries.

Existing test models to copy:

| Pattern | Reference test in this branch |
| --- | --- |
| Pure rules with typed enum inputs | `domain/apk/ApkSignatureRulesTest.java` |
| Pure filtering and immutable output checks | `domain/recyclebin/RecycleBinFilterRulesTest.java` |
| Fake repository/port workflow | `domain/player/media/MediaQueueBuilderFakePortWorkflowTest.java` |
| Real editor session save semantics | Search `app/src/test/java` for existing `SaveDocument` tests |
| Production mapper contract | `feature/webpreview/model/WebPreviewModelMapperTest.java` |

Test behavior and outcomes rather than source strings.
Make sure each new rule method has a real production caller before merge.
`UnwiredRulesRatchetTest` requires zero unwired singleton rules.

### 9.2 Instrumented binding tests

Use instrumentation tests when proving Android widget, dialog, or lifecycle binding.
Run against the isolated `.editorregression` package on an attached emulator.

Example command from the repository root:

```bash
./gradlew :app:connectedLiteDebugAndroidTest \
  -PeditorRegressionBuild \
  "-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.files.RecycleBinFilterBindingInstrumentedTest" \
  --console=plain
```

Never install a regression APK over a production package to run tests.
Reuse existing fixture and preference-restore helpers in nearby instrumented tests.
Do not modify production data or preference formats without explicit test cleanup.

## 10. Standards for a new feature

`AGENTS.md` section 1 defines document precedence when two documents conflict.
Report a conflict instead of resolving it silently.
The rules below are the minimum bar for a new feature on this branch.

### 10.1 Architecture and model standards

| Area | Required standard | Gate or check |
| --- | --- | --- |
| UI ownership | Put new screens, dialogs, adapters, and UI callbacks under `ui/`. | `ArchRulesTest` central-UI and screen gates |
| Domain ownership | Put business models, use cases, rules, and repository interfaces in `domain/`. | Domain independence gate |
| Data ownership | Put repository implementations, storage keys, formats, and conversion in `data/`. | Data/UI independence gates |
| Dependencies | Point dependencies toward domain contracts. Use public APIs between modules. | Import and inline-FQCN scans |
| Domain types | Use pure Java values, enums, and records for new models. Never put `Context`, `View`, or `Activity` in domain signatures. | `INTERFACE_STYLE.md` §5 and D1 |
| Port naming | Name new cross-layer interfaces `*Port` and data implementations `*PortImpl`. | `INTERFACE_STYLE.md` §2 |
| Wiring | Construct `PortImpl` only in composition root. Return interface types from `ServiceLocator`. | Composition-root rules |
| Business decisions | Keep validation, branch priority, sorting, filtering, and state transitions in domain rules or use cases. | Plain JVM JUnit tests |
| Production delegation | Wire every new rule method into a real production call path. Remove test-only or speculative rule methods. | `UnwiredRulesRatchetTest` cap 0 |
| Results and errors | Return typed results or enums from business use cases. Map codes to `R.string` in UI. | Domain independence rules |
| Stored contracts | Preserve preference keys, stored formats, Intent extras, callbacks, and result codes unless a migration slice explicitly changes them. | Behavior and migration tests |
| No bypass strings | Do not split FQCNs or hide dependencies in reflection strings to fool architecture scans. | `ArchRulesTest` FQCN and reflection rules |

Prefer named typed methods for new settings.
Do not add new raw preference string keys to business code.
Keep format migrations inside the data layer and test old-format reads explicitly.

### 10.2 UI standards

- Build new screens with a scaffold from `UI_STANDARD.md` §3 or document the reason for an exception.
- Declare static page and dialog structure in XML. Keep Java for inflation, binding, and events.
- Build every first-party dialog with `BaseDialog.builder`. Build dialog widgets with `builder.getContext()`.
- Use `MpFields` for fields and `UiButtons` for buttons. Keep every touch target at least 48dp.
- Show popup menus with `PopupMenus.show`. Do not create a raw `PopupMenu`.
- Send activity feedback with `MpFeedback.show`. Keep dialog-window, action, service, or receiver exceptions with a reason comment.
- Resolve colors through `ThemeRegistry` and theme tokens. Do not infer colors from theme identifiers.
- Apply fonts with `AppFont.applyTo` and preserve bold and italic styles.
- Use `start` and `end` layout and padding attributes. Do not use `left` or `right` attributes.
- Give every icon button a content description. Mark decorative duplicate icons appropriately for accessibility.
- Keep monospace text only for data text and pager text.
- Keep state restoration explicit for text, queries, tabs, and list scroll positions after recreation.

Put user-visible strings in string resources.
Use these source files:

| Language | Path | Rule |
| --- | --- | --- |
| English | `app/src/main/res/values/strings.xml` | Required for every new string key |
| Simplified Chinese | `translations/zh-rCN/strings.xml` | Required for every new string key |
| Arabic | `translations/ar/strings.xml` | Add the key when the screen already has Arabic strings |

Reuse an existing string key when its meaning matches.
Keep format arguments identical across all locale entries.

### 10.3 Platform, storage, and lifecycle standards

- Route privileged operations through `PrivilegeManager` public APIs. Never execute raw `su` or `sh`.
- Use `AppExecutors` for background work. Never create ad-hoc threads or unmanaged executors.
- Copy streams with `FileUtils` instead of adding another copy loop.
- Run storage I/O off the main thread and return typed failure results.
- Stage replacement files before publishing them. Verify destination write success before deleting any source.
- Cancel or ignore stale background results after newer user input or a revision change.
- Do not write source storage from a widget callback as an implicit side effect.
- Preserve explicit-save versus auto-save contracts for an editor family.
- Release file handles, sessions, workers, callbacks, and dialog listeners on teardown.

### 10.4 Size, exemption, and review standards

- Keep every new Java source file at or below 600 lines.
- Lower frozen caps only when line count shrinks. Delete a cap entry when the file reaches 600 lines or less.
- Delete stale frozen entries when you delete a file.
- Do not add new allow-list entries to architecture or UI tests for new code.
- Expand `D3_IN_SCOPE_UI_PACKAGES` when a migrated UI package becomes data-free.
- Prune stale exact-pair entries from `ArchRulesTest` in the same change that removes the live edge.
- Do not use `// shortcut:` for convenience. State the concrete limit and upgrade condition in that comment.
- Keep `shortcut:` exemptions at or below the frozen budget of 24.

Before finishing, review the diff against `AGENTS.md` §5.
Record the satisfied §5 rules in the pull request description.
Run hygiene checks on imports, reflection strings, and class-name references before deleting code.

### 10.5 Documentation and verification standards

- Register new cross-domain public APIs in `PUBLIC_APIS.md` in the same commit.
- Name at least one real consumer in each `PUBLIC_APIS.md` entry.
- Write new or changed documentation and commit messages in ASD-STE100.
- Run `check-ste100.py` on every changed Markdown file and commit message.
- Write plain JUnit4 tests for domain rules and fake-port workflow tests.
- Do not add Mockito or Robolectric for domain workflow tests.
- Test success, empty input, invalid input, failure, cancellation, and stale-result branches that apply.
- Run real Android binding tests on an isolated `.editorregression` package.
- Record the exact command, exit status, test count, and material scope limits.
- Never claim unexecuted device coverage or full-suite passes.

## 11. How to separate a new feature into three layers

### 11.1 Build a greenfield feature in this order

1. **Freeze the user and storage contract.**
   Write down inputs, outputs, error cases, storage formats, preference compatibility, and lifecycle behavior.
   Decide whether saving is explicit or automatic before writing UI callbacks.
2. **Design domain models and results first.**
   Use immutable records for values and enums for state and failure reasons.
   Define the port from what the business workflow needs, not from what the storage API exposes.
3. **Write pure rules and the use case next.**
   Put ordering, validation, formatting, and branch priority in pure domain code.
   Inject `*Port` interfaces into use cases that coordinate side effects.
4. **Write fake-port JUnit tests before the UI wiring.**
   Capture inputs in fake ports and return success, failure, and cancellation outcomes.
   Confirm business behavior without Android classes.
5. **Implement the data adapter.**
   Implement `*PortImpl` in `data/` and keep `Context`, `Uri`, database, filesystem, and preference APIs there.
   Convert storage errors into domain results and reuse `FileUtils` and `AppExecutors`.
6. **Wire only in composition root.**
   Add an interface-returning method on `ServiceLocator` or an existing public factory.
   Keep implementation construction out of UI and domain code.
7. **Build the UI binding.**
   Put the screen in `ui/` with XML, a scaffold, standard components, resource strings, and state restoration.
   Map domain enums to strings in UI and deliver async results with `AppExecutors.runOnUiIfAlive`.
8. **Enroll and verify.**
   Add D3 scope when the UI package is data-free.
   Run unit, architecture, cap, UI, and affected device gates before merge.

### 11.2 Complete blueprint: export a checksum manifest

NOTE: The classes in this blueprint are illustrative and do not exist in the repository yet.
Use them as a shape template when implementing a similar feature.

Goal: export a sorted SHA-256 manifest to a user-selected SAF file.

| Layer | Illustrative files | Responsibility |
| --- | --- | --- |
| Domain models and port | `domain/files/hash/HashExportPort.java` | Nested records, typed status enum, and storage port |
| Domain rule | `domain/files/hash/HashManifestRules.java` | Pure sorting and line formatting |
| Domain use case | `domain/files/hash/ExportHashManifest.java` | Validation, rule call, and port delegation |
| Data adapter | `data/files/hash/HashExportPortImpl.java` | SAF `ContentResolver` output and error mapping |
| Composition | `app/ServiceLocator.java` | Return `HashExportPort` interface to callers |
| UI | `ui/files/HashExportActivity.java` + XML layout | SAF picker, progress state, string mapping, feedback |

**Domain port** (`HashExportPort.java`):

```java
package io.github.abdurazaaqmohammed.domain.files.hash;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface HashExportPort {
    record Entry(String relativePath, String sha256Hex) {}
    record Destination(String storageToken) {}
    enum Status { SUCCEEDED, EMPTY_SELECTION, INVALID_DESTINATION, WRITE_FAILED }
    record Result(Status status) {}

    CompletableFuture<Result> writeText(String content, Destination destination);
}
```

**Pure rule** (`HashManifestRules.java`):

```java
package io.github.abdurazaaqmohammed.domain.files.hash;

import java.util.Comparator;
import java.util.List;

public final class HashManifestRules {
    public static final HashManifestRules defaultInstance = new HashManifestRules();

    private HashManifestRules() {}

    public String formatSorted(List<HashExportPort.Entry> entries) {
        if (entries == null) return "";
        List<HashExportPort.Entry> valid = entries.stream()
                .filter(e -> e != null && e.relativePath() != null && e.sha256Hex() != null)
                .sorted(Comparator.comparing(HashExportPort.Entry::relativePath))
                .toList();
        StringBuilder out = new StringBuilder();
        for (HashExportPort.Entry e : valid) {
            out.append(e.sha256Hex()).append("  ").append(e.relativePath()).append('\n');
        }
        return out.toString();
    }
}
```

**Use case** (`ExportHashManifest.java`):

```java
package io.github.abdurazaaqmohammed.domain.files.hash;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public final class ExportHashManifest {
    private final HashExportPort port;

    public ExportHashManifest(HashExportPort port) {
        this.port = Objects.requireNonNull(port);
    }

    public CompletableFuture<HashExportPort.Result> run(
            java.util.List<HashExportPort.Entry> entries, HashExportPort.Destination destination) {
        String content = HashManifestRules.defaultInstance.formatSorted(entries);
        if (content.isEmpty()) {
            return done(HashExportPort.Status.EMPTY_SELECTION);
        }
        if (destination == null || destination.storageToken() == null
                || destination.storageToken().isBlank()) {
            return done(HashExportPort.Status.INVALID_DESTINATION);
        }
        return port.writeText(content, destination);
    }

    private static CompletableFuture<HashExportPort.Result> done(HashExportPort.Status status) {
        return CompletableFuture.completedFuture(new HashExportPort.Result(status));
    }
}
```

Notice that the use case formats domain text and validates input before touching the port.
It never imports `Context`, `Uri`, `View`, or Android resources.

**Data adapter** (`HashExportPortImpl.java`):

```java
package io.github.abdurazaaqmohammed.data.files.hash;

import android.content.Context;
import android.net.Uri;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import io.github.abdurazaaqmohammed.domain.files.hash.HashExportPort;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public final class HashExportPortImpl implements HashExportPort {
    private final Context appContext;

    public HashExportPortImpl(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public CompletableFuture<Result> writeText(String content, Destination destination) {
        if (destination == null || destination.storageToken() == null) {
            return CompletableFuture.completedFuture(new Result(Status.INVALID_DESTINATION));
        }
        return CompletableFuture.supplyAsync(() -> {
            Uri target = Uri.parse(destination.storageToken());
            try (OutputStream out = appContext.getContentResolver().openOutputStream(target, "wt")) {
                if (out == null) return new Result(Status.WRITE_FAILED);
                FileUtils.copyFile(
                        new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)), out);
                out.flush();
                return new Result(Status.SUCCEEDED);
            } catch (Exception e) {
                return new Result(Status.WRITE_FAILED);
            }
        }, AppExecutors.io());
    }
}
```

The data adapter uses the storage format `"wt"` and `ContentResolver` inside `data/`.
It converts failures to `WRITE_FAILED` and never emits user-visible strings.

**Composition root method** (add inside `ServiceLocator`):

```java
public HashExportPort hashExportPort() {
    return new HashExportPortImpl(appContext);
}
```

**UI binding after the SAF picker returns a destination token**:

```java
ExportHashManifest useCase = new ExportHashManifest(ServiceLocator.get().hashExportPort());
HashExportPort.Destination destination = new HashExportPort.Destination(storageToken);
useCase.run(entries, destination).whenComplete((result, error) ->
        AppExecutors.runOnUiIfAlive(activity, () -> {
            HashExportPort.Status status = error != null || result == null
                    ? HashExportPort.Status.WRITE_FAILED : result.status();
            switch (status) {
                case SUCCEEDED:
                    MpFeedback.show(activity, activity.getString(R.string.hash_export_done), bottomBar);
                    break;
                case EMPTY_SELECTION:
                    MpFeedback.show(activity, activity.getString(R.string.hash_export_empty), bottomBar);
                    break;
                default:
                    MpFeedback.show(activity, activity.getString(R.string.hash_export_failed), bottomBar);
                    break;
            }
        }));
```

The UI converts domain status to resource strings and decides how to show feedback.
Add the three `hash_export_*` string keys to the required locale files before compiling the UI snippet.
It passes `bottomBar` or `null` according to its layout.

**Fake-port JUnit checks to include**:

```java
String[] captured = {null};
HashExportPort fakePort = (content, destination) -> {
    captured[0] = content;
    return CompletableFuture.completedFuture(
            new HashExportPort.Result(HashExportPort.Status.SUCCEEDED));
};
ExportHashManifest useCase = new ExportHashManifest(fakePort);
HashExportPort.Result result = useCase.run(
        List.of(new HashExportPort.Entry("b.txt", "22"),
                new HashExportPort.Entry("a.txt", "11")),
        new HashExportPort.Destination("test-token")).get(2, TimeUnit.SECONDS);

assertEquals(HashExportPort.Status.SUCCEEDED, result.status());
assertEquals("11  a.txt\n22  b.txt\n", captured[0]);
```

Also test fake `EMPTY_SELECTION`, `INVALID_DESTINATION`, `WRITE_FAILED`, and an exceptionally completed future.
Add a device binding test that writes through a real test `ContentProvider` or cache-backed destination.
Verify the written bytes on disk, not just a success Snackbar.

### 11.3 Separate an existing tangled feature safely

Use a different sequence when changing an existing working feature:

1. **Record behavior before moving code.**
   Run existing unit and device tests first. Record preference keys, Intent extras, callbacks, result codes, and stored formats.
2. **Separate decisions from side effects in place.**
   Identify pure conditions and view/storage calls. Extract pure rules with minimal parameters and wire exact production callers immediately.
3. **Prove production delegation.**
   Never merge a helper that only tests call. Delete speculative methods or defer the use case when no faithful call site exists.
4. **Define the port and move storage code.**
   Introduce a domain `*Port` and a data `*PortImpl`. Keep storage bodies behaviorally identical during the first extraction.
5. **Move screens verbatim when moving packages.**
   Change package paths, imports, manifest entries, and facade references only. Do not restyle or rebuild a screen in a move commit.
6. **Rebuild UI in a separate slice.** Migrate layouts, scaffolds, and standard controls after the move lands.
   Migrate layouts, scaffolds, and standard controls only after the move lands and its checks pass.
7. **Replace shell upward calls with host ports or callbacks.**
   Remove direct `MainActivity` and `ui.main` references through existing public interfaces. Never add new `ui.main` imports to `feature/` or `re/`.
8. **Reconcile ratchets and caps.**
   Prune stale allow-list entries and lower caps after each verified wave. Add D3 scope when a UI package becomes data-free.
9. **Verify and document.**
   Run fake-port tests and affected real device tests. Update `PUBLIC_APIS.md` and structural memory when the package boundary changes.

## 12. Add or change a public interface

Follow this sequence for a new cross-layer capability:

1. Search `docs/PUBLIC_APIS.md` and `domain/` for an existing port before adding one.
2. Define a domain `*Port` interface with consumer-owned methods and domain types.
3. Put its `*PortImpl` implementation in `data/` (or an existing public engine factory for business engines).
4. Add a `ServiceLocator` method returning the interface type; construct `PortImpl` only inside composition root.
5. Add a real UI or business consumer that calls through the interface.
6. Add plain JUnit tests with fake ports or direct pure calls.
7. For newly migrated UI packages, add the package to `D3_IN_SCOPE_UI_PACKAGES` in `ArchRulesTest`.
8. Register the public entry point, path, consumer, and extension location in `docs/PUBLIC_APIS.md`.
9. Lower frozen caps when your change reduces file line counts.
10. Run the focused gates below and record only executed results.

Verification commands:

```bash
# Same line-count gate that CI runs explicitly.
./gradlew :app:testFullDebugUnitTest \
  --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' \
  --no-build-cache --console=plain

# Full non-cached JVM suite, including ArchRules and DesignRulesCompliance.
./gradlew :app:cleanTestFullDebugUnitTest :app:testFullDebugUnitTest \
  --no-build-cache --console=plain

# UI component compliance and documentation checks.
python3 tools/check-ui-system.py --files <changed-java-files>
python3 tools/check-ste100.py <changed-markdown-files>
git diff --check
```

## 13. Branch availability before PR #362 merges

Some interfaces predate PR #362, while others come from broader branch migration or the recent cleanup.
Developers on `upstream/main` cannot call any branch-only row until PR #362 merges.

| API or behavior | Available in this branch | In `upstream/main` before merge |
| --- | --- | --- |
| `ServiceLocator` and composition-root wiring | Yes | Yes |
| `EditorSession`, `SaveDocument`, `DocumentRepository` | Yes | Yes |
| `WebPreviewPort` and `RecycleBinItem` | Yes | Yes |
| `UiPrefsPort` and `BottomBarItemsPort` (earlier branch port migrations) | Yes | No |
| `ReGateway`, `ReGatewayHolder`, `PrivilegeManager`, `AppExecutors` | Yes | Yes |
| `DialogUtil.applyAppFont`, `KeyboardUtil.boundedScroll` | Yes | Yes |
| `ApkSignatureRules` with production install-analysis callers | Yes | No |
| `RecycleBinFilterRules` and `RecycleBin.Entry` as `RecycleBinItem` | Yes | No |
| `WebPreviewModelMapper` public feature mapper | Yes | No |
| `HashUtil.newSha256` and strict `FileUtils.hasElfMagic` | Yes | No |
| `boundedHeightSpec` button-overflow compensation on both bounds | Yes | No |

When rebasing another branch onto `upstream/main` before merge, expect missing-symbol errors for branch-only APIs.
Either merge after PR #362 lands or cherry-pick the specific interface commit and its production tests together.
Do not copy a branch-only implementation into `upstream/main` without its port wiring and tests.
