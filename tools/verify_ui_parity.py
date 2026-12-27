#!/usr/bin/env python3
"""Verify operational user flows and page-UI parity against a reference APK.

What it checks (on real screens, with real clicks and text input):
  - Foreground activity stays the same kind of screen.
  - Interactive buttons / menu rows / icon actions present in the baseline are still present.
  - Relative reading order of shared controls does not scramble.
  - Control positions and sizes stay close: center shift p90/max and box IoU thresholds.
  - Operational flows complete (APK info -> More -> AAPT2 -> profiles, editor edit+save, zip, etc.).

Execution modes:
  A. Single device, sequential install (default; zero cross-device ROM/display noise):
     python3 tools/verify_ui_parity.py --serial emulator-5556 \
         --base-apk baseline.apk --cur-apk candidate.apk
     If the two APKs are signed with different keys, temporary copies are signed with one
     throwaway key so `adb install -r` switching always works. Originals are untouched.

  B. Two devices in parallel (both forced to same canvas size/density, then restored):
     python3 tools/verify_ui_parity.py --base-serial emulator-5558 \
         --cur-serial emulator-5556 --base-apk baseline.apk --cur-apk candidate.apk

  C. Baseline golden capture once, then compare future builds without baseline APK:
     python3 tools/verify_ui_parity.py --serial emulator-5556 --base-apk base.apk \
         --save-baseline-json baseline_ui.json
     python3 tools/verify_ui_parity.py --serial emulator-5556 --cur-apk new.apk \
         --compare-saved-baseline baseline_ui.json

Outputs: report.json, report.md, plus per-checkpoint raw XML and screenshot PNGs.
Exit codes: 0 = parity pass, 1 = parity/flow failures found, 2 = usage/environment error.
No root required on standard userdebug emulators (uses shell appops grant).
"""

import argparse
import concurrent.futures
import contextlib
import json
import math
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zipfile
import zlib
from pathlib import Path

