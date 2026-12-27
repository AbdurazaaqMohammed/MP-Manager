# Fixed Operational Logic and Page-UI Regression Suites

This document defines the fixed checks for user workflows and page layout.
Run them after cross-layer or UI changes.
They replace ad-hoc coordinate scripts and manual checks.

## What Is Covered

- **JVM operational logic tests** (pure Java, no device needed):
  - `FileCryptoOperationalLogicTest`: real file encryption and decryption round-trip, `.mpe` naming, wrong-password cleanup, empty-password rejection.
  - `ShellCommandOperationalLogicTest`: working-directory wrapping and shell argument quoting, verified by executing `/bin/sh`.
  - `EditorSessionUndoTest` / `EditorSessionApplyTest`: edit, undo, redo, history stack caps (500 default, 50 for large files), dirty state.
- **Device page-operation and UI-skeleton tests** (`OperationalUiRegressionInstrumentedTest`):
  - Main screen skeleton: path bar in the top toolbar band, hamburger left of path, More button right of path, bottom bar buttons in the bottom 25% of screen and non-overlapping.
  - APK info dialog -> More menu -> menu item order and non-overlapping rows -> AAPT2 optimize dialog (no `Operation failed`) -> Manage profiles dialog buttons.
  - Decompile options dialog: checkboxes stay inside window bounds and do not overlap.
  - Text editor: open file, insert text, click Save, verify new bytes on disk and original bytes in `.bak`.
  - Domain ports via `ServiceLocator`: package name read, AAPT2 spec scan (`hdpi`, `xhdpi`, `arm64-v8a`), ResGuard obfuscate/mapping/restore round-trip, and `force=false` conflict protection preserving existing bytes.
  - Safety rule: these tests assert package name ends with `.editorregression`. They refuse to run against a real installed package.
- **Baseline UI parity tool** (`tools/verify_ui_parity.py`):
  - Compares a baseline APK with a candidate APK through real isolated user scenarios.
  - Checks activity type, interactive control presence, control order (LCS ratio), center shift and bounding-box IoU.
  - Saves screenshots (`.png`), raw `uiautomator` trees (`.xml`), `report.json` and `report.md` for every checkpoint.

## Commands

### 1. Fast JVM gate (about 20-40 seconds)

```bash
python3 tools/run_ui_regression.py unit
```

### 2. Device page-flow and UI-skeleton gate (isolated `.editorregression` package)

Run on an online emulator or test phone:

```bash
python3 tools/run_ui_regression.py device --serial emulator-5556
```

Add `--with-dialogs` to also run the existing AAPT2, APK info and Flutter dialog suites.
Use `--no-build` to reuse already-built debug and androidTest APKs.
Use `--classes Name1,Name2` to run chosen test classes (bare short names are resolved under `app/src/androidTest/java`).
The script exits with code 0 only when all selected test classes pass and logcat crash buffer has zero FATAL lines.

### 3. Baseline vs Candidate UI drift and flow parity

Most accurate mode uses one device and installs baseline then candidate sequentially.
If APK signatures differ, temporary copies are signed with one throwaway key (original APK files are not changed):

```bash
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --base-apk /path/to/baseline-release.apk \
  --cur-apk /path/to/candidate-release.apk \
  --out-dir build/ui-parity-report
```

For a smaller fixture APK (faster APK info/AAPT2 scans), pass `--sample-apk /path/to/small.apk`.

For two emulators running in parallel (both forced to identical canvas size and density during the run, then restored):

```bash
python3 tools/run_ui_regression.py parity --base-serial emulator-5558 --cur-serial emulator-5556 \
  --base-apk /path/to/baseline-release.apk --cur-apk /path/to/candidate-release.apk
```

Default pass thresholds (override with flags):
- Foreground activity simple name must match.
- Missing interactive controls (`--max-missing-actions`, default 0) and extra buttons (`--max-extra-actions`, default 2).
- Control center shift: p90 <= 0.06 (`--max-p90-shift`) and max <= 0.18 (`--max-max-shift`) of screen size.
- Bounding-box IoU median >= 0.50 (`--min-median-iou`).
- Control reading order LCS ratio >= 0.95 (`--min-order-ratio`).

Scenario screens may be selected with `--scenarios main_files,apk_info_dialog,apk_aapt2_dialog,editor_edit_save`.
Valid scenarios: `main_files`, `apk_info_dialog`, `apk_signature_and_back`, `apk_permissions_and_back`, `apk_more_menu`, `apk_aapt2_dialog`, `apk_decompile_dialog`, `apk_view`, `editor_edit_save`, `zip_browse_and_entry`, `image_viewer`, `html_web_preview`, `longpress_menu`, `drawer_menu`.

### 4. Save a baseline golden fingerprint once (skip baseline install on later runs)

```bash
# Capture once from the baseline build:
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --base-apk baseline.apk --cur-apk candidate.apk \
  --save-baseline-json build/baseline_ui.json

# Later runs compare candidate only against that JSON:
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --cur-apk new-candidate.apk --compare-saved-baseline build/baseline_ui.json
```
