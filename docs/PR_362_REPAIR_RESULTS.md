# PR #362 repair results

Source base: `8d07aafbf`.
Branch: `fix/pr362-follow-up-repairs`.
Date: 2027-01-01.
Status: verification continues.

## Media activity cleanup and incomplete full run

PR #432 merged at `f62a59aec07ce80e6356f0d67fd8147c527534bd` after CI run `53335468502` passed.
Its post-merge compliance command returned zero with six passing tests.
Log: `build/pr432-post-merge-compliance.log`.

The media queue diagnostic reproduced the settings-button failure in the second theme.
The previous activity completed destruction after the next activity resumed.
Its destruction clears the shared player queue.
The failed theme then reported no current item and no video state despite receiving the tap.
Log: `build/pr362-media-queue-probe-api36.log`.
The fixture now waits for activity destruction before launching the next theme.

The repaired class passed three methods in 99.789 seconds.
The related media group then passed all seven methods in 182.008 seconds.
Logs: `build/pr362-media-destroy-retry-api36.log` and `build/pr362-media-destroy-final-group-retry-api36.log`.
Both parsers returned zero with complete records, no skips, and no process crashes.
The earlier repaired group recorded two launch timeouts and one dialog-focus failure after a process-startup ANR.
Keep those three failures separate from the later passes.

The unchanged editor settings and status-strip group passed fifteen methods in 256.846 seconds.
Log: `build/pr362-editor-anr-focused-api36.log`.
The parser returned zero with complete records, no skips, and no process crash.
This focused pass does not resolve the earlier full-run ANR.

The build and host gates returned zero with forty-four passing tests, including cached results.
Log: `build/pr362-media-destroy-final-build.log`.
The UI audit returned zero with no violations across one Java file.
Design review: reuse the existing polling helper and preserve production behavior, preferences, callbacks, and assertions.
The change adds no dependencies or public APIs.

The [media cleanup archive](evidence/pr362-media-destroy-evidence.zip) contains twenty-five files and a hash manifest.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 3d8d4538e2427376658b8f25f4227c5db4514133f8fe6483a9f570f9c05ab796.

The PR #427 full run stopped after 622 completed methods from 1,207 expected methods.
It recorded 614 passes, two failures, six assumption skips, and an input-dispatch ANR.
The framework download failed with `UnknownHostException` for `github.com`.
The settings surface failure predates the focus-clear repair.
The ANR interrupted `EditorStatusStripInstrumentedTest#jumpToLineDialogMovesCursorToLine2` during activity startup.
The saved ANR record does not identify a blocking call.

The parser returned one with incomplete records and abnormal instrumentation code zero.
Log: `build/pr362-merged427-full-final.log`.
The [incomplete run archive](evidence/pr362-incomplete427-evidence.zip) preserves the protocol, reports, identity, runner log, and ANR evidence.
Its twelve files and manifest passed archive integrity and hash verification.
The archive SHA-256 equals 0fad792146cdfda6df33dfdad5103fa6cb83fe33c97d1e975bd10b5ba7a81c2a.
The run predates PRs #429 through #432 and the media cleanup fixture.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest build/pr362-media-destroy-retry-api36
python build/pr362-media-editor-final.py
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/player/media/MediaPlayerDialogsInstrumentedTest.java
python $env:TEMP/opencode/pr362-review/parse-instrumentation.py build/pr362-merged427-full-final.log build/pr362-merged427-full-final
python build/pr362-bundle-media-destroy.py
python build/pr362-bundle-incomplete427.py
```

## PiP callback synchronization

PR #431 merged at `be356505599a259327b16ea215426013dbace408` after CI run `53330851333` passed.
Its post-merge compliance command returned zero with six passing tests.
Log: `build/pr431-post-merge-compliance.log`.

A controlled experiment requested expansion in the same main-thread callback as PiP entry.
Android reported its mode field as true but delivered neither mode callback before the unchanged expansion assertion failed.
Log: `build/pr362-pip-immediate-api36.log`.
This experiment establishes a possible timing mechanism, not the confirmed cause of every historical failure.

The fixture now requires the Android mode field and the corresponding callback before proceeding.
It retains the fifteen-second limit, theme checks, screenshots, hidden chrome, and restored chrome assertions.
The final focused method passed all three themes in 78.618 seconds.
Immediate expansion after callback synchronization also passed all three themes without the intervening screenshot delay.
Logs: `build/pr362-pip-callback-sync-final-api36.log` and `build/pr362-pip-sync-immediate-proof-api36.log`.
Both parsers returned zero with complete records and no skips or process crashes.

The final ordered media group completed seven methods in 294.639 seconds.
Six passed, including PiP; the settings chrome method failed its settings-button visibility check.
Log: `build/pr362-pip-sync-final-ordered-api36.log`.
The parser returned one with complete records and no skips or process crash.
The settings-button failure remains open despite the earlier tap repair and passing group.
The active merged PR #427 full run retains its original APKs.

The build and host gates returned zero with forty-four passing tests, including cached results.
Logs: `build/pr362-pip-callback-sync-build.log` and `build/pr362-pip-sync-final-build.log`.
The UI audit returned zero with no violations across one Java file.
Design review: extend the existing polling helper through the existing activity callback API.
The change adds no production code, dependencies, or public APIs.

The [PiP synchronization archive](evidence/pr362-pip-sync-evidence.zip) contains twenty files and a hash manifest.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals a54aba0a0507542f1d5570684e2e7502ec0a28c2131ac23e5f43e181d1db2ead.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r -t app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerPipInstrumentedTest build/pr362-pip-callback-sync-final-api36
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerPipInstrumentedTest build/pr362-pip-sync-immediate-proof-api36
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerNavigationInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerPipInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialogInstrumentedTest build/pr362-pip-sync-final-ordered-api36
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/player/media/MediaPlayerPipInstrumentedTest.java
python build/pr362-bundle-pip-sync.py
```

## Reader download error records and PiP traces

PR #430 merged at `350d03936a5979ad567437cc9bb9185d88cb503b` after CI run `53327780215` passed.
Its post-merge compliance command returned zero with six passing tests.
Log: `build/pr430-post-merge-compliance.log`.

The reader download error path now records its caught exception with the existing Android warning logger.
The change preserves consent, pinned integrity checks, cancellation, feedback, and activity finish behavior.
The cache lifecycle and fresh DjVu consent group passed three methods in 56.448 seconds.
Log: `build/pr362-reader-error-ordered-api36.log`.
The parser returned zero with complete records, no failures, no skips, and no process crash.
This pass does not resolve the earlier intermittent provisioning failures.

Three separate PiP diagnostic methods passed in 78.745, 73.263, and 72.023 seconds.
Each method checked Light, Dark, and Black themes.
The traces show the Android mode field changes before the entry callback arrives.
One expansion request preceded the entry callback, and that replay still passed.
These observations do not establish the cause of the earlier expansion failures.
The final source removes all temporary PiP probes and retains its original assertions.

The build and host gates returned zero with forty-four passing tests, including cached results.
Log: `build/pr362-reader-error-build.log`.
The UI audit returned zero with no violations across one Java file.
Design review: use the existing error path and logger without adding dependencies, state, or public APIs.
The active merged PR #427 full run retains its original APKs.

The [reader and PiP evidence archive](evidence/pr362-reader-error-pip-traces.zip) contains nineteen files and a hash manifest.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 2bdeb0dce0c0fe8994bf17c0ee7b9b74be0da88bf97522b30065d158b92133e1.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain --no-problems-report
adb -s emulator-5558 install -r -t app/build/outputs/apk/lite/debug/app-lite-debug.apk
adb -s emulator-5558 install -r -t app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.main.PackDownloadCacheLifecycleInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.book.UnifiedDjvuInstrumentedTest build/pr362-reader-error-ordered-api36
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerPipInstrumentedTest build/pr362-pip-callback-probe-api36
python build/pr362-pip-callback-repeats.py
python tools/check-ui-system.py --files app/src/main/java/io/github/abdurazaaqmohammed/ui/reader/book/ReaderTtsController.java
python build/pr362-bundle-reader-error.py
```

## Media controls tap timing repair

The clean merged PR #429 media group completed seven methods with three failures.
Two methods failed the settings-button visibility check, and PiP expansion failed in Black mode.
Log: `build/pr362-media-clean429-api36.log`.
The timing diagnostic reproduced a long press before the delayed tap release reached the player.
The player received both events but did not confirm the second tap.
The diagnostic method failed its unchanged settings-button assertion.

Log: `build/pr362-media-tap-timing.log`.
Timing record: `build/pr362-media-tap-timing-excerpt.txt`.
The fixture now dispatches tap-down and tap-up through the video view in one main-thread callback.
The fixture retains the real gesture listener and control visibility assertions.
Direct view dispatch does not verify system input routing.
The final source contains no temporary production logging or state probes.

The repaired ordered media group passed all seven methods in 195.305 seconds.
Log: `build/pr362-media-tap-final-ordered-api36.log`.
The parser returned zero with complete records, no failures, and no skips.
The group includes player dialogs, navigation, PiP, and the mini-player.
The separate intermittent PiP expansion failure remains open.
The active merged PR #427 full run predates this fixture repair.

The build and host gates returned zero with forty-four passing tests, including cached results.
Log: `build/pr362-media-tap-final-build.log`.
The UI audit returned zero with no violations across one Java file.
Design review: extend the existing test helper without changing production behavior, dependencies, or public APIs.
The fixture preserves preferences, dialog assertions, playback restoration checks, and subtitle callbacks.

The [media tap evidence archive](evidence/pr362-media-tap-evidence.zip) contains eighteen files and a hash manifest.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 75e4fe082aad770effa78fb030d2d96285aa18431059107300a4165791b262f6.

PR #429 merged at `553faa3794b85c1f974bd8866e18403bcb011444` after CI run `53322954950` passed.
Its post-merge compliance command returned zero with six passing tests.
Log: `build/pr429-post-merge-compliance.log`.
The settings class and its preceding classes passed eight methods in 187.01 seconds.
Log: `build/pr362-settings-clear-ordered-api36.log`.
The parser returned zero with complete records, no failures, and no skips.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/lite/debug/app-lite-debug.apk
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerNavigationInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerPipInstrumentedTest,io.github.abdurazaaqmohammed.ui.player.media.MiniPlayerDialogInstrumentedTest build/pr362-media-tap-final-ordered-api36
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/player/media/MediaPlayerDialogsInstrumentedTest.java
python build/pr362-bundle-media-tap.py
```

## Settings capture retained focus repair

The API 36 controlled focus transition reproduced the exact Black surface failure at `#1F1F1F`.
The pager RecyclerView retained focus after the toolbar touch while touch mode reported true.
Log: `build/pr362-settings-controlled36.log`.
Focus record: `build/pr362-settings-controlled36-focus.txt`.
This diagnostic explains a reproducible highlight mechanism; the original full failure lacks simultaneous focus evidence.

The fixture now clears the current focus after the toolbar touch and before settling the rendered frames.
The controlled diagnostic then passed one method in 49.669 seconds with a `#000000` Black surface.
The final class passed four methods in 125.87 seconds without injected focus changes or diagnostic logging.
Logs: `build/pr362-settings-clear-focus-proof36.log` and `build/pr362-settings-clear-final-api36.log`.
Both parsers returned zero with complete records, no failures, and no skips.
The exact pixel, contrast, geometry, navigation, recreation, and preference assertions remain unchanged.

The build and host gates returned zero with forty-four passing tests, including cached results.
Log: `build/pr362-settings-clear-final-build.log`.
The UI audit returned zero with no violations across one Java file.
The test file contains 600 lines.
Design review: reuse the existing capture helper and focus-clearing pattern without changing production behavior, dependencies, or public APIs.
The active merged PR #427 full run predates this fixture change and remains separate.

The [focus evidence archive](evidence/pr362-settings-focus-evidence.zip) contains twelve files and a hash manifest.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 210a1878a7e59506768256671bd23116572bfb3430ba658113288520b0bfe9d6.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.feature.files.MainSettingsThemeInstrumentedTest build/pr362-settings-clear-final-api36
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/MainSettingsThemeInstrumentedTest.java
python build/pr362-bundle-settings-focus.py
```

## Completed PR #419 and PR #421 runs

PR #427 merged at `24abb7dbef8671a3ae2427b3c0ed33c26fc60198` after CI run `53318590772` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr427-post-merge-compliance.log`.
Both earlier full runs completed all 1,207 methods without a process crash.
Both ADB wrappers returned zero, and both result parsers returned one.

| Source | Device | Passed | Failed | Assumption skips | Seconds |
| --- | --- | ---: | ---: | ---: | ---: |
| `7cd2a943b4737a206cc8825dc783d7de5f3aebd7` | emulator-5558 | 1,193 | 4 | 10 | 17,624.828 |
| `9d7bbd713b83ad1c2d0da160308bd1d1c876df84` | emulator-5556 | 1,195 | 2 | 10 | 13,736.393 |

The PR #419 run failed AAPT2 consent, MuPDF cache extraction, PiP expansion, and DjVu provisioning.
The PR #421 run failed Black settings rendering and DjVu provisioning.
Logs: `build/pr362-merged419-full-final.log` and `build/pr362-merged421-full-final.log`.
Each log has separate JSON and XML reports with the same prefix.
The identity files retain source commits, APK hashes, device configuration, and prerequisite checks.
Neither run passed the complete suite.

The PR #421 run passed AAPT2 consent, repaired MuPDF extraction, PiP expansion, Logcat rows, and progress cancellation.
It passed 133 mapped original failures and failed the original DjVu method.
Mapping: `build/pr362-original-failures-merged421-mapping.json`.
The complete PR #416 run separately passed all 134 mappings, with five documented changed-contract limits.
Do not combine these runs into a passing full-run result.

The PR #423 settings fixture first recorded three passes and one Black surface failure on API 36.
Log: `build/pr362-settings-real-touch-class-api36.log`.
The failed screenshot shows a gray page body and a black toolbar.
Image: `build/pr362-settings-touch-api36-failed-black.png`.
That failure lacks simultaneous focus and drawable state evidence.

The full settings state diagnostic passed one method in 59.983 seconds with no focused view and touch mode active.
The minimal state diagnostic passed four methods in 135.318 seconds.
The final class without diagnostic logging passed four methods in 151.435 seconds.
Logs: `build/pr362-settings-state36.log`, `build/pr362-settings-minimal-state36.log`, and `build/pr362-settings-final-no-diagnostics-api36.log`.
All three parsers returned zero with complete records.
These passes do not resolve the earlier intermittent failure.

The ordered media callback diagnostic completed seven methods: six passed and one failed.
PiP passed; the settings-chain method failed its settings-button visibility check.
Log: `build/pr362-pip-callback-ordered-api36.log`.
The original full-run PiP expansion failure remains unexplained.
The final source contains no temporary callback diagnostic.

The first reader download diagnostic failed its single DjVu method.
Its diagnostic file records the pack-download error path without useful exception text.
The later explicit-error replay passed one method in 30.068 seconds.
Three bounded repeats also passed their individual DjVu methods.
These diagnostic APKs included temporary reader error logging, which the final source removes.
Neither focused passes nor the cache cleanup repair resolves the original intermittent provisioning failure.