PKG = 'io.github.abdurazaaqmohammed.MPManager'
METADATA_DESC = 'Date, time last modified and file size'
TS_PATTERN = re.compile(r'\d{2}-\d{2}-\d{2}\s+\d{2}:\d{2}(:\d{2})?')
BOUNDS_RE = re.compile(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
BOILERPLATE_DESC = {METADATA_DESC}


# ---------------------------------------------------------------------------
# ADB & display environment helpers
# ---------------------------------------------------------------------------

class Adb:
    def __init__(self, serial):
        self.serial = serial

    def run(self, args, timeout=20):
        try:
            p = subprocess.run(['adb', '-s', self.serial] + args, capture_output=True, timeout=timeout)
            return p.returncode, (p.stdout.decode('utf-8', 'replace') + '\n' + p.stderr.decode('utf-8', 'replace')).strip()
        except subprocess.TimeoutExpired:
            return -1, 'ADB_TIMEOUT'

    def shell(self, cmd, timeout=20):
        return self.run(['shell', cmd], timeout=timeout)

    def screenshot(self):
        try:
            p = subprocess.run(['adb', '-s', self.serial, 'exec-out', 'screencap', '-p'],
                               capture_output=True, timeout=15)
            return p.stdout if p.returncode == 0 and p.stdout.startswith(b'\x89PNG') else b''
        except subprocess.TimeoutExpired:
            return b''


@contextlib.contextmanager
def device_display_env(adb, canvas, density):
    saved = {}
    for key in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
        _, v = adb.shell(f'settings get global {key}')
        saved[key] = v.strip()
    _, fs = adb.shell('settings get system font_scale')
    saved['font_scale'] = fs.strip()
    _, night = adb.shell('cmd uimode night')
    saved['night'] = night.strip()
    try:
        adb.shell(f'wm size {canvas}')
        adb.shell(f'wm density {density}')
        adb.shell('settings put system font_scale 1.0')
        for key in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
            adb.shell(f'settings put global {key} 0')
        adb.shell('cmd uimode night no 2>/dev/null || true')
        time.sleep(2)
        yield
    finally:
        adb.shell('wm size reset')
        adb.shell('wm density reset')
        for key in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
            val = saved.get(key) or '1'
            adb.shell(f'settings put global {key} {val}')
        if saved.get('font_scale') and saved['font_scale'] != 'null':
            adb.shell(f'settings put system font_scale {saved["font_scale"]}')
        if 'yes' in saved.get('night', ''):
            adb.shell('cmd uimode night yes 2>/dev/null || true')
        elif 'no' in saved.get('night', ''):
            adb.shell('cmd uimode night no 2>/dev/null || true')


# ---------------------------------------------------------------------------
# Optional signing harmonization (temp copies only)
# ---------------------------------------------------------------------------

def find_sdk_root():
    for key in ('ANDROID_HOME', 'ANDROID_SDK_ROOT'):
        v = os.environ.get(key)
        if v and Path(v).is_dir():
            return Path(v)
    lp = Path('local.properties')
    if lp.is_file():
        for line in lp.read_text(errors='ignore').splitlines():
            if line.startswith('sdk.dir='):
                p = Path(line.split('=', 1)[1].strip())
                if p.is_dir():
                    return p
    for default in ('/opt/android-sdk', str(Path.home() / 'Android/Sdk')):
        if Path(default).is_dir():
            return Path(default)
    return None


def find_build_tool(name):
    sdk = find_sdk_root()
    if not sdk or not (sdk / 'build-tools').is_dir():
        return None
    dirs = sorted([d for d in (sdk / 'build-tools').iterdir() if d.is_dir()], key=lambda d: d.name, reverse=True)
    for d in dirs:
        exe = d / name
        if exe.is_file():
            return exe
    return None


def cert_sha(apk):
    apksigner = find_build_tool('apksigner')
    if not apksigner:
        return None
    p = subprocess.run([str(apksigner), 'verify', '--print-certs', str(apk)], capture_output=True, text=True, timeout=30)
    m = re.search(r'certificate SHA-256 digest:\s*([0-9a-f]+)', p.stdout + p.stderr)
    return m.group(1) if m else None


def harmonize_signatures(base_apk, cur_apk, out_dir):
    base_sha = cert_sha(base_apk)
    cur_sha = cert_sha(cur_apk)
    if base_sha is not None and base_sha == cur_sha:
        return base_apk, cur_apk
    keytool = shutil.which('keytool')
    apksigner, zipalign = find_build_tool('apksigner'), find_build_tool('zipalign')
    if not (keytool and apksigner and zipalign):
        print('WARNING: cannot harmonize signatures (keytool/build-tools missing); install with matching certs.', flush=True)
        return base_apk, cur_apk
    tdir = out_dir / '_tmp_sign'
    tdir.mkdir(parents=True, exist_ok=True)
    ks = tdir / 'parity.keystore'
    if not ks.exists():
        env = dict(os.environ, HOME=str(tdir))
        subprocess.run([keytool, '-genkeypair', '-keystore', str(ks), '-storepass', 'android123',
                        '-keypass', 'android123', '-alias', 'parity', '-keyalg', 'RSA', '-keysize', '2048',
                        '-validity', '3650', '-dname', 'CN=UiParity,O=Local,C=US'],
                       check=True, capture_output=True, timeout=60, env=env)
    outs = []
    for src, name in ((base_apk, 'base'), (cur_apk, 'cur')):
        al = tdir / f'{name}.aligned.apk'
        sg = tdir / f'{name}.signed.apk'
        subprocess.run([str(zipalign), '-f', '-p', '4', str(src), str(al)], check=True, capture_output=True, timeout=180)
        subprocess.run([str(apksigner), 'sign', '--ks', str(ks), '--ks-pass', 'pass:android123',
                        '--key-pass', 'pass:android123', '--ks-key-alias', 'parity', '--out', str(sg), str(al)],
                       check=True, capture_output=True, timeout=180)
        outs.append(sg)
    print('Signed temporary copies of both APKs with one throwaway key (inputs untouched).', flush=True)
    return outs[0], outs[1]


# ---------------------------------------------------------------------------
# Fingerprint extraction (one entry per clickable action, one per text label)
# ---------------------------------------------------------------------------

def norm(s):
    return TS_PATTERN.sub('<TS>', (s or '')).strip()


def node_list(root):
    out = []
    if root is None:
        return out
    for n in root.iter('node'):
        m = BOUNDS_RE.match(n.get('bounds') or '')
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        out.append({
            'el': n,
            'text': norm(n.get('text') or ''),
            'desc': norm((n.get('content-desc') or '').strip()),
            'id': (n.get('resource-id') or '').split('/')[-1],
            'click': n.get('clickable') == 'true',
            'x1': x1, 'y1': y1, 'x2': x2, 'y2': y2,
        })
    return out


def descendant_label(item, by_el):
    own = item['text'] or (item['desc'] if item['desc'] not in BOILERPLATE_DESC else '')
    if own:
        return own
    for child in by_el.get(id(item['el']), []):
        lbl = descendant_label(child, by_el)
        if lbl:
            return lbl
    return ''


def capture_fingerprint(adb, save_dir=None, label='snap'):
    root = None
    if save_dir is not None:
        pass
    # Dump XML into a temp file once and read.
    with tempfile.NamedTemporaryFile(suffix='.xml', delete=False) as tf:
        tmp_path = Path(tf.name)
    try:
        adb.shell('uiautomator dump /sdcard/_parity_dump.xml >/dev/null 2>&1')
        rc, _ = adb.run(['pull', '/sdcard/_parity_dump.xml', str(tmp_path)], timeout=15)
        if rc == 0 and tmp_path.is_file():
            try:
                root = ET.parse(tmp_path).getroot()
            except ET.ParseError as e:
                raise RuntimeError(f'uiautomator dump parse failed: {e}') from e
        else:
            raise RuntimeError(f'uiautomator dump pull failed (rc={rc})')
        if save_dir is not None:
            save_dir.mkdir(parents=True, exist_ok=True)
            (save_dir / f'{label}.xml').write_text(ET.tostring(root, encoding='unicode'), encoding='utf-8')
            png = adb.screenshot()
            if not png:
                raise RuntimeError('screenshot failed (empty PNG)')
            (save_dir / f'{label}.png').write_bytes(png)
    finally:
        try:
            tmp_path.unlink()
        except OSError:
            pass

    _, wsize = adb.shell('wm size')
    m = re.search(r'Override size:\s*(\d+)x(\d+)', wsize) or re.search(r'Physical size:\s*(\d+)x(\d+)', wsize) or re.search(r'(\d+)x(\d+)', wsize)
    W, H = (int(m.group(1)), int(m.group(2))) if m else (1080, 2280)

    _, acts_out = adb.shell('dumpsys activity activities')
    line = next((l.strip() for l in acts_out.splitlines() if 'ResumedActivity' in l), '')
    ma = re.search(r'/([a-zA-Z0-9._$]+)\s', line)
    short_comp = ma.group(1).split('.')[-1] if ma else line

    items = []
    el_to_item = {}
    if root is not None:
        for el in root.iter('node'):
            b = BOUNDS_RE.match(el.get('bounds') or '')
            if not b:
                continue
            x1, y1, x2, y2 = map(int, b.groups())
            if x2 <= x1 or y2 <= y1:
                continue
            it = {
                'el': el,
                'text': norm(el.get('text') or ''),
                'desc': norm((el.get('content-desc') or '').strip()),
                'id': (el.get('resource-id') or '').split('/')[-1],
                'click': el.get('clickable') == 'true',
                'x1': x1, 'y1': y1, 'x2': x2, 'y2': y2,
            }
            items.append(it)
            el_to_item[id(el)] = it
    child_map = {}
    if root is not None:
        for parent in root.iter('node'):
            kids = []
            for child in list(parent):
                if child.tag != 'node':
                    continue
                ci = el_to_item.get(id(child))
                if ci is not None:
                    kids.append(ci)
            child_map[id(parent)] = kids

    actions = []
    seen_boxes = set()
    for it in items:
        if not it['click']:
            continue
        label = descendant_label(it, child_map) or (f"#{it['id']}" if it['id'] else '')
        key = (it['x1'], it['y1'], it['x2'], it['y2'], label)
        if key in seen_boxes:
            continue
        seen_boxes.add(key)
        box = [round(it['x1'] / W, 4), round(it['y1'] / H, 4), round(it['x2'] / W, 4), round(it['y2'] / H, 4)]
        actions.append({
            'label': label,
            'id': it['id'],
            'box': box,
            'cx': round((box[0] + box[2]) / 2, 4),
            'cy': round((box[1] + box[3]) / 2, 4),
        })
    actions.sort(key=lambda a: (round(a['cy'], 2), a['cx']))

    texts = []
    for it in items:
        t = it['text']
        if t and t != '<TS>' and not t.startswith('<TS> '):
            texts.append(t)

    return {'short_comp': short_comp, 'size': [W, H], 'actions': actions, 'texts': texts}


# ---------------------------------------------------------------------------
# UI driver for scenario flows (guarded semantic actions, no blind typing)
# ---------------------------------------------------------------------------

class FlowDriver:
    def __init__(self, adb, sample_name):
        self.adb = adb
        self.sample_name = sample_name

    def dump(self):
        with tempfile.NamedTemporaryFile(suffix='.xml', delete=False) as tf:
            p = Path(tf.name)
        try:
            self.adb.shell('uiautomator dump /sdcard/_flow_dump.xml >/dev/null 2>&1')
            self.adb.run(['pull', '/sdcard/_flow_dump.xml', str(p)], timeout=15)
            return ET.parse(p).getroot()
        except Exception:
            return None
        finally:
            try:
                p.unlink()
            except OSError:
                pass

    def items(self, root=None):
        r = root if root is not None else self.dump()
        return node_list(r)

    def find(self, text=None, desc=None, id_=None, exact=True, root=None):
        out = []
        for it in self.items(root):
            ok = True
            if text is not None:
                ok &= (it['text'] == text) if exact else (text in it['text'])
            if desc is not None:
                ok &= (it['desc'] == desc) if exact else (desc in it['desc'])
            if id_ is not None:
                ok &= (it['id'] == id_)
            if ok:
                out.append(it)
        return out

    def tap(self, it, wait=1.4):
        self.adb.shell(f"input tap {(it['x1'] + it['x2']) // 2} {(it['y1'] + it['y2']) // 2}")
        time.sleep(wait)

    def click(self, label, text=None, desc=None, id_=None, exact=True, wait=1.6, optional=False):
        r = self.dump()
        hits = self.find(text=text, desc=desc, id_=id_, exact=exact, root=r)
        if not hits:
            if optional:
                return False
            raise AssertionError(f'Control missing ({label}); screen: {self.summary(r)}')
        self.tap(hits[0], wait)
        return True

    def back(self):
        self.adb.shell('input keyevent KEYCODE_BACK')
        time.sleep(1.2)

    def summary(self, root=None):
        vals = []
        for it in self.items(root):
            s = it['text'] or (f"[{it['desc']}]" if it['desc'] else '')
            if s and s not in vals:
                vals.append(s)
        return ' | '.join(vals[:20])

    def reset_to_fixture_dir(self, fixture_names, fixtures_pusher):
        self.adb.shell(f'pm clear {PKG}')
        self.adb.shell('rm -rf /sdcard/Documents/MpParityFixtures "/sdcard/MP Manager"')
        self.adb.shell('mkdir -p /sdcard/Documents/MpParityFixtures')
        fixtures_pusher(self.adb)
        self.adb.shell(f'appops set {PKG} MANAGE_EXTERNAL_STORAGE allow')
        self.adb.shell(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS 2>/dev/null || true')
        self.adb.shell('input keyevent KEYCODE_HOME')
        time.sleep(0.3)
        self.adb.shell(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1')
        time.sleep(4.0)
        if not self.find(id_='currentFolderPath'):
            raise AssertionError('App did not land on main file browser: ' + self.summary())

        # Use path bar dialog to go straight to fixture directory.
        self.click('current folder path', id_='currentFolderPath', wait=1.4)
        r = self.dump()
        clr = self.find(desc='Clear text', root=r)
        if clr:
            self.tap(clr[0], 0.4)
        else:
            eds = [x for x in self.find(root=r) if x['el'].get('class', '').endswith('EditText')]
            if eds:
                self.tap(eds[0], 0.4)
        self.adb.shell('input text "/sdcard/Documents/MpParityFixtures"')
        time.sleep(0.6)
        self.click('Path OK', text='OK', exact=True, wait=2.0)
        r = self.dump()
        if not self.find(text=self.sample_name, exact=True, root=r):
            self.adb.shell('input swipe 420 1500 420 800 350')
            time.sleep(1)
            r = self.dump()
        if not self.find(text=self.sample_name, exact=True, root=r):
            raise AssertionError(f'Fixture file {self.sample_name} not listed in fixture dir: {self.summary(r)}')
        return r


# ---------------------------------------------------------------------------
# Scenarios
# ---------------------------------------------------------------------------

def make_fixtures(local_dir):
    import wave
    local_dir.mkdir(parents=True, exist_ok=True)
    (local_dir / 'flow_java.java').write_text('public class FlowJava {\n    int n = 7;\n}\n', encoding='utf-8')
    (local_dir / 'flow_secret.txt').write_text('secret payload for long press menu\n', encoding='utf-8')
    (local_dir / 'flow_page.html').write_text('<html><body><h1>FLOW_WEB_PARITY_OK</h1></body></html>\n', encoding='utf-8')

    def chunk(tag, data):
        return struct.pack('!I', len(data)) + tag + data + struct.pack('!I', zlib.crc32(tag + data) & 0xffffffff)
    w = h = 32
    raw = b''.join(b'\x00' + b'\x10\x90\xe0' * w for _ in range(h))
    png = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('!IIBBBBB', w, h, 8, 2, 0, 0, 0))
           + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))
    (local_dir / 'flow_image.png').write_bytes(png)
    with zipfile.ZipFile(local_dir / 'flow_archive.zip', 'w') as z:
        z.writestr('inner.txt', 'hello inside zip archive\n')
    wav_path = local_dir / 'flow_tone.wav'
    with wave.open(str(wav_path), 'wb') as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(8000)
        import math as _m
        buf = bytearray()
        for i in range(8000):
            buf += struct.pack('<h', int(10000 * _m.sin(2 * _m.pi * 440 * i / 8000)))
        wf.writeframes(bytes(buf))


