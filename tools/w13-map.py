#!/usr/bin/env python3
"""W-13 code map generator: member-level map of shells + satellites.
Human-readable .md + machine .json per tracked file. Run: w13-map.py [--check]"""
import json, os, re, sys, hashlib

ROOT = '/app/MP-Manager'
OUT = '/app/MP-Manager/w13map'

FILES = {}
for line in open('/tmp/opencode/w13-baselines.txt'):
    line = line.strip()
    if not line or line.startswith('#'): continue
    name = line.split('|')[0]
    FILES[name] = None  # path resolved below

SHELLS = {
 'RootManager':'mp-core/src/main/java/io/github/abdurazaaqmohammed/privilege/internal/RootManager.java',
 'SearchFragment':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java',
 'MainActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java',
 'DexEditorActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/activity/DexEditorActivity.java',
 'TextEditorActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/text/TextEditorActivity.java',
 'SettingsController':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/SettingsController.java',
 'SqliteViewerActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/database/SqliteViewerActivity.java',
 'SOEditorActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/SOEditorActivity.java',
 'FunctionDetailActivity':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailActivity.java',
 'UnifiedEditorFragment':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/core/UnifiedEditorFragment.java',
 'ApkOverlayTools':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/apk/ApkOverlayTools.java',
 'FileSearchController':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java',
 'FileOperationsHelper':'mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/main/FileOperationsHelper.java',
}
SAT_GLOB = ('Ops','Chrome','Catalog','Corpus','Scan','Prefilter','Controller','Screens','Dialogs','Rows','Extras','Sheet','Tab','Adapter','Utils','Task','UiBuilder','Launcher','Workflow','ParkState','WorkingCopy','Form','Engines','Runner','Grid','SaveFlow','Launch','Extractor','Entry','Helper','Writer','Validator','Support')

MEMBER_RE = re.compile(r'^\s{4}((?:public|protected|private|static|final|abstract|synchronized|@Override|@SuppressWarnings\("[^"]*"\)\s*)*)\s*'
                       r'([\w<>,\[\]\.\s\?]+?)\s+(\w+)\s*(\(|=|;)')

def javadoc_first(lines, idx):
    # walk upward from decl line; find */ end of javadoc; take its first sentence line
    j = idx - 1
    while j >= 0 and (lines[j].strip().startswith('@') or lines[j].strip() == ''): j -= 1
    if j >= 0 and lines[j].strip().endswith('*/'):
        # find start of javadoc block
        k = j
        while k >= 0 and not lines[k].strip().startswith('/**'): k -= 1
        if k >= 0:
            for m in range(k+1, j+1):
                t = lines[m].strip().lstrip('* ').strip()
                if t and not t.startswith('@'): return t[:120]
    return ''

def member_span(lines, start):
    depth = 0; seen = False
    for i in range(start, len(lines)):
        for c in lines[i]:
            if c == '{': depth += 1; seen = True
            elif c == '}': depth -= 1
        if seen and depth <= 0:
            return i + 1
        if not seen and lines[i].rstrip().endswith(';'):
            return i + 1
    return len(lines)

def parse(path):
    src = open(os.path.join(ROOT, path), encoding='utf-8', errors='replace').read()
    lines = src.splitlines()
    members = []
    i = 0
    while i < len(lines):
        m = MEMBER_RE.match(lines[i])
        if m and m.group(3) not in ('if','for','while','switch','catch','return','new','super','this','do'):
            mods = ' '.join(m.group(1).split())
            typ = m.group(2).strip()
            nm = m.group(3)
            end = member_span(lines, i)
            members.append({'name': nm, 'mods': mods, 'type': typ,
                            'start': i+1, 'end': end,
                            'doc': javadoc_first(lines, i)})
            i = end
        else:
            i += 1
    return {'file': path, 'lines': len(lines), 'members': members,
            'sha': hashlib.sha256(src.encode('utf-8','replace')).hexdigest()[:12]}

def collect():
    entries = []
    for name, rel in SHELLS.items():
        p = os.path.join(ROOT, rel)
        if not os.path.exists(p): continue
        entries.append(parse(rel))
        d = os.path.dirname(p)
        base = name.replace('.java','')
        for f in sorted(os.listdir(d)):
            if f == base + '.java': continue
            stem = f[:-5] if f.endswith('.java') else ''
            if not stem or not f.endswith('.java'): continue
            if stem.endswith(SAT_GLOB) or any(stem.endswith(s) for s in SAT_GLOB):
                entries.append(parse(os.path.relpath(os.path.join(d,f), ROOT)))
    return entries

def write_map(entries, outdir):
    os.makedirs(outdir, exist_ok=True)
    index = []
    for e in entries:
        name = os.path.basename(e['file'])[:-5]
        jf = os.path.join(outdir, name + '.json')
        mf = os.path.join(outdir, name + '.md')
        json.dump(e, open(jf,'w'), ensure_ascii=False, indent=1)
        with open(mf,'w') as fh:
            fh.write(f"# {name} — {e['lines']}L  (sha {e['sha']})\n\n")
            fh.write(f"来源: `{e['file']}` · 成员 {len(e['members'])} 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改\n\n")
            fh.write("| 行 | 可见性 | 签名 | javadoc 首行 |\n|---|---|---|---|\n")
            for m in e['members']:
                vis = 'public' if 'public' in m['mods'] else ('private' if 'private' in m['mods'] else ('protected' if 'protected' in m['mods'] else 'package'))
                sig = f"{m['type']} {m['name']}" + ('(...)' if True else '')
                fh.write(f"| {m['start']}-{m['end']} | {vis} | `{sig}` | {m['doc']} |\n")
        index.append((name, e['lines'], len(e['members']), e['file']))
    with open(os.path.join(outdir,'INDEX.md'),'w') as fh:
        fh.write("# W-13 代码地图索引\n\n| 文件 | 行数 | 成员 | 路径 |\n|---|---|---|---|\n")
        for n,l,c,p in sorted(index): fh.write(f"| [{n}]({n}.md) | {l} | {c} | `{p}` |\n")

if __name__ == '__main__':
    ents = collect()
    if '--check' in sys.argv:
        import subprocess
        bad = []
        for e in ents:
            jf = os.path.join(OUT, os.path.basename(e['file'])[:-5] + '.json')
            if not os.path.exists(jf): bad.append(e['file']); continue
            old = json.load(open(jf))
            if old.get('sha') != e['sha'] or old.get('lines') != e['lines']: bad.append(e['file'])
        print('MAP STALE: ' + ', '.join(bad) if bad else 'MAP FRESH')
        sys.exit(1 if bad else 0)
    write_map(ents, OUT)
    print(f"MAP WRITTEN: {len(ents)} files -> {OUT}")