The ten assumption skips retain the same conditions as the completed PR #416 run.
They cover installed binaries, inactive Shizuku, loaded SQLCipher, an absent Arabic OCR model, and fresh-process probes.
They also cover absent first-run state, the API-specific Wi-Fi help case, unavailable Cortex, and loaded Rive.
Read the complete JSON reports for exact selectors and assumption messages.
ARM execution and API 24 certificate-compatible provisioning remain unavailable.

The [portable evidence archive](evidence/pr362-completed421-evidence.zip) contains 55 files and a manifest.
The archive contains both complete protocols, JSON/XML reports, source identities, mapping, focused results, and the failed settings screenshot.
Archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 96eeba0be6e05ae2c219c2ba419d086bdc5f07c003f2682b631bb85c6085dd39.

The combined merged PR #427 run uses emulator-5556 with the settings fixture and cache cleanup repair.
Source: `24abb7dbef8671a3ae2427b3c0ed33c26fc60198`.
Identity: `build/pr362-merged427-full-identity.json`.
App SHA-256: `0fc3209a6feeb0eab208a9e14bef4d1649746f54fe68c184537b0a468e3b43ad`.
Test SHA-256: `d36e7b38c95f9a4f44600b615839283d429ca0bd6d3fef841a41ac5a375cba08`.
The run remains incomplete and does not establish complete acceptance.

Executed commands:

```powershell
python $env:TEMP/opencode/pr362-review/parse-instrumentation.py build/pr362-merged419-full-final.log build/pr362-merged419-full-final
python $env:TEMP/opencode/pr362-review/parse-instrumentation.py build/pr362-merged421-full-final.log build/pr362-merged421-full-final
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.feature.files.MainSettingsThemeInstrumentedTest build/pr362-settings-final-no-diagnostics-api36
python build/pr362-djvu-cause-repeats.py
python build/pr362-bundle-completed421.py
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 480000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged427-full.log 2>&1'
```

## Reader download cache lifecycle repair

MainActivity cleanup removed the reader download directory during finish and recreation.
The existing lifecycle test now checks a reader download sentinel alongside the other download sentinels.
Both baseline methods failed because cleanup removed the reader sentinel.
Log: `build/pr362-reader-cache-baseline-api36.log`.
The baseline parser returned one with two complete failures and no process crash.

The cleanup now preserves `reader-packs` alongside the existing download directories.
The repaired lifecycle and fresh DjVu consent group passed three methods in 54.626 seconds.
Log: `build/pr362-reader-cache-fixed-ordered-api36.log`.
The parser returned zero with complete records, no failures, and no skips.
That APK included temporary reader error logging, which the final source removes.
The original full-run DjVu download failure remains unexplained.

The final APK passed both lifecycle methods, but its DjVu consent method failed after 180 seconds.
Log: `build/pr362-reader-cache-final-ordered-api36.log`.
The parser returned one with three complete records, one failure, and no process crash.
This result confirms the cleanup repair but does not resolve intermittent DjVu provisioning.

The final APK build and host gates returned zero with forty-four passing tests.
Log: `build/pr362-reader-cache-final-build.log`.
The UI audit returned zero with zero violations across two Java files.
Design review: extend the existing cleanup exclusion and lifecycle test without adding dependencies or public APIs.
The repair preserves preference keys, storage formats, callbacks, and existing cache cleanup behavior elsewhere.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/lite/debug/app-lite-debug.apk
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python build/pr362-focused.py emulator-5558 io.github.abdurazaaqmohammed.ui.main.PackDownloadCacheLifecycleInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.book.UnifiedDjvuInstrumentedTest build/pr362-reader-cache-final-ordered-api36
python tools/check-ui-system.py --files app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/main/PackDownloadCacheLifecycleInstrumentedTest.java
git diff --check
```

## MuPDF fixture storage repair

PR #420 merged at `6b5d0d5b9` after CI run `53285515660` passed.
Its post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr420-post-merge-compliance.log`.
The merged PR #419 full run later failed MuPDF text extraction because its cache fixture no longer existed.
The lifecycle log records MainActivity destruction 102 milliseconds after the MuPDF test started.
MainActivity destruction deletes ordinary cache files, but this log does not identify the deleting call conclusively.

The test now creates its unique PDF in private files and deletes it after the test.
The test retains normal pack provisioning, native loading, text extraction, and outline assertions.
The API 31 payload feedback and MuPDF group passed three methods in 29.673 seconds.
The parser returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-mupdf-files-ordered-api31.log` and `build/pr362-merged419-mupdf-failure-logcat.txt`.

The APK build and host gates returned zero with forty-four cached passing tests.
The UI audit returned zero with zero violations across one Java file.
Log: `build/pr362-mupdf-fixture-build.log`.
Design review: isolate the fixture from cache cleanup without changing production behavior, dependencies, or public APIs.
Both full runs retain their original APKs and remain separate from the focused result.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.payload.PayloadDialogFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.reader.MupdfPackDeviceTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-mupdf-files-ordered-api31.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/reader/MupdfPackDeviceTest.java
git diff --check
```

## Production repairs

The repair commits appear in [PR_362_FOLLOW_UP_FIXES.md](PR_362_FOLLOW_UP_FIXES.md).
The changes retain preference keys, storage formats, delete confirmations, and business history ownership.
The changes reuse the shared controls and execution helpers.
No dependency changed.


The pinned native runtime still exports the earlier Java package names.
The bridge declarations restore those names without changing downloads, pins, consent, or certificate checks.
The service now promotes itself during creation before an idle stop can complete.
The editor refreshes dirty state after the business session commits each edit.
The graph generator reads the captured document snapshot.
AppOps retains scroll state until the restored content can reach its anchor.
The minimized text editor transfers its business sessions and undo history to the reopened activity.

## Devices and prerequisites

| Serial | Configuration | Use |
| --- | --- | --- |
| `emulator-5554` | Android 7.0, API 24, x86_64 | Compatibility checks |
| `emulator-5556` | Android 12, API 31, x86_64, 4 KiB pages | Main focused checks and full-suite replay |
| `emulator-5558` | Android 16, API 36, x86_64, 4 KiB pages | Additional native prerequisite checks |

`emulator-5560` runs API 37, x86_64, with 16 KiB pages.
`adb shell getconf PAGE_SIZE` returned `16384`.

Every app installation uses `io.github.abdurazaaqmohammed.MPManager.editorregression`.
The sample plugin packages are `com.example.mpextsample` and `com.example.mpthemesample`.
Both sample APK installations returned `Success` on API 31.

## Executed host checks

| Command | Exit | Result |
| --- | ---: | --- |
| `.\gradlew.bat :app:testFullDebugUnitTest :app:assembleLiteRelease --console=plain` | 0 | JVM checks and unsigned Lite release build passed before the later retention repair |
| `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest -PeditorRegressionBuild --console=plain` | 0 | 4,326 JVM tests, 12 skips, no failures before the later retention repair |
| `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest -PeditorRegressionBuild --tests '*FileLineCapsRatchetTest' --tests '*ArchRulesTest' --tests '*DesignRulesComplianceTest' --console=plain` | 0 | 44 focused checks passed after the retention repair |
| `python tools/check-ui-system.py --files <changed production paths>` | 0 | No violations across three layouts and 17 Java files before the later retention repair |
| `git diff --check` | 0 | No whitespace errors |

The release APK is unsigned because this environment has no release signing credentials.
Later focused gates replaced the full JVM XML reports.
The earlier logs remain under the Windows temporary directory.

## Executed device checks

Use this command form for the rows below:

```powershell
python tools/run_ui_regression.py device --serial <serial> --flavor lite --no-build --classes "<selectors>" --out-dir <directory> --timeout <seconds>
```

The runner starts a separate instrumentation process for each class.
The runner retains isolated package data between classes.
The table records completed batches and focused replays.
Do not add these counts together as one suite.

| Directory under `build/` | Serial | Selectors | Timeout | Exit | Result |
| --- | --- | --- | ---: | ---: | --- |
| `pr362-shared-replay` | `emulator-5556` | `UndoPreservingReplaceInstrumentedTest,EditorStatusStripInstrumentedTest,DexJumpDialogInstrumentedTest,PaneListingRegressionTest,ImageViewerDialogsInstrumentedTest,ImageViewerComicModeInstrumentedTest` | 300 | 0 | 42 passed |
| `pr362-second-replay` | `emulator-5556` | FridaGadgetDialogsInstrumentedTest,ScreenOcrRegressionTest,SymbolDrawerIntegrationTest,StorageManagerPageInstrumentedTest,LanTransferActivityInstrumentedTest,LanTransferShutdownInstrumentedTest,BackgroundOperationServiceInstrumentedTest,ProgressManagerDialogInstrumentedTest | 300 | 0 | 38 passed, three OCR assumption skips |
| `pr362-controls-final` | `emulator-5556` | `SetEditDialogsInstrumentedTest,MultiRenameDialogThemeInstrumentedTest,BackgroundOperationServiceInstrumentedTest` | 300 | 0 | 11 passed |
| `pr362-handoff-replay` | `emulator-5556` | `BookmarksDrawerGestureInstrumentedTest,OpenWithDrawerGestureInstrumentedTest` | 300 | 0 | Five passed |
| `pr362-state-replay` | `emulator-5556` | `AppOpsActivityRecreationInstrumentedTest,AppOpsDetailDialogsInstrumentedTest,BookmarksDrawerGestureInstrumentedTest` | 300 | 1 | Eight AppOps methods passed; the bookmark repair passed later |
| `pr362-trace-replay` | `emulator-5556` | `BookmarksDrawerGestureInstrumentedTest,PluginThemeEditorInstrumentedTest` | 300 | 1 | Three plugin theme methods passed; the bookmark repair passed later |
| `pr362-prerequisite-replay` | `emulator-5556` | `BookmarksDrawerGestureInstrumentedTest,ActivityInfoLayoutInstrumentedTest,PluginEventsInstrumentedTest,PluginHooksInstrumentedTest,PluginThemeEditorInstrumentedTest` | 300 | 1 | Overlay, plugin event, and six plugin hook methods passed |
| `pr362-progress-final` | `emulator-5556` | `TranslationAutoTranslateDialogInstrumentedTest,DexBrowserDialogsInstrumentedTest,ProgressManagerDialogInstrumentedTest` | 300 | 1 | Two translation and three shared progress methods passed |
| `pr362-retention-final` | `emulator-5556` | `DexBrowserDialogsInstrumentedTest,EditorRegressionTest` | 300 | 1 | Four decompile methods and 11 editor methods passed; the export fixture needed another repair |
| `pr362-final-editor-signing` | `emulator-5556` | `EditorRegressionTest,io.github.abdurazaaqmohammed.ui.main.SigningMultiAliasInstrumentedTest#wrongPasswordOkGateBlocksSigningUntilCorrected` | 300 | 1 | Signing validation passed; export reached an unsupported Java stream call |
| `pr362-api24-checkpoint` | `emulator-5554` | `EditorRegressionTest,SymbolDrawerIntegrationTest` | 300 | 1 | Nine editor methods and ten symbol methods passed; one clipboard method failed |

The four native writeback methods passed in `pr362-editor-replay` on API 31.
They reached direct save, repeated save, archive writeback, and SAF assertions.
The reader selection and quote method passed in `pr362-remaining-replay` on API 31.
The signing class passed 22 methods before its feedback observer repair.
The focused signing retry passed after that repair.
The API 24 status-strip replay passed three methods after main-thread inflation replaced off-thread inflation.

## Full-suite replay

The API 31 replay uses one instrumentation process for 1,204 methods.
The replay started after the grouped repairs and before the rejected CFG relocation.
The earlier CFG relocation has no net production change.
The later shared frame repair uses a separate APK.
The full-run command is:

```powershell
adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 120000 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

Logs: `build/pr362-full-current/instrumentation.log`.
The run completed 819 methods: 799 passed, 13 failed, and seven assumption skips.
An input timeout interrupted method 820 in `MergeDialogThemeInstrumentedTest`.
The run remains incomplete.
The adb command returned zero; the parser returned one.
The focused API 31 replay passed all four merge-dialog and four native-writeback methods.
The adb exit status alone does not prove that the tests passed.

## Later verification

Both JVM flavors completed 4,326 tests, with zero failures and 12 skips each.
The combined command returned one because the release archive lacked packaging task ordering.
Commit `258194d39` fixes that ordering.
The exact successful archive command follows:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:assembleLiteRelease -PeditorRegressionBuild --console=plain
```

This command returned zero and produced the unsigned release APK and archive.
The full JVM command follows:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest :app:testLiteDebugUnitTest :app:assembleLiteRelease -PeditorRegressionBuild --console=plain
```

The source contained the production repairs through the shared CFG frame and horizontal dialog actions.
The release archive reports `nogit` when the Gradle subprocess cannot read Git identity.

| Directory under `build/` | Serial | Selectors | Timeout | Exit | Result |
| --- | --- | --- | ---: | ---: | --- |
| `pr362-ocr-provision` | `emulator-5558` | `ScreenOcrRegressionTest` | 300 | 0 | Six passed with pinned models and runtime |
| `pr362-ocr-capture` | `emulator-5558` | `ScreenOcrCaptureTest` | 300 | 0 | One passed with two captures, recognition, and service shutdown |
| `pr362-fixture-current` | `emulator-5558` | `NativeReChromeInstrumentedTest,NavigationRegressionTest,SqlitePickersInstrumentedTest,ArchivePasswordPromptInstrumentedTest,ThemeColorEditorInstrumentedTest,ComponentGalleryLegacyInstrumentedTest,TranslationFilterDialogInstrumentedTest` | 300 | 1 | 20 passed; SQLite and translation input tests needed later repairs |
| `pr362-input-final` | `emulator-5558` | `SqlitePickersInstrumentedTest,TranslationFilterDialogInstrumentedTest` | 300 | 1 | SQLite passed both methods; translation Back needed direct dialog dispatch |
| `pr362-back-current` | `emulator-5558` | `TranslationFilterDialogInstrumentedTest` | 300 | 0 | Both methods passed |
| `pr362-contract-final` | `emulator-5558` | `SqlitePickersInstrumentedTest,ThemeEditorManagerInstrumentedTest,DexToolsDialogsInstrumentedTest,PackIconRenderingInstrumentedTest` | 300 | 1 | Ten passed; SQLite passed later |
| `pr362-api31-timeout-replay` | `emulator-5556` | `MergeDialogThemeInstrumentedTest,NativeReWritebackInstrumentedTest` | 300 | 0 | All eight passed |
| `pr362-api37-prerequisites` | `emulator-5560` | `NativeReLibrariesDeviceTest,CapstoneBridgeInstrumentedTest,Aapt2OptimizerIntegrationTest,DjvuDocumentProbeTest,UnifiedDjvuInstrumentedTest,NativeReWritebackInstrumentedTest,BackgroundOperationServiceInstrumentedTest` | 300 | 1 | 14 passed and nine failed |

Use the device command form above for every row.
The API 37 failures include six AAPT2 methods and both DjVu methods.
Their loaders reject 4 KiB ELF alignment on the 16 KiB device.
The SAF writeback method failed before save because the chooser lacked the expected visible Native label.
Three other writeback methods and the service lifecycle method passed.
The API 24 symbol class passed all 11 methods during its later shared replay.
An earlier clipboard failure remains part of the evidence.

## Remaining scope at the earlier checkpoint

Later sections record the completed AAPT2 and DjVu repairs.
The earlier checkpoint still lacked verified 16 KiB binaries.
Do not replace pinned binaries without verifying their origin and behavior.
API 24 native provisioning encountered a certificate trust failure.
Do not weaken certificate verification to make provisioning pass.
The API 31 shared-process timeout still needs an ordered replay.
The later recovered API 37 replay passed the SAF save assertion.
The remaining 136 classes run separately under `build/pr362-suite-tail`.
Keep that replay separate from the interrupted full suite.
Do not claim complete application acceptance from the focused checks.

## Review checkpoint

Source: `ed37a6078`.
The pre-PR compliance command returned zero and passed six tests:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain
```