def push_local_fixtures(adb, local_dir, sample_apk_local, sample_name):
    for f in sorted(Path(local_dir).glob('*')):
        adb.run(['push', str(f), f'/sdcard/Documents/MpParityFixtures/{f.name}'], timeout=20)
    if sample_apk_local and Path(sample_apk_local).is_file():
        adb.run(['push', str(sample_apk_local), f'/sdcard/Documents/MpParityFixtures/{sample_name}'], timeout=60)


def run_scenario_flow(name, d):
    """Return dict of {checkpoint_label: fingerprint} for one isolated scenario."""
    cap = lambda lbl: capture_fingerprint(d.adb, d._save_dir, lbl)

    def reset():
        pusher = getattr(d, '_pusher', None)
        if pusher is None:
            raise RuntimeError('fixture pusher not attached')
        return d.reset_to_fixture_dir(None, pusher)

    if name == 'main_files':
        r = reset()
        return {'files': cap('files')}

    if name == 'apk_info_dialog':
        reset()
        d.click('sample apk', text=d.sample_name, exact=True, wait=2.5)
        if not d.find(text='More', exact=True):
            raise AssertionError('APK info dialog missing More button: ' + d.summary())
        return {'apk_dialog': cap('apk_dialog')}

    if name == 'apk_signature_and_back':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        d.click('signatures', text='V1, V2', exact=False, wait=2.0)
        out = {'sig_detail': cap('sig_detail')}
        d.back()
        out['after_back'] = cap('after_back')
        return out

    if name == 'apk_permissions_and_back':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        r = d.dump()
        ph = d.find(id_='permissionsHeader', root=r) or d.find(text='Permissions', exact=True, root=r)
        if not ph:
            raise AssertionError('Permissions row missing')
        d.tap(ph[0], 2.0)
        out = {'perms': cap('perms')}
        d.back()
        out['perms_back'] = cap('perms_back')
        return out

    if name == 'apk_more_menu':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        d.click('More', text='More', exact=True, wait=2.0)
        out = {'more_top': cap('more_top')}
        r = d.dump()
        h = d.find(text='Optimize APK', exact=True, root=r) or d.find(text='Sign APK', exact=False, root=r)
        if h:
            x = (h[0]['x1'] + h[0]['x2']) // 2
            y1 = (h[0]['y1'] + h[0]['y2']) // 2 + 120
            y2 = y1 - 320
            d.adb.shell(f'input swipe {x} {y1} {x} {y2} 350')
            time.sleep(1)
            out['more_scrolled'] = cap('more_scrolled')
        return out

    if name == 'apk_aapt2_dialog':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        d.click('More', text='More', exact=True, wait=2.0)
        d.click('AAPT2 menu item', text='Optimize resources (AAPT2)', exact=False, wait=5.0)
        if not (d.find(desc='Manage profiles') or d.find(text='Manage profiles', exact=True)):
            raise AssertionError('AAPT2 config dialog did not open (no Manage profiles): ' + d.summary())
        out = {'aapt2_dialog': cap('aapt2_dialog')}
        if d.find(desc='Manage profiles'):
            d.click('Manage profiles', desc='Manage profiles', wait=2.0)
        else:
            d.click('Manage profiles', text='Manage profiles', exact=True, wait=2.0)
        out['profiles_dialog'] = cap('profiles_dialog')
        return out

    if name == 'apk_decompile_dialog':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        d.click('More', text='More', exact=True, wait=2.0)
        d.click('Decompile menu item', text='Decompile', exact=True, wait=3.0)
        return {'decompile_dialog': cap('decompile_dialog')}

    if name == 'apk_view':
        reset()
        d.click('apk', text=d.sample_name, exact=True, wait=2.5)
        d.click('View', text='View', exact=True, wait=3.0)
        return {'apk_view': cap('apk_view')}

    if name == 'editor_edit_save':
        reset()
        d.click('java file', text='flow_java.java', exact=True, wait=3.0)
        r = d.dump()
        if d.find(text="Don't show again", exact=True, root=r):
            d.click('dont show again', text="Don't show again", exact=True, wait=0.6)
            d.click('tip ok', text='OK', exact=True, optional=True, wait=1.4)
        out = {'editor_open': cap('editor_open')}
        d.adb.shell('input keyevent KEYCODE_MOVE_END')
        d.adb.shell('input keyevent KEYCODE_ENTER')
        d.adb.shell('input text "//paritySaveToken123"')
        time.sleep(1.2)
        out['editor_typed'] = cap('editor_typed')
        d.click('Save', desc='Save', optional=True, wait=2.0) or d.click('Save text', text='Save', exact=True, optional=True, wait=2.0)
        _, disk = d.adb.shell('cat /sdcard/Documents/MpParityFixtures/flow_java.java')
        out['disk_content'] = {'value': disk}
        return out

    if name == 'zip_browse_and_entry':
        reset()
        d.click('zip file', text='flow_archive.zip', exact=True, wait=2.5)
        out = {'zip_open': cap('zip_open')}
        if d.find(text='inner.txt', exact=True):
            d.click('inner.txt', text='inner.txt', exact=True, wait=2.0)
            out['zip_inner_click'] = cap('zip_inner_click')
        return out

    if name == 'image_viewer':
        reset()
        d.click('png', text='flow_image.png', exact=True, wait=3.0)
        return {'image_viewer': cap('image_viewer')}

    if name == 'html_web_preview':
        reset()
        d.click('html', text='flow_page.html', exact=True, wait=2.5)
        out = {'html_sheet': cap('html_sheet')}
        if d.find(desc='Open with Web Preview', exact=False):
            d.click('Web Preview action', desc='Open with Web Preview', exact=False, wait=5.0)
            out['web_preview'] = cap('web_preview')
        return out

    if name == 'longpress_menu':
        reset()
        r = d.dump()
        h = d.find(text='flow_secret.txt', exact=True, root=r)
        if not h:
            raise AssertionError('flow_secret.txt not visible')
        cx, cy = (h[0]['x1'] + h[0]['x2']) // 2, (h[0]['y1'] + h[0]['y2']) // 2
        d.adb.shell(f'input swipe {cx} {cy} {cx} {cy} 1200')
        time.sleep(2.0)
        return {'longpress_menu': cap('longpress_menu')}

    if name == 'drawer_menu':
        reset()
        d.click('up one level', id_='upButton', wait=1.2)
        d.click('up to root', id_='upButton', optional=True, wait=1.2)
        d.click('hamburger menu', id_='hamburgerMenu', wait=2.0)
        return {'drawer': cap('drawer')}

    raise ValueError('Unknown scenario: ' + name)


