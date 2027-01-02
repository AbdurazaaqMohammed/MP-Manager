#!/usr/bin/env python3
"""Pair the app with Wireless debugging on an emulator, then open Android/data and obb."""
import base64, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "io.github.abdurazaaqmohammed.MPManager.editorregression"
MARK = "com.mp.e2e"


def adb(*args, check=False):
    print(time.strftime("%H:%M:%S"), "adb", " ".join(args)[:120], flush=True)
    r = subprocess.run(["adb", *args], capture_output=True, timeout=180)
    if check and r.returncode:
        raise RuntimeError(f"adb {args}: {r.stderr.decode(errors='replace')}")
    return r.stdout.decode(errors="replace")


def sh(cmd):
    return adb("shell", cmd)


def nodes():
    for _ in range(3):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        xml = sh("cat /sdcard/ui.xml 2>/dev/null")
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml).iter("node"))
        time.sleep(2)
    return []


def label(n):
    return n.get("text") or n.get("content-desc") or ""


def center(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(pattern, ns=None):
    for n in ns if ns is not None else nodes():
        if re.fullmatch(pattern, label(n), re.I | re.S):
            return n
    return None


def tap(n):
    x, y = center(n)
    sh(f"input tap {x} {y}")
    time.sleep(2)


def texts():
    return [label(n) for n in nodes() if label(n)]


def show(step):
    print(f"\n=== {step}\n" + " | ".join(texts()), flush=True)


def shot(step):
    os.makedirs("out", exist_ok=True)
    png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout
    path = f"out/{step}.png"
    open(path, "wb").write(png)
    small = f"out/{step}.jpg"
    if subprocess.run(["convert", path, "-resize", "270x", "-quality", "45", small]).returncode == 0:
        print(f"SHOT {step} " + base64.b64encode(open(small, "rb").read()).decode(), flush=True)


def wait_tap(pattern, tries=10, scroll=False):
    for _ in range(tries):
        n = find(pattern)
        if n is not None:
            tap(n)
            return True
        if scroll:
            sh("input swipe 500 1600 500 600 300")
        time.sleep(1)
    return False


def need(ok, what):
    show(what)
    if not ok:
        shot("fail")
        print("plain adb shell:", sh("id; ls /storage/emulated/0/Android/data; ls /sdcard/Android/data 2>&1"))
        report = find("Check folder access")
        if report is not None:
            tap(report)
            time.sleep(8)
            show("folder access report")
        raise SystemExit(f"FAILED: {what}")


def launch():
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
    time.sleep(6)


def dismiss_startup():
    for _ in range(6):
        ns = nodes()
        if find("Android", ns) is not None:
            return
        for pattern in ("Skip.*", "Later", "Not now", "Cancel", "Close", "OK", "Got it", "Continue", "Allow"):
            n = find(pattern, ns)
            if n is not None:
                print("startup dialog:", [label(x) for x in ns if label(x)])
                tap(n)
                break
        else:
            time.sleep(3)


def enable_developer_options():
    """Tap Build number seven times, as a person does."""
    sh("am start -a android.settings.DEVICE_INFO_SETTINGS")
    time.sleep(5)
    for _ in range(12):
        ns = nodes()
        print("about phone:", [label(x) for x in ns if label(x)], flush=True)
        n = find("Build number", ns)
        if n is not None:
            x, y = center(n)
            for _ in range(8):
                sh(f"input tap {x} {y}")
            break
        sh("input swipe 500 1600 500 600 300")
    time.sleep(3)
    show("build number")
    sh("input keyevent 3")


def pairing_code():
    """Open the system pairing dialog and return the six digits on it."""
    time.sleep(3)
    if find("Wireless debugging|Developer options") is None:
        print(sh("am start -W -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS -f 0x10008000"))
        time.sleep(5)
    show("settings")
    shot("settings")
    need(wait_tap("Wireless debugging", 25, scroll=True), "developer options: wireless row")
    if find("Pair device with pairing code") is None:
        wait_tap("Use wireless debugging|Off", 2)
        wait_tap("Allow", 3)
    need(wait_tap("Pair device with pairing code", 10, scroll=False), "pairing dialog")
    for _ in range(8):
        for t in texts():
            if re.fullmatch(r"\d{6}", t):
                show("pairing dialog")
                return t
        time.sleep(1)
    need(False, "pairing code on screen")


def enter_code(code):
    sh("cmd statusbar expand-notifications")
    time.sleep(3)
    show("notification shade")
    if find("Enter code") is None:
        n = find("Wireless debugging access|.*Pair device with pairing code.*")
        if n is not None:
            x, y = center(n)
            sh(f"input swipe {x} {y} {x} {y + 500} 300")
            time.sleep(2)
    need(wait_tap("Enter code", 6), "notification has Enter code")
    sh(f"input text {code}")
    time.sleep(1)
    if not wait_tap("Send|Reply", 3):
        sh("input keyevent 66")
    time.sleep(15)
    show("after code")
    shot("after-code")
    sh("cmd statusbar collapse")


def open_folder(name):
    """From the storage root, open Android/<name> and then the marked package."""
    sh(f"am force-stop {PKG}") if name == "obb" else None
    launch()
    dismiss_startup()
    for _ in range(4):
        if find("Android") is not None:
            break
        sh("input keyevent 4")
        time.sleep(2)
    need(wait_tap("Android", 5), f"{name}: tap Android")
    need(wait_tap(name, 5), f"{name}: tap {name}")
    time.sleep(6)
    shot(f"{name}-list")
    need(find(re.escape(MARK)) is not None, f"{name}: lists {MARK}")
    need(wait_tap(re.escape(MARK), 3), f"{name}: open package")
    time.sleep(4)
    need(find(f"marker-{name}\\.txt|files") is not None, f"{name}: package content")


def reconnect():
    """Wireless debugging goes off, then on again with a new port."""
    sh("settings put global adb_wifi_enabled 0")
    sh(f"am force-stop {PKG}")
    launch()
    dismiss_startup()
    need(wait_tap("Android", 5), "off: tap Android")
    need(wait_tap("data", 5), "off: tap data")
    time.sleep(6)
    shot("off")
    need(find("Wireless debugging access") is not None, "off: the window explains")
    sh("settings put global adb_wifi_enabled 1")
    time.sleep(4)
    wait_tap("Allow", 3)
    # The app may reconnect by itself and close the window first.
    wait_tap("Retry", 3)
    time.sleep(20)
    shot("on-again")
    need(find(re.escape(MARK)) is not None, "on again: data is listed")


def open_adb_settings():
    """App menu, Settings, then the built-in ADB entry."""
    launch()
    dismiss_startup()
    openers = (lambda: wait_tap("menu", 3), lambda: sh("input swipe 1079 1200 300 1200 200"),
               lambda: wait_tap("More", 3))
    for opener in openers:
        if find("Settings") is not None:
            break
        opener()
        time.sleep(3)
        show("menu")
        shot("menu")
        if find("Settings") is None:
            sh("input keyevent 4")
            time.sleep(2)
    need(wait_tap("Settings", 5), "menu: Settings")
    time.sleep(4)
    show("settings screen")
    if not wait_tap("Built-in ADB.*", 8, scroll=True):
        wait_tap("Root", 3)
        need(wait_tap("Built-in ADB.*", 8, scroll=True), "settings: built-in ADB entry")
    time.sleep(4)


def keep_on():
    """With the option on, the app turns Wireless debugging back on itself."""
    sh(f"am force-stop {PKG}")
    open_adb_settings()
    need(wait_tap("Keep Wireless debugging on", 8, scroll=True), "keep: button")
    time.sleep(8)
    shot("keep-on")
    need(find("Stop keeping Wireless debugging on") is not None, "keep: option is on")
    sh(f"am force-stop {PKG}")
    sh("settings put global adb_wifi_enabled 0")
    time.sleep(5)
    launch()
    dismiss_startup()
    time.sleep(20)
    value = sh("settings get global adb_wifi_enabled").strip()
    need(value == "1", f"keep: Wireless debugging is on again (value {value})")
    need(wait_tap("Android", 5), "keep: tap Android")
    need(wait_tap("data", 5), "keep: tap data")
    time.sleep(6)
    shot("keep-data")
    need(find(re.escape(MARK)) is not None, "keep: data is listed")


def main():
    adb("wait-for-device")
    print("API", sh("getprop ro.build.version.sdk"))
    adb("install", "-r", sys.argv[1], check=True)
    for folder in ("data", "obb"):
        base = f"/sdcard/Android/{folder}/{MARK}"
        sh(f"mkdir -p {base}; echo hi > {base}/marker-{folder}.txt")
    sh(f"appops set {PKG} MANAGE_EXTERNAL_STORAGE allow")
    sh("settings put global development_settings_enabled 1; svc wifi enable; wm dismiss-keyguard")
    sh("settings put global stay_on_while_plugged_in 7")
    time.sleep(8)
    enable_developer_options()
    sh("settings put global adb_wifi_enabled 1")
    time.sleep(4)
    wait_tap("Allow", 4)
    print("adb_wifi_enabled =", sh("settings get global adb_wifi_enabled"))
    print("plain adb shell:", sh("id; ls /storage/emulated/0/Android/data 2>&1"))
    adb("logcat", "-c")

    launch()
    dismiss_startup()
    show("app start")
    # Tapping data before pairing must bring up the setup window.
    need(wait_tap("Android", 5), "tap Android")
    need(wait_tap("data", 5), "tap data")
    time.sleep(3)
    shot("permission")
    # The permission request covers the setup window, so answer it first.
    if int(sh("getprop ro.build.version.sdk")) >= 33:
        need(wait_tap("Allow", 5), "notification permission is requested")
    shot("setup-window")
    need(find("Wireless debugging access") is not None, "setup window opens")

    # Walk the guide as a person does; its last button opens Developer options.
    for _ in range(2):
        need(wait_tap("Next step", 3), "guide: next step")
    need(wait_tap("Pair with notification", 3), "guide: pair with notification")
    enter_code(pairing_code())
    launch()
    show("back in app")
    need(find("Wireless debugging") is None, "the app, not Settings, is in front")
    shot("back-in-app")
    wait_tap("Close", 2)

    open_folder("data")
    open_folder("obb")
    reconnect()
    keep_on()
    print("PASS")


def logs():
    out = adb("logcat", "-d")
    keep = [l for l in out.splitlines()
            if re.search(r"ShizukuShell|adb|Adb|mpio|AndroidRuntime|FATAL|mdns|Nsd", l)
            and "uiautomator" not in l.lower()]
    print("\n=== logcat\n" + "\n".join(keep[-250:]))


try:
    main()
finally:
    logs()