The UI audit returned zero with no violations across one layout and three Java files.
The STE100 check returned zero with no sentences above 20 words.
`git diff --check` returned zero.
Design review: the repairs reuse shared controls, preserve domain ownership, and keep Java files within their frozen caps.
No dependency changed.

| APK | Bytes | SHA-256 |
| --- | ---: | --- |
| `app/build/outputs/apk/lite/debug/app-lite-debug.apk` | 50400611 | `5aace9627ddcf6f06b0086b6359ecbcdcf24376b114d5459310b76df68899f4c` |
| `app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk` | 9828834 | `d7f3787690a391d0925e6df2ff7d0d10cdec9863f3f52434463c0317697acb89` |


## Native compatibility repair after PR #382

PR #382 merged at `423bd8bc5`.
CI run `53126867495` passed.
The post-merge design scan passed six tests with exit status zero.

The DjVu rebuild uses unchanged pinned upstream source and NDK 29.
Read [DJVU_PACK.md](DJVU_PACK.md) for provenance and rebuild commands.
A clean rebuild from the published source archive produced identical artifact hashes.
The app retains consent, HTTPS, size checks, and SHA-256 checks.
The new directory version prevents loading the earlier pack.

Executed commands:

```powershell
python tools/build-djvu-pack.py --sdk "$env:LOCALAPPDATA/Android/Sdk" --source build/pr362-djvu-source
python build/pr362-djvu-source-rebuild/tools/build-djvu-pack.py --sdk "$env:LOCALAPPDATA/Android/Sdk" --source build/pr362-djvu-source-rebuild/upstream --work build/pr362-djvu-source-rebuild-check
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.*' :app:assembleLiteRelease --console=plain
```

All four commands returned zero.
The host command passed 47 tests and produced the unsigned Lite release APK.
The archive retained `nogit` because the Gradle subprocess could not read Git identity.

The device commands used the standard isolated runner:

```powershell
$runner = 'io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner'
$classes = 'io.github.abdurazaaqmohammed.ui.reader.book.UnifiedDjvuInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.DjvuDocumentProbeTest'
adb -s emulator-5560 shell am instrument -w -r -e class $classes $runner
$classes += ',io.github.abdurazaaqmohammed.util.io.MultiRenameDialogThemeInstrumentedTest'
adb -s emulator-5558 shell am instrument -w -r -e class $classes $runner
```

Both adb commands returned zero and completed without failed tests.
The API 37 run passed both DjVu tests with 16 KiB pages.
The API 36 run passed eight tests, including both DjVu tests and six rename tests.
Logs: `build/pr362-djvu-16k-production.log` and `build/pr362-djvu-4k-production.log`.
These tests used normal consent and verified downloads without staged-library overrides.
ARM execution remains unverified.

The recovered API 37 emulator also passed all four native writeback tests.
The earlier SAF failure occurred while a System UI ANR dialog covered the app.
Log: `build/pr362-api37-writeback-recovered.log`.
Do not discard the earlier failure or infer complete matrix acceptance.

The API 31 tail replay finished across 136 separate class invocations.
The parser found 370 successes, five failures, three assumption skips, and one unfinished method.
The signing class timed out after 14 successes.
Keep this replay separate from the interrupted full-suite invocation.
The runner summary miscounts skips and omits completed methods in the timed-out class.
Use parsed method statuses for counts.


## Device fixture repairs after PR #383

PR #383 merged at `6f7a99f26` after CI run `53132395753` passed.
The post-merge design scan returned zero and passed six tests.
Log: `build/pr383-post-merge-compliance.log`.

The bottom-bar fixture preserves the migration prompt preference and animator scale.
The swipe uses the activity decor coordinates and retains the selection and geometry assertions.
The network fixture waits for its named file and compares rendered icon pixels.
Its files use private persistent storage to avoid cache cleanup.
The SAF fixture selects primary storage before opening Documents.
It retains the real system consent and persisted tree assertions.

Executed build command:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
```

The command returned zero.
The API 36 bottom-bar replay passed all ten tests.
The API 31 bottom-bar and rename replay passed all sixteen tests.
Logs: `build/pr362-bottom-bar-repaired.log` and `build/pr362-api31-bottom-rename-replay.log`.
The API 36 network-row and SAF replay passed both tests.
Log: `build/pr362-fixtures-reboot-api36.log`.

Executed device command forms:

```powershell
$runner = 'io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner'
adb -s emulator-5558 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.main.BottomBarSelectionStabilityTest $runner
adb -s emulator-5556 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.main.BottomBarSelectionStabilityTest,io.github.abdurazaaqmohammed.util.io.MultiRenameDialogThemeInstrumentedTest $runner
adb -s emulator-5558 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.utils.NetworkRegressionTest#ftpWebdavAndSmbRowsShareLocalMetricsAndIcons,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest $runner
```

These three adb commands returned zero with complete passing instrumentation results.
API 31 repeats of the network-row and SAF group timed out during launch.
Log: `build/pr362-fixtures-api31-final.log`.
Do not infer an API 31 pass from the API 36 result.
The timed-out signing theme method passed individually on API 36.
Log: `build/pr362-signing-theme-replay.log`.
The earlier signing class timeout remains unresolved in the ordered matrix.


## Framework prompt fixture

PR #384 merged at `0c091d4b3` after CI run `53137141128` passed.
The post-merge design command returned zero with six passing tests.
Log: `build/pr384-merged-compliance.log`.

The API 36 full run found a framework prompt fixture that depended on an empty framework cache.
The fixture now selects XML decoding and parks the selected cached framework until the test ends.
The fixture restores the cached framework and the original preferences after the test.
The dialog and cancellation assertions remain intact.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.feature.apk.ApkInfoDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

All commands returned zero.
The class passed all three tests on API 31.
Log: `build/pr362-framework-prompt-repaired.log`.
The separate API 36 full run retains the earlier fixture failure.


## AAPT2 runtime repair

The source-built runtime fixes 64-bit loading on devices with 16 KiB memory pages.
Read [AAPT2_PACK.md](AAPT2_PACK.md) for source pins, build details, and binary verification.
The app retains consent, HTTPS, size limits, binary hashes, and the existing JNI runner.
The app retains the original 32-bit runtime.

Executed build and host commands:

```powershell
wsl -d Ubuntu -u root -- python3 '/mnt/c/Users/zaqas/OneDrive - wanin/Desktop/MP-Manager/tools/build-aapt2-pack.py' --source /opt/pr362/sdk-tools --ndk /opt/pr362/android-ndk-r29 --protoc /opt/pr362/protoc-official/bin/protoc --prepared --out '/mnt/c/Users/zaqas/OneDrive - wanin/Desktop/MP-Manager/build/pr362-aapt2-dist'
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.feature.apk.Aapt2*' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.*' :app:assembleLiteRelease --console=plain
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
```

All four commands returned zero.
The host command passed 65 tests without failures or skips and produced the unsigned Lite release.
Logs: `build/pr362-aapt2-package.log`, `build/pr362-aapt2-production-build.log`, `build/pr362-aapt2-host.log`, and `build/pr362-aapt2-extra-build.log`.

Executed device command forms:

```powershell
$runner = 'io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner'
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest#binaryConsentCancelThenDownloadRunsReadyCallback,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest $runner
adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest#binaryConsentCancelThenDownloadRunsReadyCallback,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest,io.github.abdurazaaqmohammed.feature.files.FontPreviewDialogInstrumentedTest $runner
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 180000 -e class io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest $runner
adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 180000 -e class io.github.abdurazaaqmohammed.feature.sqlite.SqlitePickersInstrumentedTest#pageSizePickerRepaginatesAndDelimiterSelectionApplies,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest $runner
```

All adb commands returned zero.
The first two runs passed ten and eleven tests, respectively.
The API 31 run includes the font fixture repair that remains a separate change.
The third run passed all eleven AAPT2 tests, including decoding and compilation.
The fourth run passed eleven AAPT2 tests and failed the separate SQLite cancellation test.
The fourth run used the earlier SQLite fixture.
Logs use `pr362-aapt2-production-` and `pr362-aapt2-resources-` prefixes under `build/`.

The consent test cancels before download and checks that the callback does not run.
It then accepts the download and requires one callback after binary verification.
The integration tests use the normal downloader and verified entry offset.
The tests do not stage an alternate binary.
The 16 KiB emulator required recovery from a System UI ANR before these checks.
ARM execution and the complete device matrix remain open.
Design review: reuse the existing downloader and runner, preserve module boundaries, and retain the Java line caps.
No dependency changed.


## Feedback and font fixture isolation

PR #386 merged at `ee4fdc332` after CI run `53146419148` passed.
The post-merge design scan passed six tests with exit status zero.
Log: `build/pr386-post-merge-compliance.log`.

The font preview fixture now uses private files outside application cache cleanup.
The ARSC feedback fixture uses a unique private file and waits for the loaded model.
The fixture saves and restores the startup hint preference.
The observer accepts the actual Toast or Snackbar marker and retains the no-dialog assertion.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.files.FontPreviewDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

All commands returned zero.
All three tests passed on API 31.
Logs: `build/pr362-feedback-observer-build.log` and `build/pr362-feedback-font-final.log`.
The earlier observer incorrectly required a marker inside the activity during Toast feedback.
The earlier five-method replay also failed SQLite cancellation and crashed before the final method completed.
Keep that incomplete replay separate from the three passing tests.

Additional unchanged checks:

```powershell
.\gradlew.bat :samples:plugin-sample:assembleDebug :samples:theme-sample:assembleDebug --console=plain
adb -s emulator-5560 install -r samples/plugin-sample/build/outputs/apk/debug/plugin-sample-debug.apk
adb -s emulator-5560 install -r samples/theme-sample/build/outputs/apk/debug/theme-sample-debug.apk
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 180000 -e class io.github.abdurazaaqmohammed.plugins.ipc.PluginEventsInstrumentedTest,io.github.abdurazaaqmohammed.plugins.ipc.PluginHooksInstrumentedTest,io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeEditorInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.hardening.HardeningDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 180000 -e class io.github.abdurazaaqmohammed.feature.sqlite.SqlitePickersInstrumentedTest#pageSizePickerRepaginatesAndDelimiterSelectionApplies io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

All commands returned zero.
The API 37 plugin group passed ten tests after both sample installations.
The hardening group passed three tests with the larger per-method timeout.
The SQLite cancellation method passed on API 37 but still failed on API 31.
The temporary SQLite input experiments have no net source change.
The framework download method passed on API 37; the following four Logcat methods failed during launch readiness.
Logs: `build/pr362-plugin-api37.log`, `build/pr362-hardening-api37-final.log`, `build/pr362-sqlite-api37.log`, and `build/pr362-framework-logcat-api37.log`.
These focused outcomes do not complete the ordered device matrix.
Design review: retain production behavior, use existing controls, preserve preferences, and keep test fixtures private.
No dependency changed.


## SQLite picker cancellation

PR #389 merged at `f1b62b292` after CI run `53150667632` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr389-post-merge-compliance.log`.

DocumentsUI can consume Back while navigating folders or dismissing its keyboard.
The fixture now permits four Back actions and checks DocumentsUI ownership before each action.
The fixture waits for viewer focus after each action.
The fixture retains delimiter, pagination, cancellation, and appearance assertions.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 180000 -e class io.github.abdurazaaqmohammed.feature.sqlite.SqlitePickersInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

All commands returned zero.
Both tests passed on API 31.
Logs: `build/pr362-sqlite-bounded-build.log` and `build/pr362-sqlite-bounded.log`.
Earlier single-Back and two-Back replays failed and remain in the local logs.

The API 37 Logcat class passed four tests after the notification permission grant.
The earlier launch failures showed the system notification permission dialog.
Executed commands:

```powershell
adb -s emulator-5560 shell pm grant io.github.abdurazaaqmohammed.MPManager.editorregression android.permission.POST_NOTIFICATIONS
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

Both commands returned zero.
Log: `build/pr362-logcat-permission-api37.log`.
The unchanged class retains its actual Settings, Cancel, Back, persistence, recreation, and crash-deletion assertions.
Design review: preserve production behavior and use the existing UI Automator dependency.
No dependency changed.


## Gallery progress animation

PR #390 merged at `f19c8cdf9` after CI run `53151724299` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr390-post-merge-compliance.log`.

The gallery progress sample contains a continuous indeterminate animation.
The fixture now waits for two frames instead of requiring an idle main queue during that animation.
The fixture retains screenshot, palette, geometry, progress dismissal, RTL, and font-scale assertions.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 600000 -e class io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryMatrixInstrumentedTest#systemAndBuiltInThemesAtLargeFontAndRtl io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-gallery-stable.log 2>&1'
adb -s emulator-5560 pull /sdcard/pr362-gallery-stable.log build/pr362-gallery-stable.log
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.*' --console=plain
```

All commands returned zero.
The gallery method passed with all five appearance configurations in 157 seconds.
The host command passed 47 tests without failures or skips.
Logs: `build/pr362-gallery-frame-build.log`, `build/pr362-gallery-stable.log`, and `build/pr362-final-host-gates.log`.
The earlier full gallery class passed four methods and timed out during the system-theme method.
A later replay lost ADB output and failed screenshot capture and cleanup after the automation connection dropped.
The device-side log above preserves the final passing result.
Design review: retain production behavior and use the existing frame-wait helper.
No dependency changed.


## Signing profile probe timing

The profile click applies the saved alias before an asynchronous probe updates it.
The fixture now checks the temporary alias inside the same UI callback.
The fixture retains the final alias, preference, adapter, and helper assertions.
Seven cases cover JKS, BKS, PKCS12, debug keys, and extension-based probe selection.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
$methods = 'savedProfileAppliesToMultiAliasKeystore','debugProfileWithEmptyPassphraseProbesSoleAlias','pkcs12ProfileAppliesToMultiAliasKeystore','bksProfileAppliesToMultiAliasKeystore','extensionlessProfileAppliesThroughCandidateProbe','extensionlessPkcs12ProfileAppliesThroughCandidateProbe','keystoreSuffixProfileAppliesThroughCandidateProbe'
$selectors = ($methods | ForEach-Object { 'io.github.abdurazaaqmohammed.ui.main.SigningMultiAliasInstrumentedTest#' + $_ }) -join ','
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 240000 -e class $selectors io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

All commands returned zero.
All seven tests passed on API 37.
Logs: `build/pr362-signing-transient-build.log` and `build/pr362-signing-transient-final.log`.
The earlier shared-process run failed after the probe replaced the temporary alias before the polling assertion.
Design review: preserve production behavior and retain assertions for both the initial and final states.
No dependency changed.

## Media tutorial and healthy automation replay

PR #391 merged at `4ebabb59d` after CI run `53155648851` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr391-post-merge-compliance.log`.