ALL_SCENARIO_NAMES = [
    'main_files', 'apk_info_dialog', 'apk_signature_and_back', 'apk_permissions_and_back',
    'apk_more_menu', 'apk_aapt2_dialog', 'apk_decompile_dialog', 'apk_view', 'editor_edit_save',
    'zip_browse_and_entry', 'image_viewer', 'html_web_preview', 'longpress_menu', 'drawer_menu',
]


def run_pass(adb, scenarios, sample_name, out_dir, side_label, pusher):
    d = FlowDriver(adb, sample_name)
    d._pusher = pusher
    results = {}
    for name in scenarios:
        t0 = time.time()
        sdir = Path(out_dir) / side_label / name
        d._save_dir = sdir
        try:
            pts = run_scenario_flow(name, d)
            clean_pts = {}
            for k, v in pts.items():
                if isinstance(v, dict) and 'actions' in v:
                    (sdir / f'{k}.json').write_text(json.dumps(v, ensure_ascii=False, indent=2), encoding='utf-8')
                    clean_pts[k] = v
                else:
                    # Non-fingerprint operational result (e.g. disk content after save)
                    (sdir / f'{k}.txt').write_text(str(v.get('value', '')), encoding='utf-8')
            results[name] = {'ok': True, 'points': clean_pts, 'extra': {k: v for k, v in pts.items() if k not in clean_pts}, 'seconds': round(time.time() - t0, 1)}
            print(f'[{side_label}][{name}] captured {len(clean_pts)} UI checkpoints ({results[name]["seconds"]}s)', flush=True)
        except Exception as e:
            results[name] = {'ok': False, 'error': str(e)[:600]}
            (sdir / 'error.txt').write_text(str(e), encoding='utf-8')
            png = adb.screenshot()
            if png:
                (sdir / 'error.png').write_bytes(png)
            print(f'[{side_label}][{name}] FAILED: {e}', flush=True)
    return results


