#!/usr/bin/env python3
"""One-command entry point for the fixed operational-logic and page-UI regression suites.

Subcommands:
  unit
      Runs the pure-JVM operational logic tests and architecture/design gates.
      Takes ~20-40 seconds. Example:
          python3 tools/run_ui_regression.py unit

  device
      Builds (unless --no-build) and installs the isolated `.editorregression` debug package
      plus its test APK on a connected emulator, then runs the fixed page-operation and
      UI-skeleton regression tests class by class. Exits non-zero on any test failure
      or app crash/ANR in logcat. Examples:
          python3 tools/run_ui_regression.py device --serial emulator-5556
          python3 tools/run_ui_regression.py device --serial emulator-5556 --with-dialogs --no-build

  parity
      Forwards to tools/verify_ui_parity.py to compare a baseline APK and candidate APK
      through real user flows and quantified page-UI shift metrics. Examples:
          python3 tools/run_ui_regression.py parity --serial emulator-5556 \
              --base-apk baseline.apk --cur-apk candidate.apk
          python3 tools/run_ui_regression.py parity --help

Pure Python standard library. Never touches a non-.editorregression package in `device` mode.
"""

import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

UNIT_TESTS = [
    'io.github.abdurazaaqmohammed.feature.files.FileCryptoOperationalLogicTest',
    'io.github.abdurazaaqmohammed.data.tools.shell.ShellCommandOperationalLogicTest',
    'io.github.abdurazaaqmohammed.domain.editor.EditorSessionUndoTest',
    'io.github.abdurazaaqmohammed.domain.editor.EditorSessionApplyTest',
    'io.github.abdurazaaqmohammed.arch.ArchRulesTest',
    'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest',
    'io.github.abdurazaaqmohammed.rules.Ste100ProseGateTest',
]

DEFAULT_DEVICE_CLASSES = [
    'io.github.abdurazaaqmohammed.feature.apk.OperationalUiRegressionInstrumentedTest',
]

EXTRA_DIALOG_CLASSES = [
    'io.github.abdurazaaqmohammed.feature.apk.Aapt2OptimizeDialogsInstrumentedTest',
    'io.github.abdurazaaqmohammed.feature.apk.ApkInfoDialogsInstrumentedTest',
    'io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterToolsDialogsInstrumentedTest',
]


def run(cmd, cwd=ROOT, timeout=600):
    try:
        p = subprocess.run(cmd, cwd=str(cwd), capture_output=True, text=True, timeout=timeout)
        return p.returncode, p.stdout + '\n' + p.stderr
    except subprocess.TimeoutExpired as exc:
        raw = exc.stdout or ''
        out = raw.decode('utf-8', 'replace') if isinstance(raw, bytes) else str(raw)
        return -1, out + '\nADB_TIMEOUT'



def run_unit(argv):
    gradlew = str(ROOT / ('gradlew.bat' if sys.platform.startswith('win') else 'gradlew'))
    cmd = [gradlew, ':app:testFullDebugUnitTest']
    for t in UNIT_TESTS:
        cmd += ['--tests', t]
    cmd += ['--console=plain', '--max-workers=8'] + argv
    rc, out = run(cmd, timeout=900)
    print(out[-4000:])
    print(f'[unit] exit={rc}')
    return rc


def find_online_serial(preferred):
    rc, out = run(['adb', 'devices'])
    devices = []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == 'device':
            devices.append(parts[0])
    if preferred:
        if preferred not in devices:
            print(f'[device] ERROR: {preferred} is not an online emulator/device. Online: {devices}', file=sys.stderr)
            return None
        return preferred
    if not devices:
        print('[device] ERROR: no online emulator found.', file=sys.stderr)
        return None
    return devices[0]


def adb_shell(serial, cmd, timeout=30):
    return run(['adb', '-s', serial, 'shell', cmd], timeout=timeout)



def resolve_class_name(name):
    """Accept either a fully-qualified test class or a bare class short name."""
    if '.' in name:
        return name
    matches = sorted((ROOT / 'app/src/androidTest/java').rglob(name + '.java'))
    if not matches:
        raise ValueError(f'Test class not found under app/src/androidTest/java: {name}')
    txt = matches[0].read_text(encoding='utf-8', errors='ignore')
    for line in txt.splitlines():
        line = line.strip()
        if line.startswith('package ') and line.endswith(';'):
            return line[len('package '):-1].strip() + '.' + name
    raise ValueError(f'package declaration missing in {matches[0]}')

