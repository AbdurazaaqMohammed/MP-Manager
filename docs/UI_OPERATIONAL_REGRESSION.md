# Fixed Operational Logic and Page-UI Regression Suites

This document defines the fixed checks for user workflows and page layout.
Run these checks after cross-layer or UI changes.
Use these checks instead of ad-hoc coordinate scripts and manual checks.

## What Is Covered

- **JVM operational logic tests** (pure Java, no device needed):
  - `FileCryptoOperationalLogicTest`: real file round-trip, `.mpe` naming, wrong-password cleanup, and empty-password rejection.
  - `ShellCommandOperationalLogicTest`: working-directory wrapping and shell-argument quoting.
    The test runs with a real POSIX shell when the host provides one.
    The test skips itself when the host has no POSIX shell.
  - `EditorSessionUndoTest` / `EditorSessionApplyTest`: edit, undo, redo, dirty state, and history caps.
    The default cap is 500 entries, and the large-file cap is 50 entries.
- **Device page-operation and UI-skeleton tests** (`OperationalUiRegressionInstrumentedTest`):
  - Main screen skeleton: path bar in the top toolbar band.
    The test also checks the hamburger, the More button, and the bottom bar positions.
  - APK info flow: the More menu order, the AAPT2 dialog, and the Manage profiles dialog.
    The test fails on an `Operation failed` message.
  - Decompile options dialog: checkboxes stay inside the window bounds and do not overlap.
  - Text editor: the test opens a file, inserts text, and clicks Save.
    The test verifies the new bytes on disk and the original bytes in `.bak`.
  - Domain ports via `ServiceLocator`: package-name read, AAPT2 spec scan, and ResGuard round-trip.
    The test also checks `force=false` conflict protection and preserves existing bytes.
  - Safety rule: these tests require a package name that ends with `.editorregression`.
    The tests refuse to run against a real installed package.
- **Baseline UI parity tool** (`tools/verify_ui_parity.py`):
  - This tool compares a baseline APK and a candidate APK through real user scenarios.
  - It checks activity type, control presence, control order, center shift, and bounding-box IoU.
  - It saves screenshots (`.png`), UI trees (`.xml`), `report.json`, and `report.md`.

## Commands

### 1. Fast JVM gate (about 20-40 seconds)

```bash
python3 tools/run_ui_regression.py unit
```

### 2. Device page-flow and UI-skeleton gate (isolated `.editorregression` package)

Run this command on an online emulator or test phone:

```bash
python3 tools/run_ui_regression.py device --serial emulator-5556
```

Add `--with-dialogs` to run the existing AAPT2, APK info, and Flutter dialog suites.
Use `--no-build` to reuse already-built debug and androidTest APKs.
Use `--classes Name1,Name2` to run chosen test classes.
The script accepts bare short names under `app/src/androidTest/java`.
The script exits with code 0 only when all selected test classes pass.
The script also fails on crash FATAL lines or ANR lines for the isolated package.

### 3. Baseline vs Candidate UI drift and flow parity

WARNING: The parity tool clears the data of the production app package.
The tool deletes the `/sdcard/MP Manager` folder on the device.
The tool may uninstall the production app on a signature mismatch.
Run the tool only on a test emulator or a test device.
Pass `--allow-production-package` to confirm this risk.

The single-device mode is the most accurate mode.
It installs the baseline APK and then the candidate APK on one device.
If signatures differ, the tool signs temporary copies with one throwaway key.
The tool does not change the original APK files.

```bash
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --allow-production-package \
  --base-apk /path/to/baseline-release.apk \
  --cur-apk /path/to/candidate-release.apk \
  --out-dir build/ui-parity-report
```

For a smaller fixture APK, pass `--sample-apk /path/to/small.apk`.

For two emulators, the tool forces the same canvas size and density on both devices.
The tool restores the original display values after the run.

```bash
python3 tools/run_ui_regression.py parity --base-serial emulator-5558 --cur-serial emulator-5556 \
  --allow-production-package \
  --base-apk /path/to/baseline-release.apk --cur-apk /path/to/candidate-release.apk
```

Default pass thresholds (override with flags):
- The foreground activity simple name must match.
- Missing interactive controls (`--max-missing-actions`, default 0).
- Extra controls (`--max-extra-actions`, default 2).
- Control center shift: p90 <= 0.06 (`--max-p90-shift`) of screen size.
- Control center shift: max <= 0.18 (`--max-max-shift`) of screen size.
- Bounding-box IoU median >= 0.50 (`--min-median-iou`).
- Control reading order LCS ratio >= 0.95 (`--min-order-ratio`).

Use `--scenarios` to select scenario screens.
Example: `--scenarios main_files,apk_info_dialog,apk_aapt2_dialog,editor_edit_save`.
Valid scenarios: `main_files`, `apk_info_dialog`, `apk_signature_and_back`, `apk_permissions_and_back`.
Valid scenarios: `apk_more_menu`, `apk_aapt2_dialog`, `apk_decompile_dialog`, `apk_view`.
Valid scenarios: `editor_edit_save`, `zip_browse_and_entry`, `image_viewer`, `html_web_preview`.
Valid scenarios: `longpress_menu`, `drawer_menu`.

### 4. Save a baseline golden fingerprint once (skip baseline install on later runs)

```bash
# Capture once from the baseline build:
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --allow-production-package \
  --base-apk baseline.apk --cur-apk candidate.apk \
  --save-baseline-json build/baseline_ui.json

# Later runs compare candidate only against that JSON:
python3 tools/run_ui_regression.py parity --serial emulator-5556 \
  --allow-production-package \
  --cur-apk new-candidate.apk --compare-saved-baseline build/baseline_ui.json
```
