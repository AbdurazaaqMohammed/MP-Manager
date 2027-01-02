# PR #362 follow-up fixes

Status: repairs merged; device acceptance continues.
Date: 2026-12-30.
Updated: 2027-01-02.
Review: [PR #362](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/362).

This document records work that remains after the PR review.
The user approved merging with the documented device verification limits.
Merge approval does not establish complete application acceptance.
Use separate changes for production repairs and unrelated test maintenance.

## Current acceptance status

PR #380 and the follow-up repairs through PR #432 are merged.
The latest media cleanup fixture passed its three-method class and seven-method related group.
The unchanged editor settings and status-strip group also passed fifteen methods.
The fixture waits for activity destruction before the next theme launch.
The prior activity otherwise clears the shared player queue after the next activity starts.
Read the [repair results](PR_362_REPAIR_RESULTS.md) for exact commands and separate failed and passing evidence.

The latest full run stopped after 622 completed methods from 1,207 expected methods.
It recorded 614 passes, two failures, six assumption skips, and an input-dispatch ANR.
The framework failure records a GitHub DNS error.
The settings failure predates the focus-clear repair.
The ANR record does not identify a blocking call.
Read the [incomplete run evidence](evidence/pr362-incomplete427-evidence.zip).

Complete application acceptance remains open.
The full suite has no passing complete run after the latest fixture repairs.
Intermittent DjVu provisioning, ARM execution, API 24 provisioning, and the intended device matrix remain open.
Do not combine separate focused passes into a passing full-suite result.

## 1. Evidence and limits

| Item | Observed result |
| --- | --- |
| Full device source | `9c5826e82cd96c212ddf45525e122252fcad3e5a` |
| Comparison baseline | `12d6cba34922a21e0187abdb6523c381d3abf27e` |
| Device | `emulator-5556`, Android 17, API 37, 16 KiB memory pages |
| Installed package | `io.github.abdurazaaqmohammed.MPManager.editorregression` |
| Full device run | 1,159 methods: 1,014 passed, 134 failed, 11 assumption skips |
| Failing classes | 77 |
| Baseline replay | 134 selected methods across 77 classes |
| Initial baseline outcomes | 116 failures, 14 passes, four comparisons inconclusive after a process crash |
| Candidate focused replay | 19 methods: 16 passed, two failed, one crashed |
| Original code check | [CI run 52610485925](https://github.com/AbdurazaaqMohammed/MP-Manager/actions/runs/52610485925) passed at `e74abca6f` |

The baseline replay used separate instrumentation processes for each selected class.
The full candidate run used one instrumentation invocation.
The replay retained package data between installations.
These conditions do not establish identical process, network, preference, or installed-library state.

Both revisions failed 116 selected methods during the initial baseline comparison.
Stack comparison found 73 identical pairs and 35 pairs with incidental differences only.
Six Capstone pairs identify the same immediate missing-JNI cause through different execution paths.
The icon-cache pair fails different assertions.
The DjVu timeout pair does not establish the same underlying cause.
Do not label all failures pre-existing from matching outcomes alone.

All 14 baseline-passing differences passed during candidate replay.
Five cases required the test repairs in section 2.
Nine passed without changes during individual replay.
Those nine passes do not resolve shared-process ordering failures.

Individual native writeback retries passed two methods on both revisions.
Both revisions also failed the SAF launch case before save validation.
Both revisions crashed during the hex writeback case's foreground-service startup.
Neither failure establishes successful writeback coverage.

Read the [full review evidence](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/362#issuecomment-8198879416).
Read the [LAN check evidence](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/362#issuecomment-8199401994).

Local evidence directory: `C:/Users/zaqas/AppData/Local/Temp/opencode/pr362-review/`.
The local directory is not a portable evidence archive.
Preserve relevant logs and XML reports with each follow-up change.

| Local artifact | Contents |
| --- | --- |
| `full-device-current/instrumentation.log` | Original complete candidate output |
| `full-device-current/completed.json` | Exact method names, statuses, and stacks |
| `full-device-current/completed.xml` | Parsed JUnit report |
| `full-device-current/apks/` | Candidate APKs and package metadata |
| `baseline-artifacts/` | Baseline APKs, source identity, and hashes |
| `baseline-comparison-final.json` | Exact selector mapping and initial comparison |
| `baseline-replay/` | Baseline class reports |
| `baseline-native-individual/` | Individual native writeback retries |
| `candidate-replay/` | Candidate retries after test repairs |

## 2. Repairs already complete

Do not reopen these repairs without new failing evidence.

| Commit | Repair | Verification |
| --- | --- | --- |
| `8b03f992e` | Preserve three legacy shortcut components through manifest aliases | Three manifest tests and three installed-component tests passed |
| `9844a5c98` | Correct Windows fixtures and a concurrent-save test race | The full JVM run passed 4,155 tests, with 12 skips |
| `9c5826e82` | Observe the DEX Save All result without consuming the shared queue | Four device tests passed twice |
| `d14a64c5f` | Update ApkInfo and UpdateUtil test contracts; copy Jiagu fixture entries through the central directory | All five affected device cases passed |
| `e74abca6f` | Check listener closure without assuming immediate port rebinding | Each flavor passed 68 focused JVM checks; CI passed |

The complete device suite has not passed after these repairs.
Do not subtract repaired cases from the original count and present the result as an executed run.
The latest LAN repair changes JVM test code only.

### PR #364 review scope

PR #364 does not complete the open repairs below.
Its review covers editor loading, translation import/export, comparison, native file operations, and cache changes.
The user also approved review of the later add-on migration and download changes.
The review disables unsafe Cortex removal from Settings.
These changes do not complete any open repair below.
The current emulator differs from the original PR #362 device.
The current `emulator-5556` runs Android 12, API 31, with 4 KiB memory pages and the x86_64 ABI.
Keep the original Android 17 evidence separate from these results.
Read the [PR #364 review record](PR_364_REVIEW.md) for executed commands and scope limits.

### PRs #365 through #367

[PR #368](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/368) combines the three reviews and the repairs.
The review leaves F01 through F10 open.
The API 31 emulator passed 26 focused tests at `931b78ce8`.
The boot tests do not verify F01 native editor writeback or F02 on 16 KiB devices.
The editor tests do not verify F07 history and dirty state.

F06: The first group run timed out during `ArscEditorPlusDialogsInstrumentedTest` setup.
The log shows `MainActivity` destruction before the new ARSC activity started.
The log does not identify which call removed the fixture or establish that removal caused the timeout.
Commit `64d7d9ed3` gives each ARSC test a separate file outside the cache.
All eight ARSC dialog tests passed in the final group.
Keep the original shared-process failures separate from this result.
Read the [review record](PR_365_367_REVIEW.md) for commands, counts, and limits.

### PRs #374 through #376

PRs #374, #375, and #376 are merged at `dd283c500`, `3c8153949`, and `43a2686e6`.
These PRs do not complete the open repairs F01 through F10.
Use the executed evidence below for the review scope only.

The review used two emulators.
`emulator-5556` ran Android 7.0, API 24, x86_64.
`emulator-5558` ran Android 12, API 31, x86_64, with a 1080x1920 screen.
The API 24 device skips tests that require API 29 or later.

PR #374 fixes:

- Sync the canvas wrapper visibility with the canvas view.
- Preserve scroll on option changes and use line jumps on equal rows.
- Include the last line in Select All and use theme colors.
- Keep RecyclerView tests in unified mode and add `CompareDexCanvasInstrumentedTest`.
- Passed checks: `CompareDexCanvasInstrumentedTest` and `CompareDexJumpInstrumentedTest` (5 tests).
- Passed checks: related compare tests (12 tests).
- Passed checks: JVM compliance tests and the line-count ratchet.

PR #376 fixes:

- Merge the main-branch translation keyboard fix.
- Detect visible IME insets after the dialog window resizes above the keyboard.
- Remove the obsolete picker body helper from `FilePickerDialogCapHelper`.
- Update the wrapped path visibility assertion in `TranslationExportImeInstrumentedTest`.
- Passed checks: `TranslationExportImeInstrumentedTest` (1 test).
- Passed checks: `KeyboardUtilBoundedScrollInstrumentedTest` and `BottomBarShortcutPickerDialogInstrumentedTest`.
- Open failures: `FilePickerDialogInstrumentedTest` and `SettingsControllerDialogInstrumentedTest`.
- These two failures also occur on the main baseline.

PR #375 fixes:

- Make the tar symlink assertion portable on Windows hosts.
- Update `HexEditorDialogsInstrumentedTest` and `ChecksumDialogsFeedbackInstrumentedTest` for the new contracts.
- Lower 12 frozen line caps after line-count reductions.
- Passed checks: full JVM suite at `1f9a26c5b` (4,279 tests, 0 failures, 12 skips).
- Passed checks: focused reruns of the two repaired instrumented tests (2 tests).
- A 33-test group passed except four known ImageViewer failures.
- Open failures: `DexJumpDialogInstrumentedTest` (3), `ImageViewerComicModeInstrumentedTest` (1), and `ImageViewerDialogsInstrumentedTest` (3).
- These failures belong to the existing F05, F07, and F09 work.

Do not treat these results as complete application acceptance.
The full device matrix still requires its prerequisites.

### PRs #377 and #378

PRs #377 and #378 are merged at `a0c87e97c` and `5ff7403ca`.
These PRs do not complete the open repairs F01 through F10.
Use the executed evidence below for the review scope only.

The review used `emulator-5556`, Android 7.0, API 24, x86_64, with a 1080x2400 screen.
The device skips tests that require API 29 or later.
The review did not execute the complete device suite.

PR #377 fixes:

- Fix the endpoint dialog neutral button compile error.
- Read DEX bytes before dexlib2 parsing to accept ZIP streams.
- Keep the endpoint report dialog open after export.
- Export endpoint reports on a background executor with unused file names.
- Merge `main` into the PR branch before the merge.

PR #377 checks:

- Passed checks: full JVM suite at `5ff7403ca` (4,306 tests, 0 failures, 12 skips).
- Passed checks: `check-ui-system.py` (0 violations) and `check-ste100.py` (0 long sentences).
- Passed checks: endpoint extractor, classifier, ARSC reader, adapter, menu, design, and line-cap tests.
- Passed checks: endpoint scan of a 6.5 MB APK.
- The scan found 7 URLs, 11 endpoints, 2 DEX files, and 26,590 ARSC strings.
- Passed checks: URL filter, search, progress dialog, clipboard copy, and export.
- Scope limit: the review did not exercise the MCP tool on the device.
- Scope limit: the review did not wait for the 44.86 MB sample APK scan to finish.
- Scope limit: the review did not run instrumentation tests for the endpoint dialog.

PR #378 fixes:

- Extract ARSC drawer and toolbar helpers to meet the frozen line caps.
- Shrink the frozen caps for `ArscTextActivity` and `DexEditorActivity`.
- Dismiss the toolbar title popup through the activity lifecycle.
- Use RTL-aware text direction and screen coordinates for the title popup.
- Refresh the title popup state on theme changes.
- Merge the updated PR head into `main` after the review merge.

PR #378 checks:

- Passed checks: full JVM suite at `5ff7403ca` (4,306 tests, 0 failures, 12 skips).
- Passed checks: `check-ui-system.py` (0 violations) and `git diff --check`.
- Passed checks: design, architecture, and line-cap tests.
- Passed checks: ARSC text drawer switch to DEX Editor Plus and back.
- Passed checks: the parked ARSC editor kept the edit, title, cursor, and undo history.
- Passed checks: title popup quick-tap copy, auto-dismiss, hold pin, and timer restart.
- Passed checks: the ARSC drawer returned to the table and discarded the edit.
- Scope limit: the review did not execute the API 29 editor instrumentation tests.
- Scope limit: the review did not execute an RTL layout check on the device.
- Scope limit: the review did not execute theme-change checks on the device.

### PR #379 review scope

[PR #379](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/379) changes Cortex terminal output, font controls, and session service lifetime.
This review leaves F01 through F10 open.
The terminal service checks do not verify the F01 background-operation service or native writeback.

Review repairs:

- Resolve the main-branch conflict after the terminal helper extraction changed.
- Inflate the font dialog from XML with the builder context.
- Restore the previous font preview on dismissal and save only after Done.
- Render the final output frame while the user reads scrollback.
- Keep Unicode pairs intact during backspace, overwrite, and split input.
- Count combining marks and wide characters for tab stops.
- Forward backspace controls to the transcript to keep chunk boundaries independent.
- Promote the terminal service during creation before processing a pending release.
- Permit service startup retries after rejection.
- Give the reconnect status a 48dp minimum target.
- Reject failed Git output before building the release archive path.

Executed evidence:

| Check | Exit status | Result |
| --- | ---: | --- |
| Focused JVM command below | 0 | 60 tests, no failures or skips |
| Full JVM and APK command below | 0 | 4,318 tests, no failures, 12 skips; both APKs built |
| Focused device command below | 0 | Nine tests: eight passed, one assumption skip; two runs |
| Release command below, first attempt | 1 | APK packaged; archive rejected an invalid Windows path |
| Release command below, after archive repair | 0 | Unsigned Lite release APK and archive completed |
| UI audit command below | 0 | Zero violations across two layouts and seven Java files |
| STE100 command below | 0 | Zero sentences above 20 words |
| `git diff --check` | 0 | No whitespace errors |

The final device run checked foreground service status and successful retry after a controlled startup rejection.
The first device run used the earlier service assertions.
The device used `emulator-5556`, Android 12, API 31, x86_64.
Both APK metadata files identified the isolated `.editorregression` packages before installation.
Cortex requires ARM, so the real PTY test skipped on this device.
The review did not verify real shell output, saturated paste interruption, or background shell survival.
The review did not verify API 37 service policy, 16 KiB native support, or the complete UI matrix.
The review did not execute the complete device suite.

Run commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.domain.system.linux.TerminalRulesTest' --tests 'io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripperTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.*' --console=plain
.\gradlew.bat :app:testFullDebugUnitTest :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
$env:ANDROID_SERIAL = 'emulator-5556'
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.system.linux.CortexShellUiInstrumentedTest,io.github.abdurazaaqmohammed.ui.system.linux.TerminalSessionServiceInstrumentedTest,io.github.abdurazaaqmohammed.ui.system.linux.CortexPtyInstrumentedTest' --console=plain
.\gradlew.bat :app:assembleLiteRelease --console=plain
python tools/check-ui-system.py --files app/src/main/AndroidManifest.xml app/src/main/java/io/github/abdurazaaqmohammed/domain/system/linux/TerminalTranscript.java app/src/main/java/io/github/abdurazaaqmohammed/feature/system/linux/AnsiStripper.java app/src/main/java/io/github/abdurazaaqmohammed/feature/system/linux/CortexPtySession.java app/src/main/java/io/github/abdurazaaqmohammed/ui/system/linux/CortexShellActivity.java app/src/main/java/io/github/abdurazaaqmohammed/ui/system/linux/CortexTerminalSession.java app/src/main/java/io/github/abdurazaaqmohammed/ui/system/linux/CortexTerminalStore.java app/src/main/java/io/github/abdurazaaqmohammed/ui/system/linux/TerminalSessionService.java app/src/main/res/layout/activity_cortex_shell.xml app/src/main/res/layout/dialog_cortex_font_size.xml app/src/main/res/values/strings_cortex_terminal.xml
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md
git diff --check
```

The first compile found a conflict-resolution call mismatch; the corrected build passed.
The release archive used `nogit` because the Gradle subprocess could not read Git identity.
The release APK lacks a signature because this environment has no release signing credentials.
Design review: the repair reuses shared controls and execution helpers, preserves module boundaries, and keeps Java files below their caps.
The dead-code scan found no remaining terminal references to the removed fields or helper.
No dependency changed.
Local command logs use the `pr379-` prefix under the Windows temporary directory.
Gradle XML reports supply the test counts; the device console prints an inconsistent completion count.
Keep the XML counts as the evidence.

### PR #380 review scope

Read [PR_380_REVIEW.md](PR_380_REVIEW.md) for the repairs, commands, counts, and limits.
The export tests passed on API 24 and API 31.
The full JVM suite passed 4,324 tests per flavor, with 12 skips.
These checks do not close F01 through F10.
A new API 31 baseline reproduced stale contracts and the symbol settings callback defect.
The baseline logs are under `build/pr362-baseline`.
The baseline contains incomplete classes and does not establish complete application acceptance.

### Repair work after PR #380

PR #380 merged at `8d07aafbf`.
Read [PR_362_REPAIR_RESULTS.md](PR_362_REPAIR_RESULTS.md) for the follow-up repair evidence.
PR #382 merged these production changes at `423bd8bc5`:

| Commit | Repair |
| --- | --- |
| `c37084fa0` | Restore JNI names for the pinned Capstone and Ghidra runtime |
| `c7fc194fb` | Promote the foreground service before idle shutdown |
| `970f456b2` | Retain AppOps scroll positions through asynchronous loading |
| `33c40c02a` | Keep bookmark sheets open after horizontal drags |
| `1867454d1` | Refresh business dirty state and build flowcharts from document snapshots |
| `1b9225677` | Preserve theme-pack palettes, field colors, fonts, and file-picker targets |
| `669a20bf4` | Transfer business undo history when a minimized text editor reopens |
| `ce4c51c91` | Keep dialog actions horizontal with readable wrapping labels |
| `d4ddf3159` | Use a shared graph frame with themed controls and 48dp targets |
| `258194d39` | Order release archive reads after selected packaging tasks |

Focused checks reached all four native writeback save assertions on API 31.
The API 24 editor replay passed nine supported methods.
The API 31 full-suite replay completed 819 methods before an input timeout.
It recorded 799 passes, 13 failures, and seven assumption skips.
The later API 31 merge-dialog and native-writeback replay passed all eight methods.
The API 37 device confirms 16 KiB pages.
The source-built AAPT2 pack now passes on that device.
Read [AAPT2_PACK.md](AAPT2_PACK.md) for source pins and verification limits.
PR #383 merged the DjVu repair at `6f7a99f26`.
The repair passes normal consent, verified download, and rendering on both page sizes.
Read [DJVU_PACK.md](DJVU_PACK.md) for the source and build record.
Do not close F01 through F10 from these focused results.
The original API 37 and 16 KiB matrix remains separate.

### Current repair status

The original findings below describe the review baseline.
Use this table and the repair results for the current status.
Do not repeat a completed repair only because its original finding remains in this document.

| Item | Completed repair or executed result | Remaining acceptance |
| --- | --- | --- |
| F01 | Foreground promotion repair merged; all four writeback cases passed on API 31 and API 37 | API 36 ordered cases passed; complete device matrix remains |
| F02 | JNI bindings repaired; AAPT2 and DjVu passed normal provisioning and execution on both page sizes | ARM execution and API 24 certificate-compatible provisioning |
| F03 | Current domain interfaces and fixture controls replace obsolete test contracts | API 36 ordered cases passed; complete device matrix remains |
| F04 | Progress observers use the current dialog contract; ARSC feedback observes Toast and Snackbar | API 36 ordered cases passed; complete device matrix remains |
| F05 | Shared dialog geometry, theme-pack palettes, fonts, graph chrome, and targets repaired | Complete gallery and device matrix |
| F06 | Cache-sensitive fixtures, icon comparisons, framework prompts, and lifecycle setup repaired | Complete shared-process replay |
| F07 | Dirty state, business history transfer, document snapshots, and compilation fixtures repaired | API 36 ordered cases passed; complete device matrix remains |
| F08 | Settings destination and symbol fixtures repaired; API 24 symbol class passed eleven methods | API 36 ordered cases passed; complete device matrix remains |
| F09 | Bookmark interception, selection fixtures, safety confirmations, network rows, and picker navigation repaired | API 36 ordered cases passed; complete device matrix remains |
| F10 | DjVu rendered after normal provisioning; fixed-document selection and quote replay passed | API 36 ordered cases passed; complete device matrix remains |

PR #386 merged AAPT2 support at `ee4fdc332` after CI run `53146419148` passed.
PR #389 merged font and ARSC feedback fixture repairs at `f1b62b292` after CI run `53150667632` passed.
PR #390 merged SQLite picker cancellation at `f19c8cdf9` after CI run `53151724299` passed.
PR #391 merged gallery frame waits at `4ebabb59d` after CI run `53155648851` passed.
PR #392 merged signing and media fixture repairs at `4fdae7b23` after CI run `53157562550` passed.
PR #393 merged reader and feedback fixture repairs at `f967375c5` after CI run `53163160402` passed.
The signing profile fixture now observes the temporary alias before asynchronous probing can replace it.
Seven profile tests passed on API 37.
The media fixture now confirms the immersive tutorial before sending Back to the focused dialog.
The media, reader feedback, and signing replay passed nine tests on API 37.
Each post-merge compliance command returned zero.
The latest two commands reused six cached passing tests.
Read [PR_362_REPAIR_RESULTS.md](PR_362_REPAIR_RESULTS.md) for exact commands, counts, failures, and scope limits.

The later reader fixtures passed both tests on API 36 and API 37.
The grouped reader, comparison, and archive-feedback replay passed eleven tests on API 36.
The original API 36 runner reported 1,204 tests and 44 failures before these later repairs.
ADB transport loss left only 875 complete protocol records.
Keep the runner summary separate from the incomplete protocol counts.
The complete updated ordered matrix remains open.
The Ukrainian fixture now restores framework application locales before closing settings activities.
The ordered API 36 locale, feedback, ARSC, and Jiagu group passed sixteen tests.
A broader replay completed fifty-two tests with one translation feedback observer failure.
The later focused MCP and translation group passed all seven tests.
The MCP fixture now waits for the named seeded rule before deletion.
Keep the ordered translation failure separate from its focused pass.
PR #397 merged the locale and MCP repairs at `1ad40f717` after CI passed.
Later ordered locale groups passed eleven tools tests and eight picker, password-manager, accessibility, and gallery tests.
A fresh API 36 full run uses these merged repairs and the provisioned prerequisites.
That run found an AAPT2 JNI link failure; compiler diagnostics now appear in assertion messages.
The API 37 full run retains its earlier source and locale leak.
A separate ordered AAPT2 replay exposed an inherited file-stream lock during global output flushing.
The runner now flushes command output only; the native regression test checks both output streams.
The repaired group completed twenty-three methods: twenty-two passed and one skipped by assumption.
Both full runs retain their original APKs and failure records.
The translation feedback fixture now isolates its hint preference and waits for the parsed model.
Its API 31 signing and translation group passed nine tests.
The earlier ordered feedback failure remains open pending verification.
PR #400 merged the translation setup repair at `7dba45b3c` after CI passed.
The broader API 31 and API 36 replays each passed all fifty-two tests with complete protocol records.
The API 31 plugin replay passed seven tests after sample installation.
Neither focused result replaces the active full-suite results.
The API 36 framework and network replay passed fourteen tests with Samba and working Wi-Fi.
That replay includes SMB file operations and mDNS discovery.
Remaining acceptance includes ARM execution and the complete ordered device matrix.
The API 37 storage replay passed both tests after a disposable virtual volume became available.
PR #401 merged the media control fixture repair at `570c383a3` after CI passed.
The earlier API 36 full run completed 1,207 methods with thirteen failures and ten assumption skips.
The latest selected replay passed thirty-three methods and skipped one by assumption.
It covers the owning classes for all thirteen failures.
A new complete API 36 run includes the merged repairs and sample packages.
Keep the full-run failures, selected passes, and active run separate.
The new full run exposed a boot fixture loss during CPIO creation.
The fixture now uses private file storage; the ordered API 36 boot group passed six tests.
The active full run retains its original APK and boot failure.
PR #403 merged the boot fixture repair at `1ddbe92da` after CI passed.
The earlier API 37 run completed 1,207 methods: 883 passed, 312 failed, and twelve skipped by assumption.
That run retained its earlier source, Ukrainian locale leak, and missing prerequisites.
The Black settings body failed again in the active API 36 full run.
A diagnostic selected replay passed 207 methods and skipped four by assumption.
Its method order matches the first 211 full-run methods exactly.
Eight separate rendered-chrome repetitions passed, but the full-run failure remains unresolved.
Keep these selected passes separate from complete acceptance.
PR #404 merged the settings diagnostics and completed API 37 evidence at `cc710697f` after CI passed.
The spare full-discovery run passed all four settings methods.
It later exposed independent MuPDF and stale-root-preference fixture defects.
The MuPDF fixture now checks its own pack without requiring DjVu.
The root fixture now confirms unavailability through a completed negative probe.
The ordered settings, privilege-channel, and MuPDF group passed all ten methods on API 36.
The main complete run retains its original APK and repeated gray-body failure.
PR #405 merged the independent runtime fixtures at `b73b6b87b` after CI passed.
The later API 36 full run exposed another metadata fixture loss beneath application cache.
The metadata fixture now uses private files and retains its existing cleanup.
All five metadata methods passed on API 24.
PR #406 merged the metadata fixture repair at `f6cd2f4c9` after CI run `53222371161` passed.
Its post-merge compliance command passed six tests.
Three ordered API 36 replays each passed all ten settings, Open With, and metadata methods.
The main API 36 runner finished 1,207 tests with fourteen failures.
Its protocol capture stopped after 1,050 complete methods.
Same-process runner logs recover 1,184 passes, fourteen failures, and nine assumption skips.
Keep recovered counts separate from complete protocol evidence.
The Black settings failure reproduces with keyboard focus on the pager outside touch mode.
A touch-mode screenshot records the expected black surface on the same device.
The screenshot fixture now sets touch mode and restores the previous mode afterward.
The Open With fixture now waits for popup detachment and dialog focus before sending Back.
All original color, preference, and Back-dismissal assertions remain.
The second full API 36 run retains its original APK and failure evidence.
PR #407 merged the input fixture repairs at `95698b449` after CI run `53229625633` passed.
Its post-merge compliance command returned zero with six cached passing tests.
A later 35-method replay passed 34 methods and skipped SMB because its fixture argument was absent.
The ordered network and OCR replay then passed all twenty methods with the SMB fixture argument.
The replay covers real SMB file operations and the classes immediately before the earlier OCR failure.
The earlier full API 36 run uses merged commit `95698b449` and the provisioned prerequisites.
Its protocol and runner logs remain separate from the earlier full-run evidence.


### Later complete run and Logcat fixture isolation

The second API 36 full run completed 1,207 methods in 10,623.488 seconds.
It recorded 1,190 passes, five failures, and twelve assumption skips.
The parser returned one with complete protocol records and no process crash.
The run predates the metadata and input fixture repairs from PRs #406 and #407.
The latest merged full run passed metadata, Open With, all settings methods, OCR capture, and translation keyboard behavior.
That run remains active and retains three Logcat dialog failures.
Historical crash capture produced existing crash entries and notification overlays during dialog taps.
The Logcat dialog fixture now disables automatic crash collection and clears its isolated crash list before launch.
It restores the crash preferences and detector configuration after cleanup.
The change retains real taps, seeded crash dialogs, clipboard checks, and preference assertions.
The repaired class passed four methods on API 31.
Ordered Logcat dialog and page replays passed six methods on API 31 and six methods on API 36.
These selected passes do not replace the active full-run failures.


### Keyboard prerequisite and OCR provisioning

PR #409 merged the Logcat fixture isolation at `d3bd7bbcf` after CI run `53240778313` passed.
Its post-merge compliance command returned zero with six passing tests.
The later nine-method replay passed seven methods and reproduced OCR startup and keyboard prerequisite failures.
The OCR screen reported a missing optional runtime pack despite staged model files.
The provisioned runtime, capture, and keyboard group then passed all three methods.

The keyboard fixture now enables the virtual keyboard and restores its previous setting after the test.
The repaired keyboard method passed on API 31 and API 36.
The API 31 setting remained one; the API 36 setting returned to zero.
PR #410 merged the keyboard fixture repair at `e3aaf402a` after CI run `53241987866` passed.
Its post-merge compliance command returned zero with six cached passing tests.

The latest full run uses the same tested source as PR #410 and includes both fixture repairs.
Its first attempt stopped after Android system_server crashed during a heap suspension timeout.
That attempt completed 260 methods: 256 passed and four skipped by assumption.
It recorded no completed test failures and does not establish complete acceptance.
The recovered emulator now runs a separate retry with the same APKs.

The complete device matrix remains open.

### DocumentsUI startup readiness

The API 36 run at `95698b449` completed 1,207 methods with 1,192 passes, five failures, and ten assumption skips.
Three Logcat failures predate PR #409.
The reader picker failed before DocumentsUI finished starting.
The system displayed DocumentsUI after 20.608 seconds while the test allowed fifteen seconds.
The production provider timed out during publication; the test leaves that installed package unchanged.

The reader fixture now allows forty-five seconds for the storage-roots control.
It retains folder selection, library rescan, and persisted-tree assertions.
The repaired picker passed on API 31 after System UI recovered.
The ordered library and picker group passed both tests on API 36.
The same full run also failed during text comparison fixture readiness.




### Comparison source fixture isolation

PR #411 merged the DocumentsUI wait repair at `0fde83e8c` after CI run `53254570350` passed.
Its post-merge compliance command returned zero with six passing tests.
The comparison diagnostic replay completed five methods with four passes and one setup failure.
Both source files no longer existed when the setup assertion failed.
MainActivity destruction clears the shared cache, where the fixture stored those files.

The fixture now stores its four source files in private files and retains explicit cleanup.
The first repaired class replay passed all five methods.
The ordered comparison and feedback replay passed all seven methods.
The current full run predates these fixture repairs and remains separate.
Its theme editor case failed while checking whether blank-name Save retains the dialog.

The complete device matrix remains open.



### Theme editor immediate lookup

PR #412 merged the comparison fixture repair at `2e401aed0` after CI run `53255649552` passed.
Its post-merge compliance command returned zero with six cached passing tests.

The latest full run failed the blank-name Save dialog assertion.
The immediate lookup could exhaust its one-millisecond deadline before inspecting any window.
The lookup now inspects windows at least once before checking its deadline.
The repair preserves all owner, title, visibility, layout, and validation checks.
The ordered color editor, editor body, and dialog group passed all nine methods.

The repaired editor body class passed all three methods again.
The full run predates this repair and remains separate.
The complete device matrix remains open.



### Updated full-run source

PR #413 merged the immediate theme lookup repair at `5bfc15371` after CI run `53256510240` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The updated API 36 full run includes the reader wait, comparison storage, and theme lookup repairs.
The prerequisite replay passed OCR recognition, capture, and keyboard export.

The earlier PR #410 full run continues separately with its original APKs.
Both runs retain separate protocol logs and source identities.
The complete device matrix remains open.



### LAN destruction observation

The updated full run failed the receiver-close assertion after activity destruction.
Android sets isDestroyed before onDestroy publishes the receiver shutdown future.
The test now observes destruction on the main thread before reading that future.
The repair retains the real socket, dropped callback, terminal shutdown, and port-release assertions.
The repaired API 31 class passed nine methods; its ordered activity and shutdown group passed twelve methods.
Both active full runs predate this repair and remain separate.

The earlier run also timed out during DjVu startup.
Its protocol capture stopped updating after 974 completed methods, while TestRunner continued through later classes.
The complete device matrix remains open.



### LAN port-release observation

PR #414 merged the destruction observer at `e80732357` after CI run `53263741618` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The API 36 replay passed receiver closure but exposed immediate port-rebind failures.
Diagnostics measured port availability zero and twelve milliseconds after initial bind failures.
The port check now retries BindException for at most five seconds and retains its bind assertion.
Three ordered API 36 activity and shutdown replays each passed twelve methods.

The active full run predates both LAN observation repairs.
Its translation feedback case also failed; the separate unchanged class replay passed all three methods.
The complete device matrix remains open.



### Translation feedback queue readiness

PR #415 merged the port observer at `1fbad1dcd` after CI run `53267635009` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The full run missed invalid-path feedback after observing the resource-loading message.
A controlled queue diagnostic displayed invalid-path feedback after 7.895 seconds.
The diagnostic establishes a possible queue delay, not the original failure's confirmed cause.
The fixture now allows twelve seconds for the same feedback assertion.

The repaired API 36 class passed three methods; the ordered predecessor group passed nine methods.
The active full run predates this repair and both LAN observation repairs.
The complete device matrix remains open.



### Current merged verification source

PR #416 merged the translation feedback wait at `70c2c8244` after CI run `53269817863` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The current API 36 full run includes both LAN observation repairs and the translation feedback wait.
The prerequisite group passed OCR recognition, capture, and keyboard export.
The PR #413 full run continues separately on its original APKs.

The PR #410 retry finished with sixteen failures, but its protocol capture remains incomplete.
Combined protocol and same-process TestRunner records recover 1,207 outcomes with 1,181 passes and ten assumption skips.
The runner lost its UI automation connection; the later failure evidence retains that environment limit.
Separate DjVu, selection, library, and folder-picker replays passed their focused checks.
The complete device matrix remains open.



### Logcat synthetic row isolation

The PR #416 full run failed while locating the synthetic row for its second popup.
A controlled incoming burst moved the synthetic row offscreen before layout completed.
Pausing display updates preserved the row during the same controlled burst.
The fixture now pauses before row-menu checks and resumes before filter and parked-state checks.
The final repaired API 31 class passed two methods; its ordered dialog and page group passed six methods.
Both active full runs predate this fixture repair and remain separate.

The PR #416 run passed all twelve LAN methods and all three translation feedback methods in suite order.
The complete device matrix remains open.



### Progress dialog Back-event timing

PR #418 merged the Logcat row fixture repair at `ee310f7cc` after CI run `53279626867` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The PR #413 full run completed 1,207 methods: 1,193 passed, four failed, and ten skipped.
The progress diagnostic reproduced a second Back after 2.073 seconds, outside the two-second cancellation window.
The fixture now sends both events within one main-thread callback and retains all cancellation assertions.
Three API 31 class replays and one API 36 class replay each passed three methods.

The active PR #416 full run predates this repair and the Logcat row repair.
The complete device matrix remains open.



### Latest merged verification source

PR #419 merged the Back-event fixture repair at `7cd2a943b` after CI run `53281697703` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The repaired API 36 Logcat group passed six methods.
The Web Preview helper passed on API 36 in 186.291 seconds with an eight-minute test limit.
The complete PR #416 run passed all 134 mapped original failures.
Five mappings retain the documented changed-contract limits.

The latest API 36 full run includes all merged fixture repairs and allows eight minutes per method.
The complete PR #416 run used its original APKs and four-minute limit.
The complete device matrix remains open.

The PR #419 run failed the AAPT2 download callback assertion after 180 seconds.
Its log confirms the download error dialog path but does not identify the error cause.
The diagnostic assertion now reports visible dialog messages and retains the existing timeout and callback assertions.
The API 31 consent replay passed; its ordered predecessor group passed nine methods and skipped one.
These focused results do not resolve the API 36 full-run failure.

The same full run later failed MuPDF text extraction because its PDF cache fixture no longer existed.
The fixture now uses private files and deletes its PDF after the test.
The API 31 payload feedback and MuPDF group passed all three methods.
The original full-run failure remains separate from that focused result.

PR #421 merged the MuPDF fixture repair at `9d7bbd713` after CI run `53289845540` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The complete PR #416 run recorded 1,196 passes, one Logcat failure, and ten assumption skips.
The latest full run includes all merged test repairs and preserves the eight-minute method limit.
The PR #419 full run continues separately with its original APKs.
The API 36 AAPT2 ordered replay passed eleven methods and skipped one.

The API 36 payload feedback and MuPDF group passed all three methods.
The earlier AAPT2 download failure remains unexplained.
Complete application acceptance remains open.

The PR #421 full run reproduced the Black settings pixel failure at `#1F1F1F`.
A controlled focused ScrollView produced the same pixel.
The touch-mode setter left the focused window in non-touch mode during that diagnostic.
A real toolbar touch cleared the focus highlight and restored the black pixel.
The fixture now sends that touch before capture and retains the exact pixel assertion.
The repaired API 31 settings class passed four methods.


### PiP expansion and DjVu provisioning investigation

The PR #419 full run reproduced the light-theme PiP expansion failure.
The system log records expansion and resume of the same activity instance.
The test still reported PiP mode throughout its fifteen-second expansion check.
These observations do not establish the cause.
The earlier isolated and ordered PiP passes do not resolve this intermittent failure.

The same full run later timed out while waiting for the DjVu engine.
The reader activity finished before that timeout.
The reader diagnostic file contains no DjVu engine-open attempt during the failed method.
The pack download code discards its exception and shows generic failure feedback.
These observations do not establish the download error or fixture state.
Both full runs completed with their original APKs.

### Reader download error records and later PiP traces

PR #430 merged the media tap fixture at `350d03936` after CI run `53327780215` passed.
Its post-merge compliance command returned zero with six passing tests.
The reader download error path now records its caught exception without changing consent or failure behavior.
The cache lifecycle and fresh DjVu consent group passed three methods in 56.448 seconds.
That pass does not resolve the earlier intermittent provisioning failures.

Three separate PiP diagnostic methods passed all three themes.
The traces show delayed entry callbacks, including one callback after the expansion request.
That replay passed, so this timing observation does not establish the earlier failure cause.
The final source removes all temporary PiP probes and retains its original assertions.
Read the [reader and PiP evidence archive](evidence/pr362-reader-error-pip-traces.zip) for these separate results.
The active merged PR #427 full run retains its original APKs.

### PiP callback synchronization and repeated media failure

PR #431 merged the reader warning log at `be3565055` after CI run `53330851333` passed.
Its post-merge compliance command returned zero with six passing tests.
A controlled immediate-expansion experiment reproduced the PiP assertion failure before either mode callback arrived.
The fixture now waits for both the Android mode field and its corresponding callback.
The final focused method and the immediate-expansion proof each passed all three themes.
This mechanism does not establish the exact cause of every historical PiP failure.

The final ordered media group completed seven methods: six passed, including PiP, and one failed.
The settings chrome method again failed its settings-button visibility check after the earlier tap repair.
Keep that failure open and separate from the PiP synchronization result.
Read the [PiP synchronization archive](evidence/pr362-pip-sync-evidence.zip) for failed, proof, and final results.
The active merged PR #427 full run retains its original APKs.

### Completed runs and remaining acceptance

The media timing diagnostic reproduced a delayed tap release after Android dispatched a long press.
The fixture now sends both touch events through the video view in one main-thread callback.
The repaired ordered media group passed seven methods in 195.305 seconds.
The fixture retains the real gesture listener but does not verify system input routing.
The separate intermittent PiP expansion failure remains open.
Read the [media tap evidence archive](evidence/pr362-media-tap-evidence.zip) for separate failed and repaired results.

The API 36 controlled focus transition reproduced the Black surface failure with a focused pager RecyclerView.
Touch mode alone did not remove that focus highlight.
The capture fixture now clears current focus after the toolbar touch and before settling frames.
The controlled diagnostic passed, and the final settings class passed four methods in 125.87 seconds.
The original full failure lacks simultaneous focus evidence, so its exact cause remains uncertain.
Read the [focus evidence archive](evidence/pr362-settings-focus-evidence.zip) for separate diagnostic and final results.

PR #427 merged the reader download cleanup repair at `24abb7dbe` after CI run `53318590772` passed.
Its post-merge compliance command returned zero with six cached passing tests.
The lifecycle regression failed both methods before the repair and passed both methods afterward.
The final grouped DjVu method still failed, so intermittent provisioning remains open.

| Complete API 36 run | Passed | Failed | Skipped | Process crash |
| --- | ---: | ---: | ---: | --- |
| PR #419 source `7cd2a943b` | 1,193 | 4 | 10 | No |
| PR #421 source `9d7bbd713` | 1,195 | 2 | 10 | No |

Both runs completed all 1,207 methods, and both parsers returned one.
The PR #419 failures concern AAPT2 consent, the old MuPDF cache fixture, PiP expansion, and DjVu provisioning.
The PR #421 failures concern Black settings rendering and DjVu provisioning.
The PR #421 run passed AAPT2 consent, repaired MuPDF extraction, PiP expansion, Logcat rows, and progress cancellation.
Neither run establishes complete application acceptance.

The PR #421 run passed 133 mapped original failures and failed the original DjVu method.
The earlier complete PR #416 run passed all 134 mapped original failures.
Five mappings retain the documented changed-contract limits.
Do not combine separate runs into a passing full-run result.

The repaired settings class first failed the exact Black surface check on API 36.
Diagnostic replays later passed, and the final class without diagnostic logging passed four methods in 151.435 seconds.
The original intermittent settings failure remains open.
The ordered media diagnostic passed PiP but failed a separate settings-button visibility check.
Three bounded DjVu download replays passed with temporary error logging; these passes do not resolve the earlier failures.

The [portable evidence archive](evidence/pr362-completed421-evidence.zip) contains the complete runs and separate focused results.
The archive includes source identities, APK hashes, parser outputs, the original-failure mapping, and the failed settings screenshot.
Its manifest lists 55 files with sizes and SHA-256 hashes.
Archive integrity and every manifest hash passed verification.

A combined full run now uses merged source `24abb7dbef8671a3ae2427b3c0ed33c26fc60198` on emulator-5556.
It includes the settings touch fixture and reader download cleanup repair.
The API 36 device retains x86_64, 4 KiB pages, OCR models, sample packages, disposable storage, and Samba access.
This run remains incomplete and retains an eight-minute method limit.
ARM execution, API 24 provisioning, and the complete device matrix remain open.


## 3. Repair order

Priority defines the recommended investigation order, not a confirmed defect severity.
Assign one bounded concern to each follow-up change.
Use the inventory in section 4 to retain coverage of every original failing class.

### F01. Foreground-service lifecycle and native writeback

Priority: first.
Classification: repaired lifecycle race; all four focused writeback cases now reach their save assertions.

Read `app/src/main/java/io/github/abdurazaaqmohammed/util/misc/BackgroundOperationService.java`.
Read `app/src/main/java/io/github/abdurazaaqmohammed/util/io/ProgressManager.java`.
The service crash reports `ForegroundServiceDidNotStartInTimeException`.
The service starts and stops through independent progress paths.
The merged repair promotes the service during creation before idle shutdown can run.

- Record service creation, promotion, stop requests, and operation lifetime.
- Reproduce rapid completion and activity recreation without suppressing the crash.
- Control native-library consent and installation before testing writeback.
- Record the resolved activity intent and foreground dialog when SAF launch fails.
- Verify original bytes, dirty state, archive results, and error delivery after each save.
- Close this item only after the four writeback cases reach their intended save assertions.

### F02. Native binaries and runtime prerequisites

Priority: first.
Classification: observed runtime incompatibilities and missing prerequisites; not a blanket PR regression claim.

Six AAPT2 tests report 4096-byte alignment on the 16384-byte device.
The DjVu document probe reports the same alignment incompatibility.
Capstone loading reports missing expected JNI methods.
OCR capture fails while staging pinned models.
Plugin tests require the sample packages that the emulator did not contain.

- Verify native binaries on 4 KiB and 16 KiB devices.
- Check ABI, ELF alignment, JNI exports, and matching Java bindings before publishing runtime packs.
- Keep integrity checks and download consent intact.
- Install documented sample packages and pinned models before prerequisite-dependent tests.
- Distinguish unavailable prerequisites from product failures in reports.
- Verify offline feedback and successful online provisioning separately.
- Require real decoding, rendering, or capture after each successful load.

### F03. Test contracts after earlier interface migrations

Priority: second.
Classification: source-supported stale tests; baseline replay reproduced these failures.

Several tests still reflect obsolete signatures or cast domain values to engine implementations.
Do not restore obsolete production wrappers to satisfy those tests.

| Concern | Existing contract to use |
| --- | --- |
| Frida, LogInjection, PrivacyAudit reflection | Reflect `ReHost`, not `MainActivity` or `Activity` |
| Installed themes | Match `showInstalledThemes(View, TextView, MaterialButtonToggleGroup)` |
| ELF comparison | Use domain `ElfDiff` and `ElfFieldChange` |
| LAN receiver ownership | Use `LanReceiverSession`, not `LanTransferServer` |
| LAN shutdown control | Inject through the active `LanTransferPort`, not the unused receiver factory |
| Storage auto-clear progress | Test the existing `ProgressManager` contract, not a removed activity factory |
| Build options | Bind current field controls instead of casting them to `RadioGroup` |
| OCR sidebar membership | Add the hub-only tool explicitly before checking sidebar membership |

- Preserve real validation, cancellation, and persistence assertions.
- Keep LAN upload sockets and the controlled publication latch in shutdown tests.
- Verify responsiveness, restart gating, port release, and stable published bytes.
- Test each repaired class before running related classes together.
- Verify OCR sidebar membership, hub entries, and shortcut destinations through their current public contracts.
- Add the hub-only OCR tool explicitly before asserting sidebar membership.
- Check legacy network-tool identifier normalization without changing stored shortcut contracts.

### F04. Progress and feedback observation

Priority: second.
Classification: confirmed observer defects in some tests; other dialog failures require investigation.

H2 and Realm collectors query `alertTitle`, but `ProgressManager` uses `R.id.dialogTitle`.
A fast operation can finish before the posted progress dialog appears.
The unchanged tests therefore cannot require a visible progress sample during every save.
Existing `ProgressManagerDialogInstrumentedTest` controls dialog lifetime directly.

- Keep Saved-dialog, persisted-byte, discard, and dirty-state assertions in database workflows.
- Verify progress controls through a deterministic component test with controlled lifetime.
- Query Android views on the main thread.
- Diagnose signing, translation, decompile, Frida, and feedback failures before changing their assertions.
- Do not add sleeps or weaken outcome assertions to hide failures.

### F05. Theme, font, accessibility, and dialog geometry

Priority: second.
Classification: mixed stale expectations and unresolved UI failures.

MergeUtil and AppOps tests expect fixed colors where production already uses theme roles.
Other failures concern pack precedence, field text, fonts, targets, traversal, and dialog dismissal.
Matching baseline failures do not decide whether the product or the assertion needs repair.

- Compare each assertion with `UI_STANDARD.md` before choosing a change.
- Preserve semantic colors only where the standard permits them.
- Check light, dark, black, theme packs, large fonts, RTL, narrow windows, and keyboard visibility.
- Verify actual 48dp targets and keyboard activation.
- Test theme changes without losing editor state or undo history.
- Check chooser scrolling with accessibility scroll-completion events and named missing labels.
- Keep the existing KeyboardUtil footer fix unless new evidence establishes a regression.

### F06. Test isolation and shared-process ordering

Priority: second.
Classification: individual passes do not resolve failures from the full shared-process run.

The metadata fixture uses cache that MainActivity destruction can delete.
The recorded failure does not identify the deleting caller conclusively.
The icon test resets a legacy preference but can retain the newer icon-style preference.
The test also expects drawable identity even though cache hits clone view drawables.

- Save and restore every preference key that a test changes.
- Isolate fixtures from application cache cleanup.
- Wait for activity destruction, pending callbacks, and operation cleanup before starting the next class.
- Check raw cache-entry and bitmap reuse separately from view-drawable identity.
- Repeat failing classes alone, together, and in the original order.
- Preserve complete logs when a class passes alone but fails in a batch.

### F07. Editor history, dirty state, and compilation fixtures

Priority: second.
Classification: baseline failures with stale fixture assumptions or unresolved timing.

Undo replacement tests fail inside an unattached raw CodeEditor.
The status-strip test checks a dirty mirror before proving initialization has completed.
One DEX assertion expects raw persistence for an edit that remains in an open tab.
Another fixture fails dirty-tab saving before reaching the intended image-compilation error.

- Use the real editor binding and authoritative business history where appropriate.
- Keep dirty-state and exact undo-content assertions.
- Separate dirty-tab assembly failures from image-compilation failures.
- Verify no unintended writes after failed validation.
- Preserve Fix navigation, recreation, and independent document identity checks.

### F08. Symbol drawer behavior and fixtures

Priority: second.
Classification: existing production callback defect and existing test-contract mismatches.

The settings callback passes `false` to `openSymbolDrawerScreen` where the test expects the settings route.
Both reviewed revisions contain that callback.
Migration adds missing Custom and Symbols groups, conflicting with tests that expect only one group.
Some tests search Bar cells without selecting Bar after migration.
The read-only fixture checks widget history although production disables that history.

- Correct the settings callback and verify the actual destination extra.
- Test migration with the documented default groups.
- Select the intended group before checking its cells.
- Drive read-only undo checks through the business-history callback.
- Preserve existing user groups, settings, and one-time migration behavior.

### F09. File navigation, gestures, selection, and deletion

Priority: second.
Classification: mixed baseline failures and stale safety or interaction expectations.

Pane tests expect deferred selection although both revisions select an interior touch immediately.
The idle divider remains visible and noninteractive in both revisions.
Image fixtures use sensitive private paths that require a second delete confirmation.
The tests click only the first confirmation before expecting recycle movement.

- Confirm the intended gesture contract before changing pane assertions or production behavior.
- Preserve drawer interception, cancellation, selection, and resize behavior.
- Exercise every required delete confirmation without bypassing safety gates.
- Verify cancel preserves files and confirmed recycle preserves recoverable bytes.
- Investigate file-picker targets, Open With defaults, menu navigation, and bookmark gestures individually.
- Distinguish offscreen rows, stale dialogs, and incomplete layout from missing controls.

### F10. Reader selection and document availability

Priority: second.
Classification: reader acceptance remains incomplete beyond native loading.

Selection quoting captures a different range from the test's expected word boundary.
DjVu opening times out in both revisions, but stack snapshots do not establish the same underlying cause.

- Verify selection handles, quoted text, and highlight restoration with a fixed document fixture.
- Record the consent dialog, installed pack, loading state, and reader error before timeout.
- Require a rendered first page after native prerequisites succeed.
- Keep network failures separate from rendering or selection defects.

## 4. Complete original failing-class inventory

Every class below uses the prefix `io.github.abdurazaaqmohammed.` unless the row supplies another prefix.
Counts describe the original full run, not remaining failures after repairs.
Closed rows identify the five repaired cases.
Use `full-device-current/completed.json` for exact method names and stacks.

| Class suffix | Failed methods | Follow-up |
| --- | ---: | --- |
| `feature.apk.Aapt2OptimizerIntegrationTest` | 6 | F02 |
| `feature.apk.ApkInfoFeedbackInstrumentedTest` | 2 | Closed: `d14a64c5f` |
| `feature.apk.ApkMetadataTimingTest` | 1 | F06 |
| `feature.apk.FrameworkExtractorDeviceTest` | 1 | F02, F06 |
| `feature.apk.MergeUtilDialogsInstrumentedTest` | 1 | F05 |
| `feature.database.h2.H2SqlConsoleInstrumentedTest` | 1 | F04 |
| `feature.database.realm.RealmAddPromptsInstrumentedTest` | 1 | F04 |
| `feature.files.BookmarksDrawerGestureInstrumentedTest` | 1 | F09 |
| `feature.files.DrawerTargetsInstrumentedTest` | 1 | F05, F09 |
| `feature.files.FileSearchFeedbackInstrumentedTest` | 1 | F04 |
| `feature.files.OpenWithDialogInstrumentedTest` | 1 | F09 |
| `feature.files.OpenWithDrawerGestureInstrumentedTest` | 1 | F09 |
| `feature.files.OpenWithSmallWidthInstrumentedTest` | 1 | F05, F09 |
| `feature.files.PrivilegeChannelsInstrumentedTest` | 1 | F06 |
| `feature.files.SettingsControllerDialogInstrumentedTest` | 1 | F03 |
| `feature.lan.LanTransferActivityInstrumentedTest` | 5 | F03 |
| `feature.lan.LanTransferShutdownInstrumentedTest` | 3 | F03 |
| `feature.reader.MupdfPackDeviceTest` | 1 | F02, F06 |
| `feature.system.SetEditDialogsInstrumentedTest` | 2 | F05 |
| `feature.system.SetEditPageInstrumentedTest` | 1 | F05 |
| `feature.system.StorageManagerPageInstrumentedTest` | 1 | F03 |
| `feature.system.appops.AppOpsLayoutF6InstrumentedTest` | 1 | F05 |
| `feature.system.ocr.ScreenOcrCaptureTest` | 1 | F02 |
| `feature.system.ocr.ScreenOcrRegressionTest` | 1 | F03 |
| `feature.translation.TranslationAutoTranslateDialogInstrumentedTest` | 1 | F04 |
| `plugins.ipc.PluginEventsInstrumentedTest` | 1 | F02 |
| `plugins.ipc.PluginHooksInstrumentedTest` | 6 | F02 |
| `plugins.ipc.PluginThemeEditorInstrumentedTest` | 1 | F02, F05 |
| `re.NativeReLibrariesDeviceTest` | 1 | F02 |
| `re.apk.JiaguUnpackDialogInstrumentedTest` | 2 | Closed: `d14a64c5f` |
| `re.apk.SignWrapperDialogsInstrumentedTest` | 1 | F04 |
| `re.apk.SignWrapperFeedbackInstrumentedTest` | 1 | F04 |
| `re.apk.frida.FridaGadgetDialogsInstrumentedTest` | 2 | F03, F04 |
| `re.apk.frida.FridaGadgetFeedbackInstrumentedTest` | 1 | F03 |
| `re.apk.loginjection.LogInjectionDialogInstrumentedTest` | 4 | F03 |
| `re.apk.privacy.PrivacyAuditDialogInstrumentedTest` | 2 | F03 |
| `re.apk.privacy.PrivacyAuditFeedbackInstrumentedTest` | 2 | F03 |
| `re.disasm.CapstoneBridgeInstrumentedTest` | 6 | F02 |
| `ui.common.components.ComponentGalleryAccessibilityInstrumentedTest` | 2 | F05 |
| `ui.common.components.ComponentGalleryLegacyInstrumentedTest` | 1 | F05 |
| `ui.common.components.ComponentGalleryMatrixInstrumentedTest` | 2 | F05 |
| `ui.common.components.ThemeDialogsInstrumentedTest` | 1 | F05 |
| `ui.common.theme.ThemeEditorDialogInstrumentedTest` | 1 | F05, F06 |
| `ui.common.theme.ThemeEditorManagerInstrumentedTest` | 1 | F05 |
| `ui.dex.DexBrowserDialogsInstrumentedTest` | 1 | F04 |
| `ui.editor.EditorStatusStripInstrumentedTest` | 1 | F07 |
| `ui.editor.FilePickerDialogInstrumentedTest` | 1 | F05, F09 |
| `ui.editor.UndoPreservingReplaceInstrumentedTest` | 3 | F07 |
| `ui.editor.dex.activity.DexJumpDialogInstrumentedTest` | 2 | F07 |
| `ui.editor.dex.activity.GraphFragmentPopupInstrumentedTest` | 1 | F07 |
| `ui.editor.dex.fragment.SearchFragmentFeedbackInstrumentedTest` | 3 | F06 |
| `ui.editor.symbols.SymbolDrawerIntegrationTest` | 6 | F08 |
| `ui.files.MergeDialogThemeInstrumentedTest` | 1 | F04 |
| `ui.main.BuildOptionsDialogInstrumentedTest` | 1 | F03 |
| `ui.main.CopyConflictDialogThemeInstrumentedTest` | 1 | F05 |
| `ui.main.FileIconThemeCorrectnessTest` | 1 | F06 |
| `ui.main.PaneListingRegressionTest` | 4 | F09 |
| `ui.main.SignatureKeyFeedbackInstrumentedTest` | 1 | F04 |
| `ui.main.SigningMultiAliasInstrumentedTest` | 2 | F04, F05 |
| `ui.reader.book.UnifiedDjvuInstrumentedTest` | 1 | F02, F10 |
| `ui.reader.book.UnifiedSelectionQuoteInstrumentedTest` | 1 | F10 |
| `ui.system.appops.AppOpsActivityRecreationInstrumentedTest` | 1 | F05 |
| `ui.system.appops.AppOpsDetailDialogsInstrumentedTest` | 2 | F05 |
| `ui.viewer.DjvuDocumentProbeTest` | 1 | F02 |
| `ui.viewer.elf.CfgViewRedrawInstrumentedTest` | 1 | F05 |
| `ui.viewer.elf.ElfCompareThreadInstrumentedTest` | 1 | F03 |
| `ui.viewer.elf.NativeReChromeInstrumentedTest` | 2 | F02, F05 |
| `ui.viewer.elf.NativeReWritebackInstrumentedTest` | 4 | F01 |
| `ui.viewer.image.ImageViewerComicModeInstrumentedTest` | 1 | F05 |
| `ui.viewer.image.ImageViewerDialogsInstrumentedTest` | 3 | F09 |
| `util.io.MultiRenameDialogThemeInstrumentedTest` | 1 | F05 |
| `util.misc.ErrorUtilDialogsInstrumentedTest` | 1 | F04 |
| `util.misc.UpdateUtilDialogsInstrumentedTest` | 1 | Closed: `d14a64c5f` |
| `utils.DocumentsRootsRegressionTest` | 1 | F09 |
| `utils.EditorRegressionTest` | 4 | F06, F07 |
| `utils.NavigationRegressionTest` | 2 | F06, F09 |
| `io.github.ratul.topactivity.ui.ActivityInfoLayoutInstrumentedTest` | 1 | F05 |

## 5. Reproduction and completion rules

Read [UI_STANDARD.md](UI_STANDARD.md) and [THREE_LAYER_ARCHITECTURE.md](THREE_LAYER_ARCHITECTURE.md) before implementing a repair.
Search [PUBLIC_APIS.md](PUBLIC_APIS.md) before adding a cross-domain capability.
Do not change the archived UI plan.

WARNING: Verify the isolated package before installing an APK.
WARNING: Do not replace production application data for testing.

Build the Lite app and test APKs:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
```

Run the affected class through the documented Gradle task:

```powershell
$env:ANDROID_SERIAL = 'emulator-5556'
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild "-Pandroid.testInstrumentationRunnerArguments.class=<fully.qualified.TestClass>" --console=plain
```

The completed review used this direct instrumentation command for the full run:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s emulator-5556 shell am instrument -w -r -e timeout_msec 120000 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

The full-run wrapper returned exit status 1 after detecting test failures.
The adb command itself returned exit status 0 despite those failures.
Inspect test statuses and run completion instead of trusting adb exit status alone.
Use `-e class <fully.qualified.Class>#<method>` for a focused direct replay.

Complete each repair with these steps:

1. Record the source commit, APK identity, prerequisites, and device configuration.
2. Establish the failure before changing its assertion or implementation.
3. Preserve preference keys, file formats, callbacks, safety gates, and history ownership.
4. Run the smallest affected JVM and device checks.
5. Record exact commands, exit statuses, counts, and material limits.
6. Run architecture and design checks for implementation changes.
7. Repeat related classes together when shared state affects the result.
8. Update this backlog with the repair commit and executed evidence.
9. Run the full suite after the grouped repairs settle.
10. Keep failed, skipped, unavailable, and crashed outcomes separate.

Do not mark complete application acceptance until the intended device matrix passes with its prerequisites.
