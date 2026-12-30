# PR #364 review and verification

Date: 2026-12-30.
PR: [#364](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/364).
Original head: `d3e7abf3ce266ff3f8e9591268670831da5fe6c6`.
Base: `79c63f0616f46fb474b721a250b3a1583ed70a0c`.

## Repairs

- Block charset changes and reload during progressive tail loading.
- Block recovery writes for incomplete documents.
- Keep wrap layout interaction blocked until the row table covers the document.
- Advance the JSON parser on unexpected closing delimiters.
- Match imports against current translations before applying updates.
- Preserve explicit empty translations with the editor-family rules.
- Restore import picker state and export dialog drafts after recreation.
- Retain export picker results until entries finish loading.
- Move translation streams and provider access behind `TranslationEntriesStore`.
- Build new dialog structure in XML with shared controls.
- Add Simplified Chinese strings and regenerate the language pack.
- Reject truncated PNG chunks during stream detection.
- Reduce frozen line caps for files that the PR shrinks.

These repairs follow the reuse and dependency rules in `AGENTS.md` section 5.
The storage adapter implements a domain interface.
The composition root supplies the adapter through `ServiceLocator`.
The dialogs use builder-context inflation, shared controls, theme roles, and app fonts.

## Device and package

| Item | Value |
| --- | --- |
| Device | `emulator-5556`, Android 12, API 31, x86_64, 4096-byte memory pages |
| App | `io.github.abdurazaaqmohammed.MPManager.editorregression` |
| Test package | `io.github.abdurazaaqmohammed.MPManager.editorregression.test` |
| Debug APK SHA-256 | `11fe896d0bb89a4d43eb1fb91452b5af15edfc5213aa70ffefd9c50b8de5f613` |
| Test APK SHA-256 | `b1e1555e3650a3e728c6f921f0c74e0c04df6295bd22e6410f5605e16a6981d7` |
| Lite release APK SHA-256 | `88bd9d6790a2bd3f5e8197529de4913c994f8f1540542b811c9733c4bea59fa2` |

The APK metadata confirmed the isolated package before installation.
The review did not replace the production package or clear its data.
The Lite release APK is unsigned.
The review did not install or launch that release APK.

## Executed checks

### Final focused JVM and device checks

```powershell
$env:ANDROID_SERIAL='emulator-5556'
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesCodecTest' --tests 'io.github.abdurazaaqmohammed.data.editor.text.TranslationEntriesStoreAdapterTest' --tests 'io.github.abdurazaaqmohammed.util.ninepatch.NinePatchChunkTest' --tests 'io.github.abdurazaaqmohammed.feature.apk.ApkInfoCacheTest' --tests 'io.github.abdurazaaqmohammed.feature.apk.ApkInfoLoaderScanTest' --tests 'io.github.abdurazaaqmohammed.privilege.internal.MpioServeProtocolTest' --tests 'io.github.abdurazaaqmohammed.re.diff.Axml*Test' --tests 'io.github.abdurazaaqmohammed.ui.editor.core.ArscResourceLanguageTest' :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.editor.text.TextProgressiveSafetyTest,io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationEntriesInstrumentedTest' --console=plain
```

Exit status: 0.
The JVM reports contain 118 tests, zero failures, zero errors, and zero skips.
The device report contains 10 tests, zero failures, zero errors, and zero skips.
The JVM checks include architecture, design, and line-cap gates.
The device checks cover recovery guards, translation concurrency, selection ranges, persistence, picker results, and dialog recreation.

### Additional device checks

```powershell
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.editor.text.TextProgressiveSafetyTest,io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationEntriesInstrumentedTest,io.github.abdurazaaqmohammed.ui.editor.TextEditorEncodingTest,io.github.abdurazaaqmohammed.ui.editor.TextEditorSyntaxRecreationTest,io.github.abdurazaaqmohammed.ui.viewer.compare.CompareAxmlRecreationInstrumentedTest,io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexJumpInstrumentedTest' --console=plain
```

Initial exit status: 1.
That run contained 20 tests, with 18 passes and two failures.
Both failures checked activity destruction before the lifecycle completed.
The repaired tests observe the exact activity through a lifecycle callback.
The final focused run above passed both repaired tests.
The 12 encoding, highlighting, and comparison tests passed in the initial run.
Subsequent production edits affected only translation export result handling.

### APK builds

```powershell
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
.\gradlew.bat :app:assembleLiteRelease --console=plain
```

Both commands returned exit status 0.
Build commands do not supply test counts.
The final release build includes the deferred export repair.

### Native smoke checks

```powershell
python tools/build-mpio.py --ndk 'C:/Users/zaqas/AppData/Local/Android/Sdk/ndk/29.0.14206865' --abi x86_64 --out-dir 'C:/Users/zaqas/AppData/Local/Temp/opencode/pr364-review/native/' --force
python 'C:/Users/zaqas/AppData/Local/Temp/opencode/pr364-review/native/native_smoke.py'
```

Both commands returned exit status 0.
The final harness passed 50 assertions, including transport and fixture assertions.
The checks covered copy bytes, scan counts, symlinks, invalid write lengths, protocol alignment, and sanitized diagnostics.
The harness used unique directories under `/data/local/tmp/pr364-*`.
Initial harness attempts failed because of fixture permissions and ADB transport assumptions.
Separate logs preserve those attempts.

### Static checks

```powershell
$files = @(git diff origin/main --name-only) + @(git ls-files --others --exclude-standard)
python tools/check-ui-system.py --files @files
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PUBLIC_APIS.md docs/PR_362_FOLLOW_UP_FIXES.md docs/PR_364_REVIEW.md
python tools/build_language_packs.py
git diff --check
```

The UI check returned exit status 0 with zero violations across four layouts and 56 Java files.
The language pack generator returned exit status 0.
The STE100 check and diff check returned exit status 0.

## Evidence and limits

Local evidence root: `C:/Users/zaqas/AppData/Local/Temp/opencode/pr364-review/`.
The local directory is not a portable evidence archive.

| Artifact | Contents |
| --- | --- |
| `settled-final-checks.log` | Final JVM and device command output |
| `app/build/test-results/testFullDebugUnitTest/TEST-*.xml` | Final JVM reports |
| `app/build/outputs/androidTest-results/connected/debug/flavors/lite/` | Final device XML, logs, and binary report |
| `device-first/` | Initial 20-test device report and logs |
| `device-final-nine/` | Earlier nine-test passing replay |
| `release-final.log` | Final Lite release build output |
| `native/native-smoke.log` | Native command results and 50 passing assertions |
| `native/native_smoke.py` | Native smoke harness |

The review did not run the complete device suite.
The review did not repeat the complete JVM suite locally.
The review did not establish the full theme, accessibility, keyboard, RTL, or window-size matrix.
Progressive recovery tests control state flags rather than holding actual provider I/O.
Wrap busy gating has source review and build evidence, but no deterministic pending-worker navigation test.
Native smoke checks do not establish FUSE, privileged fallback, hardlink-alias, or other-ABI runtime acceptance.
The review did not repeat the original Android 17 and 16 KiB device matrix.
Keep every open PR #362 backlog item open.