The media window dump identified `ImmersiveModeConfirmation` as the focused window.
The hierarchy showed the system tutorial title and its confirmation button above the player dialog.
The fixture now confirms that tutorial and waits for dialog focus before sending Back.
The fixture retains actual Back input, dismissal, font, theme, persistence, and recreation assertions.
Earlier direct-dispatch and focus-only experiments failed and remain in the local logs.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.ViewerFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.ui.main.SigningMultiAliasInstrumentedTest#wrongPasswordOkGateBlocksSigningUntilCorrected,io.github.abdurazaaqmohammed.ui.main.SigningMultiAliasInstrumentedTest#signingDialogUnderPackDynamicRtlAndLargeFont io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-media-tutorial-final.log 2>&1'
adb -s emulator-5560 pull /sdcard/pr362-media-tutorial-final.log build/pr362-media-tutorial-final.log
```

All commands returned zero.
All nine tests passed on API 37 in 179 seconds.
The reader feedback and two signing methods required no source change for this replay.
Logs: `build/pr362-media-tutorial-build.log` and `build/pr362-media-tutorial-final.log`.
Design review: preserve production behavior, use the existing UI Automator dependency, and retain actual cancellation input.
No dependency changed.
## Reader, comparison, and feedback fixture repairs

PR #392 merged at `4fdae7b23` after CI run `53157562550` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr392-post-merge-compliance.log`.

The selection fixture waits for Copy completion and the system clipboard preview to close.
The fixture uses UI Automator to click the floating selection toolbar.
The fixture retains clipboard, selected text, stored quote, anchor, and rendered highlight assertions.
The picker fixture selects folder rows through `android:id/title`.
This selector excludes the API 37 Documents filter chip.
The fixture verifies its MediaStore path and retries stale navigation nodes within the existing timeout.
The comparison fixture waits for all three source rows before applying a filter.
The archive feedback fixture observes the existing Toast and Snackbar routes.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
$readers = 'io.github.abdurazaaqmohammed.ui.reader.book.UnifiedSelectionQuoteInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest'
adb -s emulator-5558 shell am instrument -w -r -e timeout_msec 240000 -e class $readers io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5560 shell am instrument -w -r -e timeout_msec 240000 -e class $readers io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.book.UnifiedSelectionQuoteInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest,io.github.abdurazaaqmohammed.utils.TextComparisonRegressionTest,io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-readers-group-final.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.*' --console=plain
```

All commands returned zero.
Both reader tests passed on API 36 and API 37.
The final API 36 group passed all eleven tests in 105 seconds.
The host command reused 47 cached passing tests.
Logs: `build/pr362-clipboard-final-build.log`, `build/pr362-clipboard-emulator-5558.log`, and `build/pr362-clipboard-emulator-5560.log`.
Logs: `build/pr362-readers-group-final.log` and `build/pr362-reader-final-host.log`.
Earlier gesture, toolbar, focus-only, and broad text selectors failed and remain in the local logs.
The earlier eleven-test group passed ten tests before the clipboard-preview repair.
Design review: preserve production behavior, reuse existing dependencies, and delete obsolete fixture lookup helpers.
No dependency changed.

## API 36 full-run capture and focused recovery

The original API 36 instrumentation survived the ADB transport loss.
Its runner reported completion at 11:28 with 1,204 tests and 44 failures.
That runner summary does not distinguish assumption skips reliably.
The retained protocol contains 875 completed methods: 854 passes, sixteen failures, and five assumption skips.
The protocol lacks the terminal result and remains incomplete.
The continuous TestRunner log includes the runner summary and later diagnostic runs.
Filter that log to the original PID `8863` when reviewing the full run.
Do not combine later replays into a synthetic full-suite pass.
The installed test APK predates the later fixture repairs.

Logs: `build/pr362-api36-full-final.log`, `build/pr362-api36-logcat-recovery.log`, and `build/pr362-api36-logcat-continuous.log`.
The unchanged healthy replay passed thirteen of fifteen methods.
Its two reader failures prompted the repairs above.
Log: `build/pr362-recovered-failures.log`.

The API 37 network replay required `android.permission.ACCESS_LOCAL_NETWORK`.
The permission dialog blocked activity launch before the grant.
After the grant, the thirteen-method class recorded eleven passes, one failure, and one assumption skip.
The remaining failure timed out during mDNS registration.
The SMB method skipped because no disposable SMB fixture existed.
Wi-Fi connection attempts found no scan results; cellular connectivity remained available.
Do not classify the mDNS failure as a product defect without a working multicast network.
Log: `build/pr362-network-granted.log`.

The storage test required a secondary volume.
The isolated API 37 emulator had no mounted secondary volume.
A new virtual disk supplied the disposable volume.
Both storage tests then passed without source changes.

Executed prerequisite commands:

```powershell
adb -s emulator-5560 shell pm grant io.github.abdurazaaqmohammed.MPManager.editorregression android.permission.ACCESS_LOCAL_NETWORK
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.utils.NetworkRegressionTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-network-granted.log 2>&1'
adb -s emulator-5560 shell sm set-virtual-disk true
adb -s emulator-5560 shell sm partition disk:7,424 public
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.util.io.StorageDiscoveryInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-storage-provisioned.log 2>&1'
```

All adb commands returned zero.
The network protocol records the failure and skip above despite the zero adb status.
The storage protocol records two passes.
Log: `build/pr362-storage-provisioned.log`.
WARNING: The partition command formats the named disk. Use only the new disposable virtual disk.

The final UI audit reported two existing raw-menu constructions in `TextComparisonRegressionTest`.
Those constructions create test menus and have no change in this repair.
The other three changed test files reported no UI violations.
The STE100 check and `git diff --check` returned zero.

## Final merged build and network prerequisites

PR #393 merged at `f967375c5` after CI run `53163160402` passed.
The post-merge compliance command returned zero with six passing tests.
Log: `build/pr393-post-merge-compliance.log`.

The final build command returned zero:

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest :app:assembleLiteRelease -PeditorRegressionBuild --console=plain
```

The JVM suite completed 4,326 tests, with zero failures and twelve skips.
The debug APK, test APK, unsigned release APK, and release archive completed.
Log: `build/pr362-final-build-and-host.log`.
The APK metadata identifies the isolated `.editorregression` packages.
The archive retains the `nogit` limitation described above.

The first disposable SMB server used Impacket 0.13.1 on loopback port 1445.
Its interoperability test failed after upload and directory listing.
Cleanup then reported a closed share.
Log: `build/pr362-smb-provisioned.log`.
This result does not establish an application defect.
The initial Samba setup also failed before the local server started.
Log: `build/pr362-samba-provisioned.log`.

A separate Ubuntu Samba server then listened on loopback port 1446.
The disposable share used the test credentials from `NetworkRegressionTest`.
The API 36 SMB round trip passed without application changes.
The test checked Unicode names, upload, download, empty files, rename, and deletion.
Log: `build/pr362-samba-final.log`.

The spare API 36 emulator regained Wi-Fi after a cold start.
The complete framework and network replay then passed fourteen tests in 102 seconds.
That replay includes the framework download, SMB round trip, and mDNS discovery.
The API 36 permission-grant attempt failed because that platform does not define `ACCESS_LOCAL_NETWORK`.
The instrumentation and log-copy commands returned zero.

Executed commands:

```powershell
adb -s emulator-5558 reverse tcp:1446 tcp:1446
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 -e class io.github.abdurazaaqmohammed.feature.apk.FrameworkExtractorDeviceTest,io.github.abdurazaaqmohammed.utils.NetworkRegressionTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-network-coldboot-final.log 2>&1'
adb -s emulator-5558 pull /sdcard/pr362-network-coldboot-final.log build/pr362-network-coldboot-final.log
```

Log: `build/pr362-network-coldboot-final.log`.
Keep this focused API 36 result separate from the updated API 37 full run.
The updated full run retains its earlier GitHub DNS failure.
Its device-side log is `/sdcard/pr362-api37-updated-full.log`.
The run uses the APK built at `9691280c8` and includes 1,207 methods.
The merge at `f967375c5` contains the same source changes.
Do not install another APK or launch another instrumentation process on that device until completion.

## Open With gesture focus

The updated API 37 run failed the Open With modal gesture test before the focus repair.
The unchanged API 36 replay also failed its blocked-swipe assertion.
The fixture now waits for dialog input focus before injecting the swipe.
The fixture retains actual input, modal blocking, dismissal, drawer opening, and drawer closing assertions.
The focused API 36 replay passed one test.
The related Open With and bookmark group passed all five tests in 33 seconds.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.files.OpenWithDrawerGestureInstrumentedTest,io.github.abdurazaaqmohammed.feature.files.BookmarksDrawerGestureInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-openwith-focus-group.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/OpenWithDrawerGestureInstrumentedTest.java
```

The build, device commands, and UI audit returned zero.
The UI audit reported no violations.
Logs: `build/pr362-openwith-focus-build.log`, `build/pr362-openwith-focus.log`, and `build/pr362-openwith-focus-group.log`.
Design review: preserve production behavior and wait for the existing modal input contract.
No dependency changed.
The compliance command returned zero with six cached passing tests.
Log: `build/pr362-openwith-focus-compliance.log`.

## Frida picker visibility wait

PR #395 merged at `684db3824` after CI run `53169587521` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr395-post-merge-compliance.log`.

The updated API 37 run failed the Frida sort test during a one-millisecond picker lookup.
The unchanged API 36 replay passed all five class methods.
The fixture now polls the original picker for attachment and visibility on the main thread.
The fixture retains sort persistence, picker visibility, and cancellation assertions.
The repaired API 36 class passed all five tests in 24 seconds.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.FridaConsoleDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-frida-picker-final.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain
```

All commands returned zero.
The compliance command reused six cached passing tests.
Logs: `build/pr362-frida-picker-build.log`, `build/pr362-frida-picker-final.log`, and `build/pr362-frida-picker-compliance.log`.
The unchanged SQLite picker class also passed both methods on API 36.
Log: `build/pr362-sqlite-updated-replay.log`.
The API 37 ordered run retains its rejected Back-input failure.
Design review: preserve production behavior and use the existing main-thread polling helper.
No dependency changed.


## Locale cleanup and MCP row readiness

PR #396 merged at `06df397ae` after CI run `53170818423` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr396-post-merge-compliance.log`.

The ordered API 37 run retained Ukrainian after the language-pack test finished.
Later failures compared English expectations with Ukrainian activity text.
The language-pack fixture now reads framework application locales on API 33 and later.
The fixture restores locales before closing its settings activities.
The fixture checks locale restoration, active language restoration, and test-pack removal.
Older platforms retain the AppCompat locale path.
The fixture preserves the original application locales.

The API 36 ordered locale, feedback, ARSC, and Jiagu group passed all sixteen tests.
Log: `build/pr362-locale-cleanup-group.log`.
The broader eighteen-class replay completed fifty-two tests with fifty-one passes and one failure.
The translation export feedback observer missed its invalid-path message.
Log: `build/pr362-locale-cascade-group.log`.
The unchanged translation export class later passed all three methods with the repaired MCP class.
That focused group passed all seven tests in 31 seconds.
Log: `build/pr362-mcp-translation-replay.log`.
These focused passes do not erase the ordered translation failure.
The ARSC dialog fixtures remain unchanged.

The ordered API 37 MCP deletion test clicked a missing child row.
The repaired fixture finds the named seeded rule and waits for visibility.
The fixture retains cancellation, confirmation, and persistence assertions.
The final MCP implementation uses an optional lookup so polling can retry.
The final seven-test group includes all four MCP methods.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.i18n.UkrainianPackInstrumentedTest,io.github.abdurazaaqmohammed.privilege.internal.StartupPrivilegesFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ApkSignatureToolsFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscConfigUiDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscEditorDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.JiaguDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-locale-cleanup-group.log 2>&1'
$classArg = 'io.github.abdurazaaqmohammed.i18n.UkrainianPackInstrumentedTest,io.github.abdurazaaqmohammed.mcp.McpServerDialogInstrumentedTest,io.github.abdurazaaqmohammed.privilege.internal.StartupPrivilegesFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ApkSignatureToolsFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscConfigUiDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscConfigUiFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscEditorDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscEditorFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.ArscQuerierDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.JiaguDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignWrapperDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignWrapperFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.frida.FridaGadgetFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.frida.FridaModuleDialogsInstrumentedTest'
adb -s emulator-5558 shell "am instrument -w -r -e timeout_msec 240000 -e class $classArg io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-locale-cascade-group.log 2>&1"
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.mcp.McpServerDialogInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-mcp-translation-replay.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/i18n/UkrainianPackInstrumentedTest.java app/src/androidTest/java/io/github/abdurazaaqmohammed/mcp/McpServerDialogInstrumentedTest.java
```

All shell commands returned zero, including the instrumentation command with one test failure.
The host command passed forty-four tests without failures or skips.
The final repeated host command returned zero and reused those passing tests.
Log: `build/pr362-locale-mcp-final-host.log`.
Log: `build/pr362-locale-cleanup-host.log`.
The build logs are `build/pr362-locale-cleanup-build.log` and `build/pr362-locale-mcp-final-build.log`.
The UI audit found zero violations.
Design review: reuse existing polling and lifecycle APIs, preserve production behavior, and add no dependencies.
The API 37 full run continues with its original APK and failure record.
The API 33-and-later locale cleanup passed on API 36.
This slice does not establish older-platform locale cleanup or complete device acceptance.


## Merged locale repair and later diagnostics

PR #397 merged at `1ad40f717` after CI run `53175486682` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr397-post-merge-compliance.log`.
The ordered locale and tools replay passed eleven tests in 139 seconds.
The ordered locale, MultiDex, password-manager, accessibility, and gallery replay passed eight tests in 331 seconds.
These groups include the repaired Ukrainian fixture before the affected classes.
Logs: `build/pr362-locale-tools-group.log` and `build/pr362-locale-gallery-group.log`.

Executed commands:

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.i18n.UkrainianPackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.frida.FridaModuleFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.loginjection.LogInjectionDialogInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.privacy.PrivacyAuditDialogInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.privacy.PrivacyAuditFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-locale-tools-group.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.i18n.UkrainianPackInstrumentedTest,io.github.abdurazaaqmohammed.ui.apk.MultiDexPickerInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ArchivePasswordsManagerInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryAccessibilityInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.components.ComponentGalleryLegacyInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-locale-gallery-group.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-api36-merged-full.log 2>&1'
```

All three instrumentation shell commands started successfully.
The first two commands returned zero with complete passing protocol records.
The third command continues with the test APK from `0c1fd615a`.
Merge `1ad40f717` contains the same source changes.
The API 36 run has working Wi-Fi, pinned OCR models, Samba, and disposable public storage.
The disposable volume is `6BBC-1522`.
The API 37 run continues separately with its earlier APK and leaked locale.
Do not combine either full-run record with focused replay results.

The new API 36 run failed AAPT2 linking after successful resource compilation.
Later fixtures removed its temporary compiler log.
The AAPT2 fixture now includes compiler output in compile and link assertion messages.
The assertions still require zero exit status.
The diagnostic build returned zero.
Log: `build/pr362-aapt2-diagnostics-build.log`.

The spare API 31 AAPT2 replay failed all eleven methods during GitHub DNS lookup.
Log: `build/pr362-aapt2-diagnostic-api31.log`.
A separate replay used the existing binary after its pinned SHA-256 check.
That replay passed all eleven methods in 4.287 seconds.
Log: `build/pr362-aapt2-staged-api31.log`.
This replay does not establish normal download behavior.
The standalone binary also compiled and linked against a copy of the API 36 framework on API 31.
These results do not resolve the ordered API 36 JNI link failure.

Executed diagnostic commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-aapt2-staged-api31.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain
```