def run_device(argv):
    import argparse
    p = argparse.ArgumentParser(prog='run_ui_regression.py device')
    p.add_argument('--serial', help='Target emulator serial (default: first online device)')
    p.add_argument('--flavor', default='full', choices=['full', 'lite'], help='Build flavor for regression tests')
    p.add_argument('--no-build', action='store_true', help='Skip Gradle assemble; install existing APKs')
    p.add_argument('--with-dialogs', action='store_true', help='Also run existing dialog instrumented suites')
    p.add_argument('--classes', help='Comma-separated fully-qualified test class names to run instead of default')
    p.add_argument('--timeout', type=int, default=300, help='Per-class timeout in seconds')
    p.add_argument('--out-dir', default=str(ROOT / 'build/ui-regression-logs'), help='Directory for instrument logs')
    args = p.parse_args(argv)

    serial = find_online_serial(args.serial)
    if not serial:
        return 2
    gradlew = str(ROOT / ('gradlew.bat' if sys.platform.startswith('win') else 'gradlew'))
    flavor = args.flavor.lower()
    cap_flavor = flavor.capitalize()

    if args.classes:
        try:
            classes = [resolve_class_name(c.strip()) for c in args.classes.split(',') if c.strip()]
        except ValueError as exc:
            print(f'[device] ERROR: {exc}', file=sys.stderr)
            return 2
    else:
        classes = list(DEFAULT_DEVICE_CLASSES)
        if args.with_dialogs:
            classes += EXTRA_DIALOG_CLASSES
    if not classes:
        print('[device] ERROR: no test classes selected.', file=sys.stderr)
        return 2

    if not args.no_build:
        t0 = time.time()
        rc, out = run([gradlew, f':app:assemble{cap_flavor}Debug', f':app:assemble{cap_flavor}DebugAndroidTest',
                       '-PeditorRegressionBuild', '--console=plain', '--max-workers=12'], timeout=900)
        if rc != 0:
            print(out[-4000:])
            print('[device] Build failed')
            return 1
        print(f'[device] APKs built in {time.time() - t0:.0f}s')

    app_apk = ROOT / f'app/build/outputs/apk/{flavor}/debug/app-{flavor}-debug.apk'
    test_apk = ROOT / f'app/build/outputs/apk/androidTest/{flavor}/debug/app-{flavor}-debug-androidTest.apk'
    for apk in (app_apk, test_apk):
        if not apk.is_file():
            print(f'[device] Missing APK: {apk}', file=sys.stderr)
            return 2

    for apk in (app_apk, test_apk):
        rc, out = run(['adb', '-s', serial, 'install', '-r', str(apk)], timeout=180)
        if 'Success' not in out:
            print(f'[device] Install failed for {apk.name}: {out}', file=sys.stderr)
            return 1

    pkg = 'io.github.abdurazaaqmohammed.MPManager.editorregression'
    runner = f'{pkg}.test/androidx.test.runner.AndroidJUnitRunner'
    rc, out = adb_shell(serial, f'pm path {pkg}', timeout=15)
    if 'package:' not in out:
        print(f'[device] ERROR: isolated package {pkg} is not installed after install step. '
              f'(--no-build may have installed stale APKs.) Output: {out.strip()}', file=sys.stderr)
        return 1
    rc, out = adb_shell(serial, f'pm path {pkg}.test', timeout=15)
    if 'package:' not in out:
        print(f'[device] ERROR: test package {pkg}.test is not installed after install step. '
              f'(--no-build may have installed stale APKs.) Output: {out.strip()}', file=sys.stderr)
        return 1
    adb_shell(serial, f'appops set {pkg} MANAGE_EXTERNAL_STORAGE allow')
    adb_shell(serial, 'settings put global window_animation_scale 0')
    adb_shell(serial, 'settings put global transition_animation_scale 0')
    adb_shell(serial, 'settings put global animator_duration_scale 0')
    adb_shell(serial, 'logcat -c -b all')
    adb_shell(serial, 'logcat -b crash -c')

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    results = []
    for idx, cls in enumerate(classes, 1):
        short = cls.split('.')[-1]
        adb_shell(serial, f'am force-stop {pkg}')
        adb_shell(serial, f'am force-stop {pkg}.test')
        t0 = time.time()
        rc, out = run(['adb', '-s', serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class', cls, runner],
                      timeout=max(30, args.timeout))
        dt = time.time() - t0
        (out_dir / f'{idx:02d}_{short}.log').write_text(out, encoding='utf-8')
        m_ok = re.search(r'OK \((\d+) tests?\)', out)
        m_run = re.search(r'Tests run:\s*(\d+),\s*Failures:\s*(\d+)(?:,\s*Errors:\s*(\d+))?', out)
        timed_out = 'ADB_TIMEOUT' in out or rc == -1
        if timed_out:
            status, passed, fails = 'TIMEOUT', 0, -1
            adb_shell(serial, f'am force-stop {pkg}')
            adb_shell(serial, f'am force-stop {pkg}.test')
        elif m_ok and 'FAILURES' not in out and 'initializationError' not in out:
            n = int(m_ok.group(1))
            status, passed, fails = ('PASS' if n >= 1 else 'FAIL'), n, (0 if n >= 1 else 1)
        elif m_run:
            n_run, n_fail = int(m_run.group(1)), int(m_run.group(2))
            n_err = int(m_run.group(3) or 0)
            bad = n_fail + n_err
            is_pass = (n_run >= 1 and bad == 0 and 'FAILURES' not in out and 'initializationError' not in out)
            status = 'PASS' if is_pass else 'FAIL'
            passed, fails = max(0, n_run - bad), bad
        else:
            status, passed, fails = 'ERROR', 0, -1
        print(f'[{idx}/{len(classes)}] {short}: {status} passed={passed} fails={fails} ({dt:.0f}s)', flush=True)
        if status != 'PASS':
            for line in out.splitlines():
                if re.search(r'\d+\)\s+\w+\(|AssertionError|java\.lang\.\w+Exception', line):
                    print('    ' + line[:200], flush=True)
        results.append((cls, status, passed, fails))

    adb_shell(serial, 'settings put global window_animation_scale 1')
    adb_shell(serial, 'settings put global transition_animation_scale 1')
    adb_shell(serial, 'settings put global animator_duration_scale 1')

    _, logcat = run(['adb', '-s', serial, 'logcat', '-d', '-b', 'crash'], timeout=20)
    # Count only crash blocks belonging to this isolated regression package.
    crash_blocks = logcat.split('FATAL EXCEPTION')[1:]
    fatal_count = sum(1 for blk in crash_blocks if pkg in blk[:2000])
    _, mainlog = run(['adb', '-s', serial, 'logcat', '-d', '-b', 'main'], timeout=20)
    if 'ADB_TIMEOUT' in mainlog:
        anr_count = -1
    else:
        anr_count = sum(1 for line in mainlog.splitlines() if f'ANR in {pkg}' in line)
    ok_n = sum(1 for r in results if r[1] == 'PASS')
    tests_n = sum(r[2] for r in results)
    fails_n = sum(max(0, r[3]) for r in results)
    print(f'\nDEVICE UI REGRESSION SUMMARY: {ok_n}/{len(classes)} classes PASS, '
          f'{tests_n} tests passed, {fails_n} test failures, {fatal_count} crash-buffer FATAL lines, '
          f'{anr_count} ANR lines for {pkg}.')
    print(f'Logs: {out_dir}')
    return 0 if (classes and ok_n == len(classes) and tests_n > 0 and fails_n == 0 and fatal_count == 0 and anr_count == 0) else 1


def run_parity(rest):
    sys.path.insert(0, str(ROOT / 'tools'))
    import verify_ui_parity
    return verify_ui_parity.main(rest)


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    if not argv or argv[0] in ('-h', '--help'):
        print(__doc__)
        return 0 if argv else 2
    sub, rest = argv[0], argv[1:]
    if sub == 'unit':
        return run_unit(rest)
    if sub == 'device':
        return run_device(rest)
    if sub == 'parity':
        return run_parity(rest)
    print(f'Unknown subcommand {sub!r}. Use unit, device or parity.\n\n' + __doc__, file=sys.stderr)
    return 2


if __name__ == '__main__':
    sys.exit(main())
