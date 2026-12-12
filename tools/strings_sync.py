#!/usr/bin/env python3
"""strings_sync.py — string-resource governance tool for MP-Manager.

Single source of truth: res/values/strings.xml. Every locale file may only
contain keys that exist in the default file (plus string-array/plurals names,
whose items are translated per locale under the same name).

Usage:
  python3 tools/strings_sync.py --report     # audit: coverage, orphans, duplicates
  python3 tools/strings_sync.py --prune      # delete orphan keys from all locales

Exit codes: 0 clean, 1 findings (report mode) / error (prune mode).
"""
import argparse
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

RES_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                       'app', 'src', 'main', 'res')
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(RES_DIR))))  # repo root (app/, tools/, docs/)
STRING_RE = re.compile(r'<string name="([^"]+)"[^>]*>.*?</string>', re.S)


def default_string_keys():
    """Keys defined as <string> in the default values dir (any values/*.xml)."""
    keys = set()
    for x in glob.glob(os.path.join(RES_DIR, 'values', '*.xml')):
        with open(x, encoding='utf-8') as fh:
            keys |= set(re.findall(r'<string name="([^"]+)"', fh.read()))
    # string-array / plurals names are translatable per locale under the same key
    for x in glob.glob(os.path.join(RES_DIR, 'values', '*.xml')):
        with open(x, encoding='utf-8') as fh:
            keys |= set(re.findall(r'<(?:string-array|plurals) name="([^"]+)"', fh.read()))
    return keys


def referenced_keys():
    """Every string key referenced anywhere in the repo's sources and resources."""
    refs = set()
    patterns = ['app/src/*/java/**/*.java', 'app/src/*/java/**/*.kt']
    for pat in patterns:
        for j in glob.glob(os.path.join(REPO_ROOT, pat), recursive=True):
            with open(j, encoding='utf-8', errors='ignore') as fh:
                t = fh.read()
                refs |= set(re.findall(r'R\.string\.([A-Za-z0-9_]+)', t))
                # plurals/arrays referenced by R-class too (same key names)
                refs |= set(re.findall(r'R\.(?:plurals|array)\.([A-Za-z0-9_]+)', t))
    for pat in ['app/src/*/res/**/*.xml', 'app/src/*/AndroidManifest.xml']:
        for x in glob.glob(os.path.join(REPO_ROOT, pat), recursive=True):
            # values dirs DEFINE keys but may also reference @string (array items)
            with open(x, encoding='utf-8', errors='ignore') as fh:
                t = fh.read()
            refs |= set(re.findall(r'@string/([A-Za-z0-9_]+)', t))
            refs |= set(re.findall(r'@(?:array|plurals)/([A-Za-z0-9_]+)', t))
    return refs


def locale_files():
    return sorted(glob.glob(os.path.join(RES_DIR, 'values-*', 'strings.xml')))


def remove_blocks(txt, names):
    blocks = [(m.group(1), m.start(), m.end()) for m in STRING_RE.finditer(txt)]
    drop = [b for b in blocks if b[0] in names]
    for _, s, e in sorted(drop, key=lambda b: -b[1]):
        txt = txt[:s] + txt[e:]
    return re.sub(r'\n[ \t]*\n([ \t]*\n)+', '\n\n', txt), len(drop)


def prune():
    keep = default_string_keys()
    total = 0
    # Every locale file (strings.xml AND per-feature files like lan_strings.xml)
    files = sorted(glob.glob(os.path.join(RES_DIR, 'values-*', '*.xml')))
    for f in files:
        with open(f, encoding='utf-8') as fh:
            txt = fh.read()
        names = {m.group(1) for m in STRING_RE.finditer(txt)}
        orphans = names - keep
        if not orphans:
            continue
        txt2, n = remove_blocks(txt, orphans)
        with open(f, 'w', encoding='utf-8') as fh:
            fh.write(txt2)
        print(f'{os.path.relpath(f, os.path.dirname(RES_DIR))}: pruned {n}')
        total += n
    # validate parseability
    for f in locale_files() + [os.path.join(RES_DIR, 'values', 'strings.xml')]:
        ET.parse(f)
    print(f'total pruned: {total}; all strings.xml parse OK')
    return 0


def report():
    keep = default_string_keys()
    refs = referenced_keys()
    # Authoritative scope: EVERY values/*.xml (strings.xml plus the per-feature
    # files like lan_strings.xml) — a strings.xml-only scan misses dead keys.
    base_keys = set()
    base_texts = {}
    for x in sorted(glob.glob(os.path.join(RES_DIR, 'values', '*.xml'))):
        with open(x, encoding='utf-8') as fh:
            t = fh.read()
        base_texts[x] = t
        base_keys |= {m.group(1) for m in STRING_RE.finditer(t)}
    unused = sorted(base_keys - refs)
    print(f'default keys          : {len(base_keys)}')
    print(f'unreferenced (default): {len(unused)}')
    if unused:
        for k in unused:
            print(f'  - {k}')
    dup: dict = {}
    vals: dict = {}
    dup_re = re.compile(r'<string name="([^"]+)"[^>]*>(.*?)</string>', re.S)
    for x, t in base_texts.items():
        for m in dup_re.finditer(t):
            k, v = m.group(1), re.sub(r'\s+', ' ', m.group(2)).strip()
            if len(v) > 12 and '%' not in v:
                vals.setdefault(v, []).append(k)
    for v, ks in vals.items():
        if len(ks) > 1:
            dup[v] = ks
    print(f'duplicate-value groups: {len(dup)}')
    for v, ks in sorted(dup.items(), key=lambda x: -len(x[1]))[:10]:
        print(f'  {ks} = {v[:50]}')
    print('locale coverage:')
    bad = 0
    for f in locale_files():
        loc = os.path.basename(os.path.dirname(f))
        with open(f, encoding='utf-8') as fh:
            keys = {m.group(1) for m in STRING_RE.finditer(fh.read())}
        orphans = keys - keep
        cov = len(keys - orphans) * 100 // max(1, len(base_keys))
        status = 'OK' if not orphans else f'{len(orphans)} ORPHANS'
        if orphans:
            bad += 1
        print(f'  {loc:14s} {cov:3d}%  {status}')
    return 1 if (unused or bad) else 0


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument('--report', action='store_true')
    g.add_argument('--prune', action='store_true')
    args = ap.parse_args()
    sys.exit(report() if args.report else prune())