Design review: retain all behavioral assertions, expose existing compiler diagnostics, and add no dependencies.

The diagnostic host command returned zero and reused forty-four passing architecture, design, and line-count tests.
Log: `build/pr362-aapt2-diagnostics-host.log`.
The UI audit, STE100 check, and diff check returned zero.


## AAPT2 child output flush

PR #398 merged at `fdeaab120` after CI run `53179008844` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr398-post-merge-compliance.log`.
The API 31 locale group passed seven tests in 77.701 seconds.
Log: `build/pr362-locale-api31-group.log`.
The separate API 36 AAPT2 class passed eleven tests with the verified binary.
The API 36 consent and integration group completed fifteen methods without failures.
Logs: `build/pr362-aapt2-staged-api36.log` and `build/pr362-aapt2-consent-ordered-api36.log`.

The spare API 36 settings screenshots initially included a System UI ANR dialog.
The system dialog dimmed the screenshot and captured input.
After dismissal, all four unchanged settings methods passed.
The Open With fixture also needed its isolated storage permission.
Its provisioned replay passed one test.
The later ordered file-tools, font, FTP, history, settings, and Open With group passed eleven tests.
Logs: `build/pr362-settings-openwith-no-anr.log`, `build/pr362-openwith-provisioned.log`, and `build/pr362-settings-predecessors-api36.log`.
The signing and translation feedback group passed nine tests in 84.530 seconds.
Log: `build/pr362-translation-predecessors.log`.
These focused passes do not erase earlier ordered failures.
The full-run Black surface failure remains unresolved.

A broader AAPT2 replay stalled after twelve complete methods.
The protocol records eleven passes and one assumption skip before the stall.
The child stack shows `fflush_all` waiting for an inherited file-stream mutex.
The JNI runner called `fflush(NULL)` after AAPT2 returned.
A lock from another parent thread can remain locked in the child.
The repair flushes stdout and stderr only.
The repair preserves command output and diagnostic output.
The repair retains the existing JNI interface, binary pins, and consent flow.
Logs: `build/pr362-aapt2-full-predecessors-stalled.log` and `build/pr362-aapt2-stall-native.txt`.

The native regression test locks an unrelated stream before the child forks.
The old global-flush implementation failed with exit 134 after the child alarm.
The repaired implementation passed with exit zero on API 24, API 36, API 37, and Linux.
The API 37 device uses 16 KiB pages.
The regression test checks stdout and stderr contents.
CI now runs the native regression test with the JDK JNI headers.
Log: `build/pr362-aapt2-old-flush-result.log`.
The rebuilt four-ABI libraries retain 16 KiB load-segment alignment.
The debug APK contains those exact libraries.
This slice executes x86_64 only.

The repaired ordered API 36 replay completed twenty-three methods in 94.129 seconds.
The protocol records twenty-two passes, one assumption skip, and zero failures.
The skip applies to installation chrome because the binary already exists.
Log: `build/pr362-aapt2-flush-ordered.log`.
The earlier build packaged both APKs, then failed while writing the Gradle problems report.
The repeated build disabled that report and returned zero.
It built debug, test, unsigned release, and release archive outputs.
Its JVM result contains 4,326 tests, zero failures, and twelve skips.
Logs: `build/pr362-aapt2-flush-build.log` and `build/pr362-aapt2-flush-final-build.log`.
The architecture, design, and line-count command returned zero with forty-four passing tests.
Log: `build/pr362-aapt2-flush-gates.log`.
Both full runs retain their original APKs.

Executed commands:

```powershell
$clang = "$env:LOCALAPPDATA/Android/Sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe"
& $clang --target=x86_64-linux-android23 -O2 app/src/test/c-aapt2/flush_output_test.c -ldl -o build/pr362-aapt2-flush-test
adb -s emulator-5556 push build/pr362-aapt2-flush-test /data/local/tmp/pr362-aapt2-flush-test
adb -s emulator-5556 shell chmod 755 /data/local/tmp/pr362-aapt2-flush-test
adb -s emulator-5556 shell /data/local/tmp/pr362-aapt2-flush-test
wsl -d Ubuntu -- bash -lc 'cd "/mnt/c/Users/zaqas/OneDrive - wanin/Desktop/MP-Manager" && gcc -pthread -Ibuild app/src/test/c-aapt2/flush_output_test.c -ldl -o /tmp/pr362-aapt2-flush-test && /tmp/pr362-aapt2-flush-test'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.app.UpdateControllerFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.APKExtractorDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.APKExtractorFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizerIntegrationTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-aapt2-flush-ordered.log 2>&1'
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest :app:assembleLiteRelease :app:testFullDebugUnitTest -PeditorRegressionBuild --console=plain --no-problems-report
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain --no-problems-report
```

The Linux command used a copied NDK JNI header under `build/`.
The first Linux attempt failed because this WSL distribution has no JDK headers.
Design review: repair the existing runner, retain interfaces, and add no dependencies.


## Translation feedback fixture isolation

PR #399 merged at `837d9ad24` after CI run `53186013649` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr399-post-merge-compliance.log`.
The API 36 full run later repeated the translation invalid-path feedback failure.
The fixture previously waited for its controller before the ARSC model finished loading.
The activity can show its first-use hint after that asynchronous load.
The fixture now suppresses and restores that hint preference.
The fixture waits for the parsed model and owns a unique private ARSC file.
Cleanup removes the fixture and its backup.
The assertion now reports observed Toast text when feedback remains missing.
The four-second feedback limit and behavioral assertions remain unchanged.
This setup repair does not establish the cause of every ordered feedback failure.

The unchanged API 31 class passed three tests in 21.441 seconds.
The repaired signing and translation group passed nine tests in 82.126 seconds on API 31.
Logs: `build/pr362-translation-api31-baseline.log` and `build/pr362-translation-isolated-group.log`.
The test APK build returned zero.
Log: `build/pr362-translation-isolation-build.log`.
The architecture, design, and line-count command returned zero with forty-four cached passing tests.
Log: `build/pr362-translation-isolation-host.log`.
The UI audit and diff check returned zero.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.re.apk.SignWrapperDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignWrapperFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-isolated-group.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain --no-problems-report
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/re/apk/TranslationExportFeedbackInstrumentedTest.java
```

The instrumentation shell command returned zero with complete passing protocol records.
Design review: reuse existing preference isolation and model readiness checks without changing production behavior.
Both full runs continue with their original APKs.
Keep their failures separate from focused passes.

## Broader feedback and plugin verification

PR #400 merged at `7dba45b3c` after CI run `53189639707` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr400-post-merge-compliance.log`.
The API 31 feedback replay passed all fifty-two tests in 464.247 seconds.
The parser confirmed complete protocol records without failures or skips.
The instrumentation shell and parser commands returned zero.
Log: `build/pr362-translation-broad-api31.log`.
The replay includes the Ukrainian fixture, MCP rules, ARSC dialogs, signing, translation feedback, and Frida dialogs.
The test APK includes the PR #400 setup repair.
The same API 36 group passed all fifty-two tests in 366.902 seconds.
The parser confirmed complete protocol records without failures or skips.
The instrumentation shell and parser commands returned zero.
Log: `build/pr362-translation-broad-api36-latest.log`.
This result does not replace either full-suite result.

The API 31 plugin replay passed seven tests in 1.641 seconds after sample installation.
The sample APK build returned zero.
Logs: `build/pr362-samples-build.log` and `build/pr362-plugin-provisioned-api31.log`.
The active API 36 full suite lacks those sample APKs.
Its seven missing-plugin failures remain in that run's result.

Executed commands:

```powershell
adb -s emulator-5556 install -r samples/plugin-sample/build/outputs/apk/debug/plugin-sample-debug.apk
adb -s emulator-5556 install -r samples/theme-sample/build/outputs/apk/debug/theme-sample-debug.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.plugins.ipc.PluginEventsInstrumentedTest,io.github.abdurazaaqmohammed.plugins.ipc.PluginHooksInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-plugin-provisioned-api31.log 2>&1'
$classes = (Get-Content -Raw build/pr362-locale-cascade-classes.txt).Trim()
adb -s emulator-5556 shell "am instrument -w -r -e timeout_msec 240000 -e class $classes io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-broad-api31.log 2>&1"
adb -s emulator-5556 pull /sdcard/pr362-translation-broad-api31.log build/pr362-translation-broad-api31.log
python "$env:TEMP/opencode/pr362-review/parse-instrumentation.py" build/pr362-translation-broad-api31.log build/pr362-translation-broad-api31-result
adb -s emulator-5556 shell "am instrument -w -r -e timeout_msec 240000 -e class $classes io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-broad-api36-latest.log 2>&1"
adb -s emulator-5556 pull /sdcard/pr362-translation-broad-api36-latest.log build/pr362-translation-broad-api36-latest.log
python "$env:TEMP/opencode/pr362-review/parse-instrumentation.py" build/pr362-translation-broad-api36-latest.log build/pr362-translation-broad-api36-latest-result
```

The selector file contains the eighteen classes named by the replay log.
The spare emulator used API 31 first and API 36 later.
Design review: retain behavioral assertions and provision the existing sample dependencies.

## Playback controls and longer ordered replay

The API 36 full suite failed while the media fixture waited for hidden playback controls.
The player hides video controls after five seconds of inactivity.
The fixture now taps the visible video area before waiting for those controls.
The settings chain deliberately waits for inactivity to exercise this interaction.
The repair retains font, theme, persistence, recreation, and actual Back assertions.
The API 36 media class passed three tests in 43.626 seconds.
The media and reader picker group then passed four tests in 85.281 seconds.
The parser confirmed complete records without failures or skips for both runs.
Both instrumentation shell commands and parser commands returned zero.
Logs: `build/pr362-media-controls-api36.log` and `build/pr362-media-reader-api36.log`.

The test APK build and host gates returned zero.
All forty-four architecture, design, and line-count tests passed.
Log: `build/pr362-media-controls-build.log`.
The UI audit reported zero violations.
The STE100 and diff checks returned zero.
Design review: use the existing UI Automator dependency and preserve production behavior.

The longer API 36 replay completed 211 methods in 1,773.803 seconds.
It recorded 206 passes, one failure, and four assumption skips.
The parser returned one and confirmed complete protocol records.
The AAPT2 consent download did not invoke its callback within the existing limit.
The later AAPT2 integration tests, settings tests, and Open With test passed.
This result does not resolve the earlier full-run failures.
Log: `build/pr362-first211-final.log`.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-media-controls-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.player.media.MediaPlayerDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-media-reader-api36.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/player/media/MediaPlayerDialogsInstrumentedTest.java
```

## Completed API 36 run and merged replay

PR #401 merged at `570c383a3` after CI run `53200654806` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr401-post-merge-compliance.log`.
The API 36 full run completed 1,207 methods in 12,509.755 seconds.
It recorded 1,184 passes, thirteen failures, and ten assumption skips.
The parser confirmed complete records and returned one.
The run used the PR #397 source before the native flush, translation setup, and media fixture repairs.
Log: `build/pr362-api36-merged-full-final.log`.

| Failed concern | Count | Later evidence |
| --- | ---: | --- |
| AAPT2 link | 1 | Later integration replays passed; the original exit-one cause remains unresolved |
| Black settings body | 1 | Screenshot shows gray; the longer replay and latest selected replay passed |
| Open With Back | 1 | The longer replay and latest selected replay passed |
| Sample plugin absent | 7 | The provisioned latest selected replay passed |
| Translation invalid-path feedback | 1 | The repaired fifty-two-test groups passed on API 31 and API 36 |
| Hidden media controls | 1 | The repaired media class and grouped replays passed |
| Reader picker roots | 1 | Later grouped replays passed; the original shared-process failure remains unresolved |

The latest selected API 36 replay completed thirty-four methods in 241.141 seconds.
It recorded thirty-three passes, one assumption skip, and zero failures.
The parser confirmed complete records and returned zero.
Log: `build/pr362-full-failures-latest-api36.log`.
This replay covers all thirteen full-run failures through their owning classes.
Do not replace the full-run result with this selected replay.

The broader media and reader group completed seventeen methods.
Sixteen passed; PiP expansion failed in the light theme.
Log: `build/pr362-media-reader-ordered-api36.log`.
The unchanged PiP class then passed alone in 27.92 seconds.
The six-method media group later passed in 82.045 seconds.
Logs: `build/pr362-pip-alone-api36.log` and `build/pr362-pip-ordered-retry-api36.log`.
The intermittent PiP failure remains distinct from the media fixture repair.

A new API 36 full run uses the merged repairs and both sample packages.
It retains the OCR models, disposable public volume, notification permission, and Samba port reversal.
The API 37 run retains its earlier source and known locale contamination.
Neither active run establishes complete acceptance.

The new API 36 APK hashes are:

| APK | SHA-256 |
| --- | --- |
| App | `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4` |
| Test | `b2d0b55f223d3697adc965483dca3840c5e1a7f30a5547e4306398308841fd80` |

Executed full-run command:

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-api36-latest-full.log 2>&1'
```

## Boot fixture storage and original failure mapping

The new API 36 full run lost the boot fixture's `seed` file during CPIO creation.
The fixture used the application cache, which MainActivity destruction clears.
The failure does not identify the deleting caller conclusively.
The fixture now uses private file storage through the existing TemporaryFolder rule.
The rule retains automatic fixture cleanup.
The repair changes no production code or behavioral assertion.
The ordered boot feedback and round-trip group passed six tests in 20.42 seconds on API 36.
The parser confirmed complete records without failures or skips and returned zero.
Log: `build/pr362-boot-private-fixture-api36.log`.
The test APK build returned zero.
Log: `build/pr362-boot-private-fixture-build.log`.
The architecture, design, and line-count command returned zero with forty-four cached passing tests.
Log: `build/pr362-boot-private-host.log`.
The UI audit reported zero violations.
Design review: reuse private storage and the existing fixture lifecycle without adding dependencies.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.boot.BootInspectFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.boot.MagiskBootRoundTripInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-boot-private-fixture-api36.log 2>&1'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain --no-problems-report
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/boot/MagiskBootRoundTripInstrumentedTest.java
```

The original 134 failing methods map to current tests in the completed API 36 run.
That run passed 127 mapped tests and failed seven missing-plugin tests.
Five mappings use the updated test contracts from `ed37a6078`.
Those contracts cover progress ownership, password validation, pane selection, and recording-panel theme roles.
These mappings do not establish identical assertions or equivalent environments.
The provisioned selected replay later passed all seven plugin tests.
Keep those passes separate from the complete run's missing-plugin failures.
Mapping: `build/pr362-original-failures-api36-mapping.json`.


