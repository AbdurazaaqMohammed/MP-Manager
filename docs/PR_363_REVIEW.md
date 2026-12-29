# PR 363 review

## Changes

- Retain one shell across activity recreation and navigation.
- Bound transcript lines and correct incremental rendering.
- Reject stale shell callbacks and queued input after cancellation.
- Move transcript rules and history rules into the domain layer.
- Store history through a repository that the composition root supplies.
- Use standard fields, buttons, menus, and dialogs.
- Preserve draft text, selection, font preferences, and legacy saved-state keys.
- Add Arabic and Simplified Chinese translations and update their language packs.
- Cancel silence reports when the user clears the transcript.

These changes follow AGENTS.md sections 5.1, 5.2, and 5.3.
The terminal retains its weighted canvas instead of a page scaffold.
The activity records this exception beside its layout binding.

## Local verification

Use PowerShell from the repository root.
Use the installed Android Studio JBR as JAVA_HOME.
The Gradle daemon selects the configured Java 21 toolchain.

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.domain.system.linux.*' --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.arch.FileLineCapsRatchetTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.res.StringGovernanceTest' :app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild '-Pmp.arm64Only=true' --console=plain
```

Result: exit 0; 66 tests passed.
The command also built the isolated Lite debug APK and instrumentation APK.
JUnit XML reports reside in `app/build/test-results/testFullDebugUnitTest/`.
The local log is `%LOCALAPPDATA%/Temp/opencode/pr363-latest-build.log`.

```powershell
.\gradlew.bat :app:assembleLiteRelease '-Pmp.arm64Only=true' --console=plain
```

Result: exit 0; build only; zero tests.
The release APK has no release signature.
The local log is `%LOCALAPPDATA%/Temp/opencode/pr363-release-final.log`.
Run debug and release builds separately.
Their combined invocation exposed an existing archiveReleaseOptimization task dependency error after APK packaging.

```powershell
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md docs/PUBLIC_APIS.md docs/CORTEX_RUNTIME.md
$files=@(git diff origin/main --name-only -- app/src/main)
python tools/check-ui-system.py --files $files
git diff origin/main --check
```

Results: exit 0 for each check; zero UI violations; zero test cases.

## Emulator verification

The emulator serial is `emulator-5556`.
The emulator advertises x86_64 and ARM64 through libndk_translation.so.
The installed test target uses the `.editorregression` application identifier and the ARM64 ABI.
The tests did not replace production app data.

```powershell
adb -s emulator-5556 install --abi arm64-v8a -r app/build/outputs/apk/lite/debug/app-lite-debug.apk
adb -s emulator-5556 install -r app/build/outputs/apk/androidTest/lite/debug/app-lite-debug-androidTest.apk
adb -s emulator-5556 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.system.linux.CortexShellUiInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

Result: exit 0; four UI tests passed.
The log contains `OK (4 tests)`.
The tests cover draft selection recreation, separate clear actions, clipboard confirmation, key cancellation, and selected touch targets.
The local log is `%LOCALAPPDATA%/Temp/opencode/pr363-ui-verified.log`.
The final UI run temporarily renamed the isolated rootfs and restored it afterward.
This isolated UI behavior from the native runtime failure.

## Native runtime limit

```powershell
adb -s emulator-5556 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.system.linux.CortexShellUiInstrumentedTest,io.github.abdurazaaqmohammed.ui.system.linux.CortexPtyInstrumentedTest -e installCortexRootfs true io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

The result parser returned exit 1: four UI tests passed and one runtime setup test failed.
Rootfs installation timed out after four minutes in CONFIGURING.
The local log is `%LOCALAPPDATA%/Temp/opencode/pr363-device-final.log`.

```powershell
adb -s emulator-5556 shell am instrument -w -r -e class io.github.abdurazaaqmohammed.ui.system.linux.CortexPtyInstrumentedTest io.github.abdurazaaqmohammed.MPManager.editorregression.test/androidx.test.runner.AndroidJUnitRunner
```

The result parser returned exit 1; the runtime test did not complete.
Logcat recorded a native child SIGABRT during PTY creation under ARM translation.
The child failed before the changed Java descriptor configuration ran.
The local log is `%LOCALAPPDATA%/Temp/opencode/pr363-pty-final.log`.
The integrating agent stopped the isolated test process after the native call stalled.

NOTE: These results do not establish successful execution on physical ARM hardware.
Real command output, foreground interruption, blocked-paste cancellation, and shell restart still need physical ARM verification.
The broader light, dark, black, large-font, landscape, keyboard, and RTL matrix remains outside these four UI tests.