# ---------------------------------------------------------------------------
# Comparison metrics
# ---------------------------------------------------------------------------

def match_actions(b_acts, c_acts):
    usable_b = [a for a in b_acts if a['label'] and not a['label'].startswith('<TS>')]
    usable_c = [a for a in c_acts if a['label'] and not a['label'].startswith('<TS>')]
    used = set()
    pairs, missing = [], []
    for b in usable_b:
        best_j, best_d = None, 1e9
        for j, c in enumerate(usable_c):
            if j in used:
                continue
            if c['label'] != b['label']:
                continue
            dist = math.hypot(b['cx'] - c['cx'], b['cy'] - c['cy'])
            if dist < best_d:
                best_d, best_j = dist, j
        if best_j is None:
            missing.append(b['label'])
        else:
            used.add(best_j)
            pairs.append((b, usable_c[best_j]))
    b_labels = {a['label'] for a in usable_b}
    extra = [c['label'] for j, c in enumerate(usable_c) if j not in used and c['label'] not in b_labels]
    return pairs, missing, extra


def lcs_ratio(a, b):
    if not a and not b:
        return 1.0
    m, n = len(a), len(b)
    prev = [0] * (n + 1)
    for i in range(1, m + 1):
        cur = [0] * (n + 1)
        for j in range(1, n + 1):
            cur[j] = prev[j - 1] + 1 if a[i - 1] == b[j - 1] else max(prev[j], cur[j - 1])
        prev = cur
    denom = min(m, n)
    return 1.0 if denom == 0 else prev[n] / denom