## Completed API 37 run and settings diagnostics

PR #403 merged the private boot fixture repair at `1ddbe92da` after CI run `53204944648` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr403-post-merge-compliance.log`.
The active API 36 full run predates this fixture repair.

The earlier API 37 full run completed all 1,207 protocol records.
It recorded 883 passes, 312 failures, and twelve assumption skips.
The parser confirmed complete records and returned one.
The run used source `9691280c8` before the locale repair and later grouped repairs.
It retained Ukrainian application locales after the language-pack fixture.
It also lacked staged OCR models and reliable DNS.
These conditions prevent complete application acceptance.
The terminal failure summary truncates, but every method has a complete protocol record.
Log: `build/pr362-api37-updated-full-final.log`.
Report: `build/pr362-api37-updated-full-final-result.json`.

The repeated API 36 Black settings failure still requires a confirmed cause.
The screenshot shows a gray body with black toolbar and navigation surfaces.
The diagnostic selected replay completed 211 methods in 1,778.057 seconds.
It recorded 207 passes, four assumption skips, and zero failures.
The parser confirmed complete records and returned zero.
Its method order matches the first 211 methods in the active full run exactly.
Log: `build/pr362-settings-diag-first211-final.log`.

The settings class passed four tests at 1080 by 2400 pixels in 68.4 seconds.
It also passed four tests with system night mode disabled in 73.172 seconds.
Eight separate rendered-chrome repetitions each passed their single method.
The eighth repetition took 20.279 seconds.
Logs: `build/pr362-settings-diag-tall.log`, `build/pr362-settings-diag-day.log`, and `build/pr362-settings-repeat-1.log` through `-8.log`.
These selected passes do not resolve the repeated full-run failure.
A separate full-discovery diagnostic run now records view contexts, surface colors, and backgrounds.
No production theme change follows from the current evidence.


The API 37 settings probe returned `Process crashed` before reporting any test start after a cold boot.
The startup log records an application startup ANR and a System UI ANR.
The emulator also repeatedly restarted NFC and UWB system services.
No test result establishes a settings defect from this probe.
Logs: `build/pr362-settings-api37-coldboot.log` and `build/pr362-api37-coldboot-logcat.txt`.
The spare API 37 emulator is now closed.


The full-discovery diagnostic run passed all four settings methods on the spare API 36 emulator.
Its captured Black body pixel is `#000000`, matching the resolved surface and window background.
Both API 36 devices use the same app APK hash recorded above.
Logs: `build/pr362-settings-full-surfaces.log` and `build/pr362-settings-diag-full-live.log`.
Image: `build/pr362-settings-full-images/myapp_black.png`.
The same diagnostic run failed the stale-root-preference status assertion later.
That failure remains separate from the settings rendering investigation.
The main API 36 full run still retains its repeated gray-body failure.

The diagnostic change preserves every assertion and adds view details to the Black pixel failure.
The architecture, design, and line-count command returned zero with forty-four cached passing tests.
Log: `build/pr362-settings-diagnostics-host.log`.
The UI audit returned zero with zero violations across one Java file.
The STE100 check and `git diff --check` returned zero.
Design review: reuse the existing screenshot test and theme resolution without adding production behavior or dependencies.

Executed checks:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --console=plain --no-problems-report
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/MainSettingsThemeInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_REPAIR_RESULTS.md docs/PR_362_FOLLOW_UP_FIXES.md
git diff --check
```


## Runtime fixture independence

PR #404 merged the settings diagnostics at `cc710697f` after CI run `53217611306` passed.
The post-merge compliance command returned zero with six passing tests.
Log: `build/pr404-post-merge-compliance.log`.
The spare full-discovery run stopped deliberately after collecting settings diagnostics.
Its preserved snapshot contains 345 complete methods: 339 passes, two failures, and four assumption skips.
The parser returned one because the run lacks terminal completion.
Log: `build/pr362-settings-diag-stopped.log`.
Keep this partial run separate from complete suite evidence.

The spare run exposed an obsolete MuPDF assertion about the independent DjVu pack.
The MuPDF test now checks its own installation, PDF text extraction, and outline result.
It no longer requires an unrelated DjVu installation.
The repaired method passed on API 36 in 12.309 seconds.
Log: `build/pr362-mupdf-fixture-api36.log`.

The stale-root-preference fixture previously treated an unknown root probe as confirmed unavailability.
A timeout or launch exception leaves the root cache unknown by design.
The fixture now configures `/system/bin/false` and confirms a completed negative probe through PrivilegeManager.
It restores the previous command preference and clears the root cache afterward.
It waits for the unavailable status before checking that status.
The existing preference, enabled-switch, expanded-group, and rollback assertions remain.
All five privilege-channel methods passed in 27.767 seconds.
Log: `build/pr362-privilege-fixture-api36.log`.

The ordered settings, privilege-channel, and MuPDF group passed all ten methods in 108.085 seconds.
The parser confirmed complete records without failures or skips and returned zero.
Log: `build/pr362-runtime-fixtures-ordered-api36.log`.
The test APK and host gate command returned zero with forty-four cached passing tests.
Log: `build/pr362-runtime-fixtures-build.log`.
The UI audit returned zero with zero violations across two Java files.
Design review: use public privilege APIs and independent pack contracts without adding dependencies or production behavior.
The main full run retains its original APK and failure evidence.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.reader.MupdfPackDeviceTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-mupdf-fixture-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.files.PrivilegeChannelsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-privilege-fixture-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.files.MainSettingsThemeInstrumentedTest,io.github.abdurazaaqmohammed.feature.files.PrivilegeChannelsInstrumentedTest,io.github.abdurazaaqmohammed.feature.reader.MupdfPackDeviceTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-runtime-fixtures-ordered-api36.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/PrivilegeChannelsInstrumentedTest.java app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/reader/MupdfPackDeviceTest.java
```


## APK metadata fixture storage

PR #405 merged at `b73b6b87b` after CI run `53219769461` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr405-post-merge-compliance.log`.

The later API 36 full run lost the metadata fixture directory before writing `corrupt.apk`.
The failure reports `ENOENT` beneath the application cache.
The test now stores its fixture directory under private files and retains its existing cleanup.
The change preserves callback, invalid-file, replacement, and cache-result assertions.
All five metadata methods passed on API 24 in 8.258 seconds.
The parser confirmed complete records without failures or skips and returned zero.
Log: `build/pr362-metadata-private-api24.log`.
The test APK and host gate command returned zero with forty-four cached passing tests.
Log: `build/pr362-metadata-private-build.log`.
The UI audit returned zero with zero violations across one Java file.
Design review: reuse private storage and the existing fixture lifecycle without adding production behavior or dependencies.
Both active full runs retain their original APKs and failure evidence.
The later ordered API 36 replays verify all five metadata methods three times.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5554 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.ApkMetadataTimingTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-metadata-private-api24.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/apk/ApkMetadataTimingTest.java
```


## Input fixture state and recovered runner evidence

PR #406 merged at `f6cd2f4c9` after CI run `53222371161` passed.
Its post-merge compliance command returned zero with six passing tests.
Log: `build/pr406-post-merge-compliance.log`.

The main API 36 runner finished at source `570c383a3` with fourteen failures across 1,207 tests.
The protocol capture contains only 1,050 complete methods and lacks terminal completion.
Runner logs from the same process recover 1,184 passes, fourteen failures, and nine assumption skips.
The recovered method set has no missing methods, unexpected methods, or conflicting results.
This recovery does not establish complete protocol evidence or a passing suite.
Reports: `build/pr362-main-recovered-result.json` and `build/pr362-main-final-runner.log`.

The settings failure reproduces on the same API 36 emulator during a focused replay.
The pager RecyclerView holds keyboard focus outside touch mode.
Every ancestor resolves a black surface, but the software and captured body pixels equal `#1f1f1f`.
Touch mode removes the keyboard focus highlight and restores the black body pixel to `#000000`.
The unchanged assertion passed in 18.531 seconds after that mode change.
Logs: `build/pr362-focus-diagnostic.log`, `build/pr362-focus-surfaces.log`, and `build/pr362-touch-ab.log`.
The screenshot fixture now sets touch mode, waits for rendering, and restores the previous mode afterward.
The change removes the completed ancestor diagnostics and preserves all pixel and contrast assertions.

The Open With fixture now waits for popup detachment and restored dialog focus before sending Back.
It retains the original default-preference and Back-dismissal assertions.
The repeated passes support the bounded wait without establishing the exact cause of every earlier Back failure.
Three ordered API 36 replays each passed all ten settings, Open With, and metadata methods.
Their durations were 98.505, 94.934, and 93.982 seconds.
Each parser returned zero with complete records, ten passes, zero failures, and zero skips.
Logs: `build/pr362-focus-group-1.log`, `build/pr362-focus-group-2.log`, and `build/pr362-focus-group-3.log`.
The build and host gate returned zero with forty-four cached passing tests.
Log: `build/pr362-focus-fixtures-build.log`.
The UI audit returned zero with zero violations across two Java files.
Design review: reuse public input APIs and existing fixtures without adding production behavior or dependencies.
The full-run failures remain separate from these selected passes.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
1..3 | ForEach-Object { adb -s emulator-5558 shell "am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.files.MainSettingsThemeInstrumentedTest,io.github.abdurazaaqmohammed.feature.files.OpenWithAppsListInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.ApkMetadataTimingTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-focus-group-$_.log 2>&1" }
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/MainSettingsThemeInstrumentedTest.java app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/OpenWithAppsListInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_REPAIR_RESULTS.md docs/PR_362_FOLLOW_UP_FIXES.md
git diff --check
```


## Merged input fixtures and remaining-class replay

PR #407 merged at `95698b449` after CI run `53229625633` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr407-post-merge-compliance.log`.

The remaining-class replay completed 35 methods in 802.424 seconds.
It passed 34 methods and skipped SMB because the command omitted its fixture argument.
The parser returned zero with complete records and no failures.
The replay passed OCR capture, translation keyboard behavior, reader folder selection, native writeback, image controls, and web feedback.
The selected passes do not replace the earlier full-run failures.
Log: `build/pr362-main-remaining-replay.log`.

The ordered network and OCR replay passed all twenty methods in 200.215 seconds.
Its command includes `networkSmbPort 1446` and the classes immediately before the earlier OCR failure.
The parser returned zero with complete records, no failures, and no skips.
The replay verifies real SMB file operations, FTP, WebDAV, mDNS discovery, and repeated screen capture.
Log: `build/pr362-ordered-ocr-network.log`.

Executed commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain --no-problems-report
adb -s emulator-5558 reverse tcp:1446 tcp:1446
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrCaptureTest,io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReWritebackInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.image.ImageViewerComicModeInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewDialogsInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.utils.NetworkRegressionTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-main-remaining-replay.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 -e class io.github.abdurazaaqmohammed.utils.NetworkRegressionTest,io.github.abdurazaaqmohammed.feature.system.ToolShortcutFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.ToolShortcutsFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.ToolsHubDialogInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.appops.AppOpsLayoutF6InstrumentedTest,io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrCaptureTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-ordered-ocr-network.log 2>&1'
```

The latest full API 36 run uses source `95698b449` on `emulator-5558`.
The device uses 4 KiB pages, a 1080 by 2400 display, and density 420.
Both sample packages, the disposable public volume, and pinned OCR models exist before the run.
Wi-Fi resolves GitHub, the virtual keyboard setting equals one, and the Samba reverse maps port 1446.
Identity: `build/pr362-merged407-full-identity.json`.
The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `ff1b212db0ab72fbe5f505d5d29dad403c10ad2e53e25e92e6177adf2fce6f40`.
The full run remains active and does not yet establish acceptance.

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged407-full.log 2>&1'
```

The full host command returned zero with 4,326 tests, zero failures, zero errors, and twelve skips.
The XML reports contain 574 test classes.
Log: `build/pr362-merged407-host-full.log`.

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --console=plain --no-problems-report
```


## Complete second API 36 run and Logcat fixture isolation

The second API 36 full run completed 1,207 methods in 10,623.488 seconds.
Its complete protocol records contain 1,190 passes, five failures, and twelve assumption skips.
The parser returned one because five tests failed.
The process did not crash.
Log: `build/pr362-api36-repaired-full-final.log`.
Report: `build/pr362-api36-repaired-full-final-result.json`.
Its test APK predates the metadata and input fixture repairs from PRs #406 and #407.
Its remaining failures concern OCR startup, translation keyboard visibility, and native-library network access.
Preserve those failures separately from later replays.

The latest full run uses `95698b449` and remains active.
It passed metadata, Open With, all settings methods, OCR capture, and translation keyboard behavior.
It exposed three Logcat dialog failures.
Two targeted taps reached the system notification shade instead of the application window.
System logs show notification overlays during the rejected taps.
The screenshot also shows three existing crash entries before the test seeds its own crash.
Log: `build/pr362-logcat-dialog-failure-system.log`.
Image: `build/pr362-logcat-failed-images/light-default.png`.

The Logcat dialog fixture now disables automatic crash collection through existing preferences before starting its owned capture.
It clears the isolated process crash list before launch.
It restores the saved preferences and reapplies the detector configuration after cleanup.
The test retains real input injection, exact checkbox values, seeded crash dialogs, clipboard contents, and cancellation assertions.
The class passed all four methods on API 31 in 144.891 seconds.
The ordered dialog and page group passed all six methods on API 31 in 175.308 seconds.
The same ordered group passed all six methods on API 36 in 149.807 seconds.
Each parser returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-logcat-isolation-api31.log`, `build/pr362-logcat-ordered-api31.log`, and `build/pr362-logcat-ordered-api36.log`.
The build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-logcat-isolation-build.log`.
The UI audit returned zero with zero violations across one Java file.
Design review: reuse public capture preferences and existing cleanup without changing production behavior or dependencies.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/lite/debug/app-lite-debug.apk
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell appops set io.github.abdurazaaqmohammed.MPManager.editorregression MANAGE_EXTERNAL_STORAGE allow
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-isolation-api31.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.LogcatPageInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-ordered-api31.log 2>&1'
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.LogcatPageInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-ordered-api36.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/system/LogcatDialogsInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```


## Keyboard prerequisite and OCR provisioning

PR #409 merged at `d3bd7bbcf` after CI run `53240778313` passed.
The post-merge compliance command returned zero with six passing tests.
Log: `build/pr409-post-merge-compliance.log`.

The later nine-method replay passed seven methods and failed OCR startup and translation keyboard checks.
The parser returned one with complete records and no process crash.
Log: `build/pr362-five-failures-replay.log`.
The OCR diagnostic showed the optional-runtime download page instead of the capture controls.
The model files existed, but the runtime pack did not.
The source no longer contains the temporary diagnostic change.
Log: `build/pr362-ocr-diagnostic.log`.

