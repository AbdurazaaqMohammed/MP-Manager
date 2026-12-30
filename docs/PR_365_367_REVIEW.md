# Review of PRs #365, #366, and #367

Date: 2026-12-30.
Integration: [PR #368](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/368).
Base: `7f3836985c90f9a7152fed9c5aa609e5ed79b4e4`.
Local checks used `931b78ce8b7dc066ac42c55c0d90a770abf75248`.

| PR | Reviewed head | Repair commits |
| --- | --- | --- |
| [#365](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/365) | `88b83c7f2` | `44d350e95`, `931b78ce8` |
| [#366](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/366) | `42db1af71` | `39576d71d`, `9ec47e03d` |
| [#367](https://github.com/AbdurazaaqMohammed/MP-Manager/pull/367) | `0e31cff6f` | `64d7d9ed3` |

The final #365 head includes #366 and three more changes.
The merge keeps the content checks and adds the ZIP path and activity callback fixes.

## Findings and repairs

- Keep the previous archive payload until the new manifest replaces the old manifest.
- Serialize pane writes and keep active copies during restoration.
- Preserve shaping for combining marks. Test long JSON highlighting and the final column after wrapping.
- Refuse existing image destinations. Publish new images only after successful output checks.
- Compare boot file contents and link targets. Stop repacking after incomplete directory scans.
- Keep the repacked file until both the target and the local reference have the new contents.
- Use `FileUtils.deleteTree` for cache cleanup. Do not follow ramdisk links during deletion.
- Keep archive edit actions after filtering. Restore the ZIP folder after inspection.
- Replace `CpioEngine`, `Lz4Engine`, and `RamdiskManifest` with the MagiskBoot workflow.
- Allocate each empty resource entry on demand. Preserve entry identities and offsets across encoding changes.
- Read exact stream lengths across short reads. Reject truncated offset tables.
- Apply compact offsets at 128 slots per configuration. The largest emulator configuration had only 2,322 slots.
- Compare decoded XML. Identical binary XML can resolve different resources in different APKs.
- Move framework attribute names out of `aXMLDecoder`. Lower the affected Java line limits.

## Local checks

The following commands returned exit status 0.

```powershell
.\gradlew.bat :app:testFullDebugUnitTest :app:assembleLiteRelease --continue --console=plain
.\gradlew.bat :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild --console=plain
$f=git diff --name-only --diff-filter=AM 7f3836985 HEAD | ? {$_ -match '^app/src/main/.*\.(java|xml)$'}
python tools/check-ui-system.py --files $f
git diff --check 7f3836985 HEAD
```

| Check | Result |
| --- | --- |
| Full debug JVM | 4,205 tests: 4,193 passes, 12 skips, zero failures, zero errors |
| Architecture, design, and line limits | 36, six, and two passes respectively, within the JVM total |
| Compact tables, image output, and archive staging | Seven, six, and six passes respectively, within the JVM total |
| Lite builds | Debug app, test APK, and unsigned release APK succeeded |
| UI audit | Zero violations across three layouts and 46 Java files |
| Localization | 33 new keys with matching indexed arguments in English, Simplified Chinese, and Arabic |

The first JVM selection exposed a line limit violation in `aXMLDecoder.java`.
The final check passed without a limit increase.

## Device checks

The device was `emulator-5556`, Android 12, API 31, x86_64, with 4 KiB pages.
The two installations and both instrumentation commands returned exit status 0.
The runner reported one framework pass and 25 group passes, without skips or failures.
The first group had 21 passes and one ARSC setup timeout.
The final group included three additional boot checks.
The [#362 backlog](PR_362_FOLLOW_UP_FIXES.md) records the test isolation change.

WARNING: Check both package names before installation. Do not replace production data.

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$sdk\platform-tools\adb.exe"
$app = 'app/build/outputs/apk/lite/debug/app-lite-debug.apk'
$test = 'app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk'
$pkg = 'io.github.abdurazaaqmohammed.MPManager.editorregression'
& "$sdk\build-tools\37.0.0\aapt.exe" dump badging $app | Select-Object -First 1
& "$sdk\build-tools\37.0.0\aapt.exe" dump badging $test | Select-Object -First 1
& $adb -s emulator-5556 install -r $app
& $adb -s emulator-5556 install -r $test
& $adb -s emulator-5556 shell appops set $pkg MANAGE_EXTERNAL_STORAGE allow
& $adb -s emulator-5556 shell input keyevent KEYCODE_WAKEUP
& $adb -s emulator-5556 shell wm dismiss-keyguard
$runner = "$pkg.test/androidx.test.runner.AndroidJUnitRunner"
$prefix = 'io.github.abdurazaaqmohammed.'
$targets = @(
    'feature.boot.MagiskBootRoundTripInstrumentedTest',
    'ui.editor.TextEditorSyntaxRecreationTest',
    'ui.main.MainActivityArchiveFeedbackInstrumentedTest',
    'ui.main.ArchiveEntryCreationInstrumentedTest#filteringArchiveRestoresCanonicalHeaderPath',
    'feature.system.SystemImageMountDialogsInstrumentedTest',
    'feature.payload.BootPayloadDialogsInstrumentedTest#bootRepackPromptAcrossThemesAndFonts',
    'ui.viewer.compare.CompareAxmlRecreationInstrumentedTest',
    're.apk.ArscEditorPlusDialogsInstrumentedTest',
    'feature.boot.BootInspectFeedbackInstrumentedTest'
)
$tests = ($targets | ForEach-Object { $prefix + $_ }) -join ','
& $adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 120000 -e class io.github.abdurazaaqmohammed.re.apk.FrameworkTableInstrumentedTest $runner
& $adb -s emulator-5556 shell am instrument -w -r -e timeout_msec 120000 -e class $tests $runner
```

`FrameworkTableInstrumentedTest` read 36,345,824 bytes from the device framework.
It counted 5,552,866 slots and 197,458 entries.
The synthetic boot test verified the edited bytes and the link target after two repacks.
The cache test verified that the marker bytes survived activity destruction.

## Artifacts and limits

| Artifact | SHA-256 |
| --- | --- |
| Lite debug app | `412D298F1BE2F2EBF08073BC9B55625800B26942748065A4A6E89D0FDABB319D` |
| Lite test APK | `BB2EDF20E6EC00A1C865AC14CACB382ABD94F8BF9C52BDC8E6D0184E74F6507A` |
| Unsigned Lite release | `67A35EE4D00059B0550198221553FA26FF41E1C512827ACE99D22EA8EC89FFE2` |
| Upstream `Magisk-v31.1.apk` | `89cefac0a318afa39fb3880c45c87b036c05bc1ebf02a7a715b7f8d7c26ac6e7` |

All four `libmagiskboot.so` files matched the upstream release, Git, and the Lite debug APK byte for byte.
The local directory `%TEMP%\opencode\pr365-367` contains `settled.log`, `settled-xml`, `assemble4.log`, `framework4.log`, and `device4.log`.

The device checks did not cover ARM, 32-bit x86, 16 KiB pages, root writeback, or external filesystem tools.
The review did not test physical boot images, the reported vendor framework, or the complete device suite.
The editor check does not measure frame latency.
Keep all ten original #362 repair groups open.