def iou(b1, b2):
    ix1, iy1 = max(b1[0], b2[0]), max(b1[1], b2[1])
    ix2, iy2 = min(b1[2], b2[2]), min(b1[3], b2[3])
    inter = max(0.0, ix2 - ix1) * max(0.0, iy2 - iy1)
    a1 = max(0.0, b1[2] - b1[0]) * max(0.0, b1[3] - b1[1])
    a2 = max(0.0, b2[2] - b2[0]) * max(0.0, b2[3] - b2[1])
    uni = a1 + a2 - inter
    return inter / uni if uni > 0 else 0.0


def median(vals):
    if not vals:
        return 1.0
    s = sorted(vals)
    n = len(s)
    return s[n // 2] if n % 2 else (s[n // 2 - 1] + s[n // 2]) / 2


def p90(vals):
    if not vals:
        return 0.0
    s = sorted(vals)
    idx = min(len(s) - 1, max(0, int(math.ceil(0.9 * len(s))) - 1))
    return s[idx]


def compare_point(b_fp, c_fp, args):
    reasons = []
    b_comp = (b_fp.get('short_comp') or '').strip()
    c_comp = (c_fp.get('short_comp') or '').strip()
    if not b_comp or not c_comp:
        reasons.append(f'Activity unknown (empty dumpsys result): baseline={b_comp!r} candidate={c_comp!r}')
    elif b_comp != c_comp:
        reasons.append(f'Activity differs: baseline={b_comp} vs candidate={c_comp}')
    b_actions = b_fp.get('actions') or []
    c_actions = c_fp.get('actions') or []
    if not b_actions:
        reasons.append('Empty interactive actions on baseline')
    if not c_actions:
        reasons.append('Empty interactive actions on candidate')
    pairs, missing, extra = match_actions(b_actions, c_actions)
    shifts = [math.hypot(b['cx'] - c['cx'], b['cy'] - c['cy']) for b, c in pairs]
    ious = [iou(b['box'], c['box']) for b, c in pairs]
    shift_p90, shift_max, iou_med = p90(shifts), (max(shifts) if shifts else 0.0), median(ious)

    if len(missing) > args.max_missing_actions:
        reasons.append(f'Missing {len(missing)} baseline actions (> {args.max_missing_actions}): {missing[:8]}')
    if len(extra) > args.max_extra_actions:
        reasons.append(f'Extra {len(extra)} candidate actions (> {args.max_extra_actions}): {extra[:8]}')
    if shift_p90 > args.max_p90_shift:
        reasons.append(f'Center shift p90 {shift_p90:.3f} > {args.max_p90_shift:.3f}')
    if shift_max > args.max_max_shift:
        reasons.append(f'Center shift max {shift_max:.3f} > {args.max_max_shift:.3f}')
    if pairs and iou_med < args.min_median_iou:
        reasons.append(f'Box IoU median {iou_med:.3f} < {args.min_median_iou:.3f}')

    # Compare each side's own screen-ordered label sequence (sorted by cy, cx), not pair-list order.
    usable_b_labels = [a for a in b_fp['actions'] if a['label'] and not a['label'].startswith('<TS>')]
    usable_c_labels = [a for a in c_fp['actions'] if a['label'] and not a['label'].startswith('<TS>')]
    b_seq = [a['label'] for a in sorted(usable_b_labels, key=lambda a: (round(a['cy'], 2), a['cx']))]
    c_seq = [a['label'] for a in sorted(usable_c_labels, key=lambda a: (round(a['cy'], 2), a['cx']))]
    order = lcs_ratio(b_seq, c_seq)
    if len(pairs) >= 3 and order < args.min_order_ratio:
        reasons.append(f'Control reading order LCS {order:.2f} < {args.min_order_ratio:.2f}')

    b_texts = set(b_fp.get('texts') or [])
    c_texts = set(c_fp.get('texts') or [])
    missing_texts = sorted(b_texts - c_texts)
    extra_texts = sorted(c_texts - b_texts)
    max_missing_texts = getattr(args, 'max_missing_texts', 0)
    max_extra_texts = getattr(args, 'max_extra_texts', 2)
    if len(missing_texts) > max_missing_texts:
        reasons.append(f'Missing {len(missing_texts)} baseline texts (> {max_missing_texts}): {missing_texts[:8]}')
    if len(extra_texts) > max_extra_texts:
        reasons.append(f'Extra {len(extra_texts)} candidate texts (> {max_extra_texts}): {extra_texts[:8]}')

    return {
        'ok': not reasons, 'reasons': reasons,
        'matched': len(pairs), 'missing_count': len(missing), 'extra_count': len(extra),
        'missing_sample': missing[:10], 'extra_sample': extra[:10],
        'missing_texts_count': len(missing_texts), 'extra_texts_count': len(extra_texts),
        'missing_texts_sample': missing_texts[:10], 'extra_texts_sample': extra_texts[:10],
        'shift_p90': round(shift_p90, 4), 'shift_max': round(shift_max, 4),
        'iou_median': round(iou_med, 4), 'order_ratio': round(order, 4),
    }


def install_and_verify(adb, apk, skip_install):
    if skip_install or not apk:
        return
    adb.shell(f'am force-stop {PKG}')
    rc, out = adb.run(['install', '-r', str(apk)], timeout=180)
    if rc != 0 or 'Success' not in out:
        print(f'install -r failed ({out}); uninstalling package and installing fresh...', flush=True)
        adb.shell(f'pm uninstall {PKG}')
        rc, out = adb.run(['install', str(apk)], timeout=180)
        if rc != 0 or 'Success' not in out:
            raise RuntimeError(f'Install failed for {apk}: {out}')


def main(argv=None):
    p = argparse.ArgumentParser(description='UI parity and operational-flow verifier against a baseline APK')
    p.add_argument('--serial', help='Single device serial (sequential install of baseline then candidate)')
    p.add_argument('--base-serial', help='Baseline device serial (two-device parallel mode)')
    p.add_argument('--cur-serial', help='Candidate device serial (two-device parallel mode)')
    p.add_argument('--base-apk', type=Path, help='Reference baseline APK')
    p.add_argument('--cur-apk', type=Path, help='Candidate APK under test')
    p.add_argument('--sample-apk', type=Path, help='Small sample APK pushed as fixture (default: cur/base APK)')
    p.add_argument('--save-baseline-json', type=Path, help='Save baseline fingerprints JSON and exit')
    p.add_argument('--compare-saved-baseline', type=Path, help='Compare --cur-apk against saved baseline JSON')
    p.add_argument('--scenarios', help='Comma-separated scenario names (default: all built-in scenarios)')
    p.add_argument('--canvas', default='1080x2280', help='Forced wm size canvas (default 1080x2280), restored on exit')
    p.add_argument('--density', type=int, default=440, help='Forced wm density (default 440), restored on exit')
    p.add_argument('--skip-install', action='store_true', help='Do not install APKs (assumes packages already installed per side in two-device mode)')
    p.add_argument('--max-missing-actions', type=int, default=0, help='Allowed missing baseline interactive actions (default 0)')
    p.add_argument('--max-extra-actions', type=int, default=2, help='Allowed extra candidate interactive actions (default 2)')
    p.add_argument('--max-missing-texts', type=int, default=0, help='Allowed missing baseline text labels (default 0)')
    p.add_argument('--max-extra-texts', type=int, default=2, help='Allowed extra candidate text labels (default 2)')
    p.add_argument('--allow-production-package', action='store_true', help='Allow pm clear, /sdcard/MP Manager deletion, and possible uninstall of the production package on the target device')
    p.add_argument('--max-p90-shift', type=float, default=0.06, help='Max p90 center shift ratio (default 0.06)')
    p.add_argument('--max-max-shift', type=float, default=0.18, help='Max single-control center shift ratio (default 0.18)')
    p.add_argument('--min-median-iou', type=float, default=0.50, help='Min median bounding-box IoU (default 0.50)')
    p.add_argument('--min-order-ratio', type=float, default=0.95, help='Min relative-order LCS ratio (default 0.95)')
    p.add_argument('--out-dir', type=Path, default=Path('build/ui-parity-report'), help='Report directory')
    args = p.parse_args(argv)

    if not PKG.endswith('.editorregression') and not args.allow_production_package:
        print('ERROR: this tool clears app data, deletes /sdcard/MP Manager, and may uninstall the production package. '
              'Run only on a test emulator/device and re-run with --allow-production-package to confirm.', file=sys.stderr)
        return 2

    out_dir = args.out_dir.resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    fixtures_dir = out_dir / 'fixtures-src'
    make_fixtures(fixtures_dir)
    sample_local = args.sample_apk or args.cur_apk or args.base_apk
    if sample_local is None:
        print('ERROR: provide --sample-apk (small test APK) or --cur-apk/--base-apk', file=sys.stderr)
        return 2
    sample_name = Path(sample_local).name

    selected = args.scenarios.split(',') if args.scenarios else list(ALL_SCENARIO_NAMES)
    for s in selected:
        if s not in ALL_SCENARIO_NAMES:
            print(f'ERROR: unknown scenario {s!r}; valid: {", ".join(ALL_SCENARIO_NAMES)}', file=sys.stderr)
            return 2

    pusher = lambda adb: push_local_fixtures(adb, fixtures_dir, sample_local, sample_name)

    # Two-device parallel mode
    if args.base_serial and args.cur_serial and not args.compare_saved_baseline:
        adb_b, adb_c = Adb(args.base_serial), Adb(args.cur_serial)
        with device_display_env(adb_b, args.canvas, args.density), device_display_env(adb_c, args.canvas, args.density):
            install_and_verify(adb_b, args.base_apk, args.skip_install)
            install_and_verify(adb_c, args.cur_apk, args.skip_install)
            with concurrent.futures.ThreadPoolExecutor(max_workers=2) as ex:
                fb = ex.submit(run_pass, adb_b, selected, sample_name, out_dir, 'base', pusher)
                fc = ex.submit(run_pass, adb_c, selected, sample_name, out_dir, 'cur', pusher)
                base_res, cur_res = fb.result(), fc.result()
        return write_report(base_res, cur_res, out_dir, args)

    # Single-device sequential mode (or compare against saved baseline)
    serial = args.serial or args.cur_serial
    if not serial:
        print('ERROR: pass --serial (single-device mode) or --base-serial + --cur-serial (two-device mode)', file=sys.stderr)
        return 2
    adb = Adb(serial)
    with device_display_env(adb, args.canvas, args.density):
        base_res = None
        if args.compare_saved_baseline:
            saved = json.loads(args.compare_saved_baseline.read_text(encoding='utf-8'))
            base_res = {k: {'ok': True, 'points': v} for k, v in saved.items()}
        else:
            if not args.base_apk:
                print('ERROR: --base-apk required unless --compare-saved-baseline is given', file=sys.stderr)
                return 2
            b_inst = args.base_apk
            if args.cur_apk and not args.skip_install:
                b_inst, c_inst = harmonize_signatures(args.base_apk, args.cur_apk, out_dir)
            install_and_verify(adb, b_inst, args.skip_install)
            base_res = run_pass(adb, selected, sample_name, out_dir, 'base', pusher)
            if args.save_baseline_json:
                minimal = {k: v['points'] for k, v in base_res.items() if v.get('ok')}
                args.save_baseline_json.write_text(json.dumps(minimal, ensure_ascii=False, indent=2), encoding='utf-8')
                failed_names = [k for k, v in base_res.items() if not v.get('ok')]
                if failed_names or not minimal:
                    print(f'ERROR: baseline capture incomplete; failed/empty scenarios: {failed_names}', file=sys.stderr, flush=True)
                    return 1
                print(f'Saved baseline UI fingerprints to {args.save_baseline_json}', flush=True)
                return 0

        if not args.cur_apk:
            print('ERROR: --cur-apk required for comparison run', file=sys.stderr)
            return 2
        c_inst = args.cur_apk
        if args.base_apk and not args.skip_install and not args.compare_saved_baseline:
            # Already harmonized above; locate temp signed copy if used.
            _, c_inst_tmp = harmonize_signatures(args.base_apk, args.cur_apk, out_dir)
            c_inst = c_inst_tmp
        install_and_verify(adb, c_inst, args.skip_install)
        cur_res = run_pass(adb, selected, sample_name, out_dir, 'cur', pusher)
        return write_report(base_res, cur_res, out_dir, args)


def write_report(base_res, cur_res, out_dir, args):
    all_names = sorted(set(base_res.keys()) | set(cur_res.keys()))
    report = {'summary': {}, 'scenarios': {}}
    passed = failed = 0
    lines = ['# UI Parity & Operational Flow Report', '']

    for name in all_names:
        b = base_res.get(name, {'ok': False, 'error': f'missing scenario on baseline: {name}'})
        c = cur_res.get(name, {'ok': False, 'error': f'missing scenario on candidate: {name}'})
        entry = {'ok': True, 'checkpoints': {}}
        details = []

        if not b.get('ok') or not c.get('ok'):
            entry['ok'] = False
            entry['error'] = {'base': b.get('error'), 'cur': c.get('error')}
            details.append(f'- Baseline error: {b.get("error")}')
            details.append(f'- Candidate error: {c.get("error")}')
            print(f'SCENARIO FAIL {name}: base_err={b.get("error")} cur_err={c.get("error")}', flush=True)
        else:
            extra_keys = sorted(set((b.get('extra') or {}).keys()) | set((c.get('extra') or {}).keys()))
            for extra_k in extra_keys:
                b_has = extra_k in (b.get('extra') or {})
                c_has = extra_k in (c.get('extra') or {})
                if not b_has or not c_has:
                    side = 'candidate' if b_has else 'baseline'
                    entry['ok'] = False
                    details.append(f'- Operational result `{extra_k}` exists only on {"baseline" if b_has else "candidate"}')
                    continue
                bv = b['extra'][extra_k].get('value')
                cv = c['extra'][extra_k].get('value')
                same_extra = (bv == cv)
                details.append(f'- Operational result `{extra_k}` equal: {same_extra}')
                if not same_extra:
                    entry['ok'] = False
                    details.append(f'  - baseline: {str(bv)[:120]!r}')
                    details.append(f'  - candidate: {str(cv)[:120]!r}')

            b_points = b.get('points') or {}
            c_points = c.get('points') or {}
            for label, b_fp in b_points.items():
                c_fp = c_points.get(label)
                if c_fp is None:
                    entry['ok'] = False
                    entry['checkpoints'][label] = {'ok': False, 'reasons': ['Missing checkpoint in candidate']}
                    details.append(f'- Checkpoint `{label}` FAIL: missing in candidate')
                    continue
                res = compare_point(b_fp, c_fp, args)
                entry['checkpoints'][label] = res
                st = 'PASS' if res['ok'] else 'FAIL'
                print(f'  {st} {name}/{label} shiftP90={res["shift_p90"]} shiftMax={res["shift_max"]} '
                      f'iouMed={res["iou_median"]} order={res["order_ratio"]} missing={res["missing_count"]} extra={res["extra_count"]}', flush=True)
                if not res['ok']:
                    entry['ok'] = False
                    details.append(f'- Checkpoint `{label}` FAIL: ' + '; '.join(res['reasons']))
                else:
                    details.append(f'- Checkpoint `{label}` PASS (shiftP90={res["shift_p90"]}, iouMed={res["iou_median"]}, order={res["order_ratio"]})')
            for label in sorted(set(c_points.keys()) - set(b_points.keys())):
                entry['ok'] = False
                entry['checkpoints'][label] = {'ok': False, 'reasons': ['Extra checkpoint in candidate']}
                details.append(f'- Checkpoint `{label}` FAIL: extra checkpoint in candidate')

        report['scenarios'][name] = entry
        status = 'PASS' if entry['ok'] else 'FAIL'
        lines.append(f'## {status} {name}')
        lines.extend(details)
        lines.append('')
        if entry['ok']:
            passed += 1
        else:
            failed += 1

    report['summary'] = {'passed': passed, 'failed': failed}
    lines.append(f'**Result: {passed} passed, {failed} failed.**')
    (out_dir / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    (out_dir / 'report.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(f'\nUI PARITY RESULT: {passed} passed / {failed} failed. Full report: {out_dir / "report.md"}', flush=True)
    return 0 if failed == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