The existing inference fixture installed the staged OCR pack through PackManager.
The subsequent runtime, capture, and keyboard group passed all three methods in 95.682 seconds.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-ocr-ime-provisioned.log`.

The keyboard fixture now saves the virtual-keyboard setting and enables it before the test.
Its cleanup restores the original setting, including an absent setting.
The test preserves all real keyboard, visible-control, recreation, and draft assertions.
The repaired method passed on API 31 in 26.021 seconds.
It passed again on API 36 in 27.931 seconds.
Both parsers returned zero with one pass, complete records, no failures, and no skips.
The API 31 setting remained one; the API 36 setting returned to zero.
Logs: `build/pr362-ime-api31.log` and `build/pr362-ime-api36-repeat.log`.
The build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-translation-ime-build.log`.
The UI audit returned zero with zero violations across one Java file.
Design review: use the existing UiDevice shell API and restore the fixture setting without changing production behavior.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 push build/pr362-ocr-models/ocr-test-pack.apk /data/local/tmp/pr362-ocr-test-pack.apk
adb -s emulator-5556 shell run-as io.github.abdurazaaqmohammed.MPManager.editorregression cp /data/local/tmp/pr362-ocr-test-pack.apk files/ocr-test-pack.apk
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrRegressionTest#runtimeLoadsFromDownloadedApkAndReadsLightAndDarkTextOffline,io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrCaptureTest,io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-ocr-ime-provisioned.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-ime-api31.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-ime-api36-repeat.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/translation/TranslationExportImeInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```


## Merged keyboard fixture and latest full-run identity

PR #410 merged at `e3aaf402a` after CI run `53241987866` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr410-post-merge-compliance.log`.
The latest full run uses PR #410 source `35d6103fc` on API 36 with 4 KiB pages.
The run includes the merged Logcat and keyboard fixture repairs.

Its source matches merged production and test code at `e3aaf402a`.
Identity: `build/pr362-candidate410-full-identity.json`.
The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `c543824336261a4f3fadc7d19ad61c9fa7e8152d9929a8d148a5ca49d80e3331`.
The OCR runtime and pinned models exist before the run.

The device resolves GitHub and retains both sample packages and the disposable public volume.
The keyboard setting starts at zero; the fixture enables and restores it during its test.
The full run remains active and does not establish complete acceptance.

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-candidate410-full.log 2>&1'
```


## Android system crash during the latest full run

The first PR #410 full run stopped when Android system_server aborted after a heap suspension timeout.
The native crash report names HeapTaskDaemon and android.bg within system_server.
The instrumentation output reports a system crash.
The parser returned one with 260 completed methods: 256 passes and four assumption skips.
The run recorded no completed test failures and lacks complete suite evidence.

The wrapper returned one because its immediate final pull encountered a temporary storage error during Android recovery.
A later pull preserved the raw protocol output.
Logs: `build/pr362-candidate410-system-aborted.log` and `build/pr362-candidate410-system-crash.log`.
Report: `build/pr362-candidate410-system-aborted-result.json`.
The recovered emulator retains the OCR pack, models, and disposable public volume.

A separate retry uses the same APKs after network verification.
Identity: `build/pr362-merged410-retry-identity.json`.

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged410-retry-full.log 2>&1'
```


## DocumentsUI startup readiness

The API 36 run at `95698b449` completed 1,207 methods with complete protocol records.
It recorded 1,192 passes, five failures, and ten assumption skips.
The parser returned one because five methods failed.
Log: `build/pr362-merged407-collected-final.log`.
Three Logcat failures predate PR #409; the reader picker and text comparison setup also failed.

The latest full run remains separate.

The reader picker waited fifteen seconds for storage roots.
Android displayed DocumentsUI after 20.608 seconds during the repeated full-run failure.
The installed production provider repeatedly timed out during publication.
The test does not modify that package.
The fixture now allows forty-five seconds for the storage-roots control.

All folder selection, library rescan, and persisted-tree assertions remain.
Log: `build/pr362-reader-repeat-system.log`.

Two API 31 attempts encountered a System UI ANR before reaching the picker.
Their reports retain that environment failure.
After System UI recovered, the picker passed in 64.837 seconds.
Log: `build/pr362-reader-startup-api31-healthy.log`.
The ordered API 36 library and picker group passed both tests in 63.863 seconds.

Log: `build/pr362-reader-startup-api36.log`.
Both successful parsers returned zero with complete records, no failures, and no skips.
The test APK and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-reader-startup-build.log`.
The UI audit returned zero with zero violations across one Java file.

Design review: extend the existing bounded readiness wait without changing production behavior or dependencies.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-reader-startup-api31-healthy.log 2>&1'
adb -s emulator-5558 install -r build/pr362-reader-startup-test.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-reader-startup-api36.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/reader/library/ReaderLibrarySafPickerInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## Comparison source fixture isolation

PR #411 merged at `0fde83e8c` after CI run `53254570350` passed.
The post-merge compliance command returned zero with six passing tests.
Log: `build/pr411-post-merge-compliance.log`.
The diagnostic comparison replay completed five methods: four passed and one setup failed.
Both input files no longer existed; the adapter and diff contained no rows.

Log: `build/pr362-comparison-state.log`.
Protocol: `build/pr362-comparison-diagnostic.log`.
MainActivity destruction clears the shared cache, where the fixture stored those input files.
The fixture now stores its four input files in private files and retains explicit cleanup.
The repair changes test code only and preserves all behavior assertions.

The first repaired class replay passed all five methods in 47.381 seconds.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-comparison-private-first.log`.
The test APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-comparison-private-build.log`.

Design review: reuse private fixture storage without changing production behavior, dependencies, or public APIs.
The current full run predates this repair and remains separate.

Executed commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.utils.TextComparisonRegressionTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-comparison-private-first.log 2>&1'
```

The ordered comparison and feedback replay passed all seven methods.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-comparison-private-ordered.log`.

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.utils.TextComparisonRegressionTest,io.github.abdurazaaqmohammed.ui.viewer.compare.CompareTextFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-comparison-private-ordered.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/utils/TextComparisonRegressionTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

The UI audit returned one with two existing raw-popup-menu findings at lines 80 and 325.
This repair changes only four storage calls and adds no menu construction.
The STE100 check and whitespace check returned zero.

## Theme editor immediate lookup

The latest API 36 full run failed the blank-name Save dialog assertion.
The separate unchanged class replay passed all three methods in 37.301 seconds.
Log: `build/pr362-theme-body-replay.log`.
The immediate lookup used a one-millisecond deadline before its first inspection.
A clock tick or scheduling delay could skip every inspection and return null.

The lookup now inspects windows at least once before checking its deadline.
It retains the same owner, title, visibility, layout, and dismissal checks.
The repair changes test code only and preserves the blank-name validation assertion.
The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-theme-poll-build.log`.

The UI audit returned zero with zero violations across one Java file.
Design review: repair the existing lookup without adding dependencies, public APIs, or production behavior.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/common/theme/ThemeEditorBodyInstrumentedTest.java
```

The ordered color editor, editor body, and dialog group passed all nine methods in 157.446 seconds.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-theme-poll-ordered.log`.

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.common.theme.ThemeColorEditorInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorBodyInstrumentedTest,io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-theme-poll-ordered.log 2>&1'
```

The repaired editor body class passed all three methods again in 39.936 seconds.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-theme-poll-repeat.log`.
The STE100 check and whitespace check returned zero.
The current full run predates this repair and remains separate.

```powershell
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorBodyInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-theme-poll-repeat.log 2>&1'
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

PR #412 merged at `2e401aed0` after CI run `53255649552` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr412-post-merge-compliance.log`.

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
```

## Merged lookup repair and updated full-run identity

PR #413 merged at `5bfc15371` after CI run `53256510240` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr413-post-merge-compliance.log`.

The updated full run uses source `cc53f713e118e1eca5f92ddb636f5271598cc880` on API 36 with 4 KiB pages.
Its production and test code matches merge `5bfc15371`.
The run includes the reader wait, private comparison fixtures, and immediate theme lookup repairs.
Identity: `build/pr362-candidate413-full-identity.json`.

The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `5886b0be6d13878c37bd4c1f72691bed4c1fd06335c355577f3fcaa7421e1335`.
The emulator uses a 1080x2400 screen and density 420.
Both sample packages, pinned OCR models, and disposable public volume `6BBC-1522` exist before the run.
The device resolves GitHub and retains the Samba reverse on port 1446.

The prerequisite replay passed OCR recognition, capture, and keyboard export in 109.301 seconds.
Its parser returned zero with three complete passing methods and no skips.
Log: `build/pr362-candidate413-prerequisites.log`.
The earlier PR #410 full run continues separately with its original APKs.
Neither active run establishes complete acceptance.

Executed commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrRegressionTest#runtimeLoadsFromDownloadedApkAndReadsLightAndDarkTextOffline,io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrCaptureTest,io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-candidate413-prerequisites.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-candidate413-full.log 2>&1'
```

## LAN destruction observation

The updated API 36 full run failed the receiver-close assertion after activity destruction.
Android sets Activity.mDestroyed before it calls onDestroy.
The test could observe that flag before onDestroy published the receiver shutdown future.
The test now checks destruction through its existing main-thread polling helper.
The main-thread check completes after the active lifecycle callback returns.
The repair retains the dropped callback, real socket, terminal shutdown, and port-release assertions.

The repaired class passed nine API 31 methods in 44.613 seconds.
The ordered activity and shutdown group passed twelve API 31 methods in 55.436 seconds.
Both parsers returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-lan-destroy-api31.log` and `build/pr362-lan-destroy-ordered-api31.log`.
The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-lan-destroy-build.log`.

The UI audit returned zero with zero violations across one Java file.
Design review: reuse the main-thread observer without changing production behavior, dependencies, or public APIs.
Both active full runs predate this repair and remain separate.
The earlier full run also timed out during DjVu engine startup.
Its protocol capture stopped updating after 974 completed methods, while TestRunner continued through later classes.
The incomplete capture does not establish complete suite evidence.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.lan.LanTransferActivityInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-lan-destroy-api31.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.lan.LanTransferActivityInstrumentedTest,io.github.abdurazaaqmohammed.feature.lan.LanTransferShutdownInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-lan-destroy-ordered-api31.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/lan/LanTransferActivityInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## LAN port-release observation

PR #414 merged at `e80732357` after CI run `53263741618` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr414-post-merge-compliance.log`.
Two API 36 ordered replays each passed eleven methods and failed one immediate port rebind.
Both receiver-close assertions passed after the main-thread destruction repair.
Logs: `build/pr362-lan-destroy-ordered-api36.log` and `build/pr362-lan-ordered-api36-repeat.log`.

A diagnostic retained the original failure and measured subsequent rebind availability.
Two failures became bindable after zero and twelve milliseconds.
Logs: `build/pr362-lan-port-delay-state-2.log` and `build/pr362-lan-port-delay-state-4.log`.
The port check now retries BindException for at most five seconds.
It retains the same socket bind and port assertion.
It still fails when the port remains unavailable at the deadline.

Three ordered API 36 activity and shutdown replays each passed twelve methods.
The runs took 52.473, 53.448, and 52.584 seconds.
All three parsers returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-lan-port-wait-1.log` through `build/pr362-lan-port-wait-3.log`.
The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-lan-port-wait-build.log`.

The UI audit returned zero with zero violations across one Java file.
Design review: extend the existing bounded observation without changing production behavior, dependencies, or public APIs.
The active full run predates both LAN observation repairs.
Its translation feedback case also failed; the separate unchanged class replay passed three methods in 21.789 seconds.
Log: `build/pr362-translation-feedback-replay.log`.
These focused passes do not replace the full-run failures.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
```

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.lan.LanTransferActivityInstrumentedTest,io.github.abdurazaaqmohammed.feature.lan.LanTransferShutdownInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-lan-port-wait-1.log 2>&1'
```

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.lan.LanTransferActivityInstrumentedTest,io.github.abdurazaaqmohammed.feature.lan.LanTransferShutdownInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-lan-port-wait-2.log 2>&1'
```

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.lan.LanTransferActivityInstrumentedTest,io.github.abdurazaaqmohammed.feature.lan.LanTransferShutdownInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-lan-port-wait-3.log 2>&1'
```

```powershell
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-feedback-replay.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/lan/LanTransferActivityInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## Translation feedback queue readiness

PR #415 merged at `1fbad1dcd` after CI run `53267635009` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr415-post-merge-compliance.log`.
The active full run failed the invalid-path feedback assertion after observing the resource-loading message.
The unchanged class replay passed three methods; its ordered predecessor group passed nine methods.
Six additional predecessor groups each passed five methods.

A controlled diagnostic placed three feedback messages before the invalid-path action.
The invalid-path message appeared after 7.895 seconds, beyond the original four-second wait.
Log: `build/pr362-translation-queue-state.log`.
The diagnostic establishes a queue-delay mechanism; it does not prove the original failure's cause.
The fixture now allows twelve seconds for the same feedback assertion.
The final repair removes the diagnostic messages and logging.

The repaired API 36 class passed three methods in 23.189 seconds.
The ordered predecessor group passed nine methods in 84.889 seconds.
Both parsers returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-translation-wait-class.log` and `build/pr362-translation-wait-ordered.log`.
The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-translation-queue-wait-build.log`.

The UI audit returned zero with zero violations across one Java file.
Design review: extend the bounded observer without changing production behavior, dependencies, or public APIs.
The active full run predates this repair and both LAN observation repairs.
Complete device acceptance remains open.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-wait-class.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.re.apk.SignWrapperDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignWrapperFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.SignatureInfoDialogsInstrumentedTest,io.github.abdurazaaqmohammed.re.apk.TranslationExportFeedbackInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-translation-wait-ordered.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/re/apk/TranslationExportFeedbackInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## Full-run capture recovery and current merged source

The PR #410 retry reached the TestRunner summary: 1,207 methods and sixteen failures.
Its protocol capture contains 974 completed methods: 965 passes, two failures, and seven assumption skips.
The protocol parser returned one because the capture lacks terminal completion.
The same-process TestRunner records recover 1,207 outcomes: 1,181 passes, sixteen failures, and ten assumption skips.
These recovered records do not establish a complete protocol run.

The runner reported a dead UI automation connection during final disconnection.
Later failed methods also reported missing accessibility roots and screenshot errors.
The Samba case reported connection refusal after its device reverse disappeared.
These observations limit failure attribution and do not excuse the recorded failures.
The run predates the reader, comparison, theme lookup, LAN observer, and translation wait repairs.

Protocol: `build/pr362-merged410-retry-collected.log`.
Protocol report: `build/pr362-merged410-retry-collected-result.json`.
Recovered report: `build/pr362-merged410-retry-recovered-result.json`.
Combined records: `build/pr362-merged410-retry-combined-runner.log`.
Terminal records: `build/pr362-merged410-retry-terminal-runner.log`.

The separate DjVu replay passed one method on API 31 in 24.141 seconds.
The API 36 DjVu replay passed one method in 24.573 seconds.
The API 36 selection, library, and folder-picker group passed three methods in 80.928 seconds.
Each parser returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-djvu-replay-api31.log`, `build/pr362-djvu-replay-api36.log`, and `build/pr362-reader-recovered-replay.log`.
These focused passes remain separate from the recovered failures.

PR #416 merged at `70c2c8244` after CI run `53269817863` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr416-post-merge-compliance.log`.
The current full run uses merged source `70c2c8244e98ea20f780bb20a687ae5ad4133045`.
It includes both LAN observation repairs and the translation feedback wait.
Identity: `build/pr362-merged416-full-identity.json`.

