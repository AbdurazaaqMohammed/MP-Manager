# PR #380 review

The review covers DEX class export, compression choices, merge compression, and Smali syntax colors.
The source head was `d58f3abcb2a392300c220d37598f79be3dc1878a`.
The review also integrated member-reference coloring from `92ba33c75`.

## Repairs

- Export the current business document snapshot without marking the source saved.
- Write exports through a data adapter with atomic replacement.
- Use shared controls for compression choices.
- Keep embedded DEX stored and enable native library extraction before compression.
- Preserve unrelated entry storage methods when the archive writer reapplies storage rules.
- Remove copied input signatures because they cannot authenticate changed APK contents.
- Add Arabic and Simplified Chinese strings.
- Extract tree helpers and reduce frozen file caps.
- Preserve submenu taps and long presses on API 24.

The syntax colors describe data tokens, as permitted by the UI standard.
The change adds no dependency.
The design review confirms shared controls, one-way editor storage access, and document history ownership.

## Executed checks

| Command | Exit | Result |
| --- | ---: | --- |
| `.\gradlew.bat test --console=plain` | 0 | Each app flavor ran 4,324 tests, with 12 skips and no failures |
| `.\gradlew.bat :app:testFullDebugUnitTest --tests '*ArchRulesTest' --tests '*DesignRulesComplianceTest' --tests '*FileLineCapsRatchetTest' --console=plain` | 0 | 44 tests passed before the final submenu repair |
| `.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain` | 0 | Both isolated APKs built |
| `python tools/check-ui-system.py --files app/src/main/java/io/github/abdurazaaqmohammed/ui/common/util/PopupMenus.java app/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexClassExportController.java app/src/main/java/io/github/abdurazaaqmohammed/ui/common/components/CompressionSelector.java` | 0 | No violations |
| `git diff --check` | 0 | No whitespace errors |

Run the device command with each serial below:

```powershell
adb -s <serial> shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexClassExportInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

`emulator-5554` runs Android 7.0, API 24.
`emulator-5556` runs Android 12, API 31.
Each device passed both tests.
The adb commands returned zero.
The tests verified saved bytes, dirty state, overwrite cancellation, confirmed overwrite, Java export, and minimization.
Initial test fixtures needed older Java APIs and first-use dialog handling.
The API 24 run exposed submenu touch forwarding before the final repair.
Local logs use the `pr380-` prefix in the Windows temporary directory.

The final gate command also included `--tests '*SmaliTokenTest'`.
It returned zero with 46 passing tests after the final submenu repair.

## Limits

The review did not execute the complete device suite.
The review did not verify the full theme, font, RTL, or recreation matrix.
The review did not install a merged third-party split APK.
The archive tests verified final ZIP methods with synthetic fixtures.
The open PR #362 repairs remain separate.
