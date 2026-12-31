# PR #364 review and verification

Date: 2026-12-30.
PR: [#364](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/364).
Original head: `d3e7abf3ce266ff3f8e9591268670831da5fe6c6`.
Base: `79c63f0616f46fb474b721a250b3a1583ed70a0c`.

The author added five commits through `8265223f84805135d467f380e4406b14321b7a64` after the initial verification.
The user approved review of that expanded scope.
The initial results below do not establish acceptance of those later commits.

## Expanded add-on scope

Cortex removal remains unavailable in Packs and downloads.
Cortex contains user files and can retain running terminals.
Add coordinated runtime ownership before enabling removal.
Require explicit confirmation that removal deletes Linux files, installed packages, and the home directory.

The expanded repairs retain the remote catalog outside disposable cache.
Catalog access migrates legacy files before installed-pack discovery.
Fresh catalog locations create their parent directory before the first write.
Pack downloads use unique transfer files and the shared HTTP downloader.
The HTTP downloader uses the existing OkHttp dependency for active-call cancellation.
The pack download path checks HTTPS before each request and redirect.
Activity destruction preserves pack and Cortex download directories.
The settings interaction uses a domain interface and a file adapter.
The settings interaction offers only DjVu and Native RE engine removal.
The Simplified Chinese language pack includes the two retained engine labels.

### Expanded verification

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.*' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests '*Pack*Test' --tests '*Cortex*Test' --tests 'io.github.abdurazaaqmohammed.util.misc.AddonsDirTest' --tests 'io.github.abdurazaaqmohammed.util.io.CancellableHttpTest' --tests 'io.github.abdurazaaqmohammed.util.io.TransferControlTest' --console=plain
$env:ANDROID_SERIAL='emulator-5556'
.\gradlew.bat :app:connectedLiteDebugAndroidTest -PeditorRegressionBuild '-Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.ui.files.SettingsExtraPacksInstrumentedTest,io.github.abdurazaaqmohammed.plugins.packs.PackCatalogMigrationInstrumentedTest,io.github.abdurazaaqmohammed.ui.main.PackDownloadCacheLifecycleInstrumentedTest,io.github.abdurazaaqmohammed.util.io.CancellableHttpInstrumentedTest' --console=plain
.\gradlew.bat :app:assembleLiteRelease --console=plain
```

Each command returned exit status 0.
The JVM reports contain 203 tests, zero failures, zero errors, and zero skips.
The device report contains 10 tests, zero failures, zero errors, and zero skips.
The release build supplies no test count.
These checks cover catalog migration, fresh catalog paths, engine removal, symlink safety, cache retention, and HTTP cancellation.
The Android cancellation test holds the server response until cancellation returns and the download worker exits.
The test also verifies cancellation classification and partial-file removal.
The JVM tests select the existing OkHttp test platform hook and restore its previous value.
The lifecycle test grants the isolated package its required storage app-op before launch.

Initial expanded checks found an adapter dependency violation and an HTTP cancellation defect.
The repairs removed the dependency and replaced blocking connection cancellation.
Initial lifecycle runs also exposed a missing storage-permission prerequisite in the test.
The final run above includes that prerequisite and retains every lifecycle assertion.

| Final expanded artifact | SHA-256 |
| --- | --- |
| Debug APK | `3a27c637283c31acf7ddfdd248e0ec16c23f16d161970d841c19daf72c298d32` |
| Test APK | `b74938e2290cae5b30b9e271c193ee71c09e346ba1ea874d84985ea5afc283b6` |
| Unsigned Lite release APK | `7830917d84c6bcbe3ceaea3f4b18b3968cbe01633aae8dc4a79e84605c2d2724` |

The local evidence root below contains these additional artifacts:

| Artifact | Contents |
| --- | --- |
| `expanded-jvm-settled.log` | Passing 203-test JVM command output |
| `expanded-jvm-reports/` | JVM XML reports |
| `expanded-device-verified.log` | Passing 10-test emulator command output |
| `expanded-device-reports/` | Emulator XML reports and logs |
| `expanded-release.log` | Passing release build output |

The UI scanner reported zero violations across four layouts and 81 Java files.
This review does not establish successful remote pack provisioning or Cortex execution after migration.
HTTPS downgrade redirects and simultaneous pack downloads have source review, but no dedicated executable transport fixture.
The cancellation test does not establish prompt cancellation during DNS resolution.
The initial editor verification below remains separate evidence.

### Final string cleanup

CI run `52738464249` found one unused default string: `packs_item_cortex`.
The repair removes that string and its translations, then regenerates the language packs.
The APK hashes above identify the builds before this resource-only cleanup.
The cleanup does not change Java or native behavior.

```powershell
python tools/build_language_packs.py
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.res.StringGovernanceTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --console=plain
```

Both commands returned exit status 0.
The test reports contain 11 tests, zero failures, zero errors, and zero skips.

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