The API 36 emulator uses x86_64, 4 KiB pages, a 1080x2400 screen, and density 420.
The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `1bf116d71edee4a5c4fb7923d2a7a7cf005924aa90deebd13bdda1bdd7b2e44a`.
The sample packages, pinned OCR models, and disposable volume `788C-1BF6` exist before the run.
The device resolves GitHub and retains the Samba reverse on port 1446.

The prerequisite group passed OCR recognition, capture, and keyboard export in 91.302 seconds.
Its parser returned zero with three complete passes and no skips.
Log: `build/pr362-merged416-prerequisites.log`.
The PR #413 full run continues separately on its original APKs.
Both active runs remain incomplete and do not establish complete application acceptance.

Executed commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.book.UnifiedDjvuInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-djvu-replay-api31.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.book.UnifiedDjvuInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-djvu-replay-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.ui.reader.book.UnifiedSelectionQuoteInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibraryInstrumentedTest,io.github.abdurazaaqmohammed.ui.reader.library.ReaderLibrarySafPickerInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-reader-recovered-replay.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrRegressionTest#runtimeLoadsFromDownloadedApkAndReadsLightAndDarkTextOffline,io.github.abdurazaaqmohammed.feature.system.ocr.ScreenOcrCaptureTest,io.github.abdurazaaqmohammed.feature.translation.TranslationExportImeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged416-prerequisites.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged416-full.log 2>&1'
```

## Logcat synthetic row isolation

The merged PR #416 full run failed while locating the synthetic row for its second popup.
Live capture can append rows and scroll the list before the synthetic row completes layout.
A controlled incoming burst reproduced an offscreen synthetic row with autoscroll enabled.
Log: `build/pr362-logcat-layout-burst.log`.
The same controlled burst passed after the fixture paused display updates.
Log: `build/pr362-logcat-paused-burst.log`.

The fixture now clicks Pause before installing the synthetic row.
It clicks Resume after the row-menu checks and before the filter and parked-state checks.
The repair retains popup contents, package filtering, clipboard bytes, levels, and parked-state assertions.
The final change removes all diagnostic logging and injected rows.
The controlled reproduction establishes the mechanism, not the original failure's confirmed cause.

The first API 31 diagnostic group encountered a System UI ANR covering the app.
That group recorded six failures and remains separate from healthy replay evidence.
Log: `build/pr362-logcat-row-diagnostic-api31.log`.
Window evidence: `build/pr362-logcat-api31-windows.log`.
After closing the ANR dialog, the unchanged page class passed both methods.
Log: `build/pr362-logcat-row-healthy-api31.log`.

The final repaired API 31 page class passed two methods in 42.746 seconds.
The ordered dialog and page group passed six methods in 162.864 seconds.
Both parsers returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-logcat-pause-api31.log` and `build/pr362-logcat-pause-ordered-api31.log`.
The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-logcat-pause-build.log`.

The UI audit returned zero with zero violations across one Java file.
Design review: use the existing Pause control without changing production behavior, dependencies, or public APIs.
Both active full runs predate this fixture repair and remain separate.
The PR #416 run passed all twelve LAN methods and all three translation feedback methods in suite order.
Complete device acceptance remains open.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatPageInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-pause-api31.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.LogcatPageInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-pause-ordered-api31.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/system/LogcatPageInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## Progress dialog Back-event timing

PR #418 merged at `ee310f7cc` after CI run `53279626867` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr418-post-merge-compliance.log`.
The completed PR #413 full run recorded four failures across 1,207 methods.
It recorded 1,193 passes and ten assumption skips with complete protocol records.
The parser returned one for the four failures.

Log: `build/pr362-candidate413-full-final.log`.
Report: `build/pr362-candidate413-full-final-result.json`.
Two failures predate the LAN and translation observer repairs.
The Web Preview helper timed out; its separate API 31 replay passed in 143.848 seconds.
The progress dialog failed its second-Back cancellation assertion.
These focused passes do not replace the full-run failures.

A five-run diagnostic reproduced the progress failure during its fifth class replay.
The second Back arrived 2.073 seconds after the first, outside the two-second cancellation window.
Log: `build/pr362-progress-back-state-5.log`.
The test previously inserted idle waits and a sleep between Back events.
The test now sends both events within one main-thread callback.
It retains the first-Back survival checks and the second-Back cancellation assertion.

Three repaired API 31 class replays each passed three methods.
The runs took 21.349, 26.654, and 26.574 seconds.
The repaired API 36 class passed three methods in 37.965 seconds.
All four parsers returned zero with complete records, no failures, and no skips.
Logs: `build/pr362-progress-back-fixed-1.log` through `-3.log` and `build/pr362-progress-back-fixed-api36.log`.

The APK build and host gates returned zero with forty-four cached passing tests.
Log: `build/pr362-progress-back-build.log`.
The UI audit returned zero with zero violations across one Java file.
Design review: remove test scheduling delays without changing production behavior, dependencies, or public APIs.
The active PR #416 full run predates this repair and the Logcat row repair.
Complete device acceptance remains open.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.util.io.ProgressManagerDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-progress-back-fixed-1.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.util.io.ProgressManagerDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-progress-back-fixed-2.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.util.io.ProgressManagerDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-progress-back-fixed-3.log 2>&1'
adb -s emulator-5558 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.util.io.ProgressManagerDialogInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-progress-back-fixed-api36.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/util/io/ProgressManagerDialogInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```

## Merged timing repair and latest full-run identity

PR #419 merged at `7cd2a943b` after CI run `53281697703` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr419-post-merge-compliance.log`.
The repaired API 36 Logcat dialog and page group passed six methods in 251.014 seconds.
Its parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-logcat-pause-ordered-api36.log`.

The Web Preview helper replay passed on API 36 in 186.291 seconds with an eight-minute test limit.
Its parser returned zero with one complete pass and no skips.
Log: `build/pr362-web-helper-long-api36.log`.
The earlier full-run timeout remains separate and does not establish a production defect.
The original 134 failure mappings identify 133 passes and one LAN failure in the complete PR #413 run.
Five mappings retain the previously documented changed-contract limits.

Mapping: `build/pr362-original-failures-candidate413-mapping.json`.
The PR #416 run passed that LAN case after its observer repair.
The latest full run uses merged source `7cd2a943b4737a206cc8825dc783d7de5f3aebd7` on API 36.
It includes the Logcat row and progress Back-event fixture repairs.
Identity: `build/pr362-merged419-full-identity.json`.

The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `e1dc0d58094e92da7a6763bd6db68e5152031af0ed9ff42d7656bdfd0caf39d9`.
The emulator uses x86_64, 4 KiB pages, a 1080x2400 screen, and density 420.
The device retains both sample packages, pinned OCR models, and disposable volume `6BBC-1522`.
The device resolves GitHub and reaches Samba through the port 1446 reverse.

The latest full invocation allows eight minutes per method for tests with multiple appearance configurations.
The earlier PR #416 full invocation retains its four-minute limit and original APKs.
Both active runs remain incomplete and do not establish complete application acceptance.

Executed commands:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.system.LogcatDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.system.LogcatPageInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-logcat-pause-ordered-api36.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 480000 -e class io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewDialogsInstrumentedTest#helperDialogsPreserveBehaviorAcrossThemesAndFonts io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-web-helper-long-api36.log 2>&1'
adb -s emulator-5558 shell 'am instrument -w -r -e timeout_msec 480000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged419-full.log 2>&1'
```

## AAPT2 download failure under investigation

The merged PR #419 full run failed the consent test because the ready callback remained zero after 180 seconds.
The saved log shows the download error dialog path before host destruction.
The log does not contain the dialog message or establish the download error cause.
Log: `build/pr362-merged419-aapt-failure-logcat.txt`.
The installed binary restoration allowed the later AAPT2 integration methods to pass.

The published pack metadata reports 3,281,432 bytes.
The host URL check returned HTTP 200 through the normal release redirect.
These host observations do not establish successful device provisioning.
The full run continues with its original APKs.
The separate diagnostic test assertion now includes visible dialog messages.
The diagnostic change retains the existing timeout and callback assertions.

The diagnostic APK build and host gates returned zero with forty-four cached passing tests.
The UI audit returned zero with zero violations across one Java file.
Log: `build/pr362-aapt-diagnostic-build.log`.
The API 31 consent replay passed one method in 30.151 seconds.
The ordered APK extractor and AAPT2 group passed nine methods and skipped one in 91.085 seconds.
Both parsers returned zero with complete records and no failures.
Logs: `build/pr362-aapt-error-replay-api31.log` and `build/pr362-aapt-ordered-api31.log`.
The spare emulator showed a System UI ANR during startup before the individual replay.
The captured window hierarchy still showed that system dialog after the replay completed.

System log: `build/pr362-aapt-error-replay-api31-system.log`.
These focused results do not resolve the API 36 full-run failure.
Design review: improve assertion evidence without changing production behavior, dependencies, or public APIs.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/apk/Aapt2OptimizeDialogsInstrumentedTest.java
curl.exe -I -L --max-time 40 https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/tool-packs-v1/aapt2-16k-v1.tar.xz
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest#binaryConsentCancelThenDownloadRunsReadyCallback io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-aapt-error-replay-api31.log 2>&1'
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.apk.APKExtractorDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.APKExtractorFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-aapt-ordered-api31.log 2>&1'
git diff --check
```

## Complete PR #416 run and merged PR #421 replay

PR #421 merged at `9d7bbd713` after CI run `53289845540` passed.
The post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr421-post-merge-compliance.log`.
The PR #416 full run completed 1,207 methods in 12,512.532 seconds.
It recorded 1,196 passes, one failure, and ten assumption skips without a process crash.
The parser returned one with complete protocol records.

The only failure concerns the Logcat synthetic row and predates the merged display-pause repair.
Log: `build/pr362-merged416-full-final.log`.
Report: `build/pr362-merged416-full-final.json`.
All 134 original failures map to passes in this single complete run.
Five mappings retain the documented changed-contract limits.
Mapping: `build/pr362-original-failures-merged416-mapping.json`.

The API 36 ordered AAPT2 group passed eleven methods and skipped one in 94.503 seconds.
The group includes the preceding UpdateController and APK extractor tests.
The payload feedback and repaired MuPDF group passed three methods in 45.631 seconds.
Both parsers returned zero with complete records and no failures.
Logs: `build/pr362-aapt-ordered-api36.log` and `build/pr362-mupdf-files-ordered-api36.log`.
The earlier PR #419 download failure remains unexplained.

The latest full run uses merged source `9d7bbd713b83ad1c2d0da160308bd1d1c876df84` on emulator-5556.
Identity: `build/pr362-merged421-full-identity.json`.
The app APK SHA-256 equals `9a962386a03be934ff85fc3bea708fe955a13830ba088d41a484978601212de4`.
The test APK SHA-256 equals `0f2a8e5e87687094c1400187e940691a66a462ce867f45d7cb6daa6c6d3fa092`.
The emulator uses API 36, x86_64, 4 KiB pages, 1080x2400 screen dimensions, and density 420.
The invocation allows eight minutes per method.

The device retains the pinned OCR models, sample packages, disposable volume, and Samba reverse.
The complete PR #416 run passed OCR recognition, OCR capture, and translation keyboard export on this device.
The app APK and native prerequisites remain unchanged since that run.
The separate PR #419 full run retains its original APKs and failure record.
Both active full runs remain incomplete.
Complete application acceptance remains open.

Executed commands:

```powershell
python $env:TEMP/opencode/pr362-review/parse-instrumentation.py build/pr362-merged416-full-final.log build/pr362-merged416-full-final
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.app.UpdateControllerFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.APKExtractorDialogsInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.APKExtractorFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-aapt-ordered-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.payload.PayloadDialogFeedbackInstrumentedTest,io.github.abdurazaaqmohammed.feature.reader.MupdfPackDeviceTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-mupdf-files-ordered-api36.log 2>&1'
adb -s emulator-5556 shell 'am instrument -w -r -e timeout_msec 480000 -e networkSmbPort 1446 io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-merged421-full.log 2>&1'
```

The [portable evidence bundle](evidence/pr362-completed416-evidence.zip) contains the complete protocol, reports, mapping, parser, and focused replay logs.
Its manifest records file sizes and SHA-256 hashes.
The archive integrity and every manifest hash passed verification.
The archive SHA-256 equals 27adb41f64c9888d10f855d048b43e7193c32e8e08669559e5439de32bd95dac.

## Settings capture touch-mode repair

PR #422 merged the evidence record at `ffcc32210`.
Its post-merge compliance command returned zero with six cached passing tests.
Log: `build/pr422-post-merge-compliance.log`.
The PR #421 full run reproduced the Black settings pixel failure at `#1F1F1F`.
Image: `build/pr362-merged421-settings-black.png`.
The failed full run retains its original APKs and assertions.

A controlled focused ScrollView produced the same `#1F1F1F` pixel on API 31.
The diagnostic retained the exact black-pixel assertion and failed it.
Log: `build/pr362-settings-scroll-focus.log`.
The touch-mode setter alone left that focused window in non-touch mode.
A real toolbar touch cleared focus, entered touch mode, and restored the `#000000` pixel.
The controlled touch diagnostic passed in 35.146 seconds.

Log: `build/pr362-settings-touch-proof.log`.
Details: `build/pr362-settings-touch-proof-details.log`.
This diagnostic establishes the highlight mechanism, but the original failure lacks a simultaneous view-state capture.
The earlier API 31 diagnostic failed light-toolbar contrast while a System UI ANR covered the app.
Its screenshot and system log retain that environment limit separately.
The retry after clearing the ANR passed in 31.089 seconds.

The fixture now sends a real toolbar touch before capture and requires touch mode.
The fixture retains the exact black-pixel, contrast, geometry, navigation, recreation, and persistence assertions.
The final settings class passed four methods on API 31 in 85.470 seconds.
The parser returned zero with complete records, no failures, and no skips.
Log: `build/pr362-settings-real-touch-class-api31.log`.
The final fixture contains no injected focus changes or diagnostic logging.

The APK build and host gates returned zero with forty-four cached passing tests.
The UI audit returned zero with zero violations across one Java file.
Log: `build/pr362-settings-real-touch-build.log`.
Design review: establish the existing touch baseline without changing production behavior, dependencies, or public APIs.
Both active full runs predate this fixture repair and remain separate.
Complete application acceptance remains open.

Executed commands:

```powershell
.\gradlew.bat :app:assembleLiteDebugAndroidTest :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' -PeditorRegressionBuild --console=plain --no-problems-report
adb -s emulator-5560 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5560 shell 'am instrument -w -r -e timeout_msec 240000 -e class io.github.abdurazaaqmohammed.feature.files.MainSettingsThemeInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner > /sdcard/pr362-settings-real-touch-class-api31.log 2>&1'
python tools/check-ui-system.py --files app/src/androidTest/java/io/github/abdurazaaqmohammed/feature/files/MainSettingsThemeInstrumentedTest.java
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_362_REPAIR_RESULTS.md
git diff --check
```
