#!/usr/bin/env python3
"""Mirror zh-rCN translations into app/src/main/res/values-zh-rCN/.

The APK ships Chinese resources directly (values-zh-rCN/) so installs
show Chinese without downloading a language pack. The translations/
directory stays the single editing source: run this script before any
release build (build-release.sh does it automatically) and commit the
mirrored output.

Validation gates before any file is written:
- every key must exist in the English values/ side (subset check),
- format placeholders must match the English value exactly.

Exits non-zero without writing anything when a gate fails.
"""

import os
import re
import sys
import xml.etree.ElementTree as ET

ANDROID_NS = "http://schemas.android.com/apk/res/android"

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VALUES_DIR = os.path.join(ROOT, "app", "src", "main", "res", "values")
SRC_DIR = os.path.join(ROOT, "translations", "zh-rCN")
DST_DIR = os.path.join(ROOT, "app", "src", "main", "res", "values-zh-rCN")

PLACEHOLDER_RE = re.compile(r"%(?:\d+\$)?[-+ #0,(]*\d*(?:\.\d+)?[a-zA-Z%]")


def placeholders(text):
    return sorted(PLACEHOLDER_RE.findall(text or ""))


def parse_dir(path):
    """Return {name: (kind, element)} for strings, plurals and arrays.

    translations/ files carry a bare name= attribute (no android:
    namespace) while res/values/ files use the namespaced form; accept
    both.
    """
    items = {}
    for fname in sorted(os.listdir(path)):
        if not fname.endswith(".xml"):
            continue
        tree = ET.parse(os.path.join(path, fname))
        for el in tree.getroot():
            name = el.get(ANDROID_NS + "name")
            if name is None:
                name = el.get("name")
            if name is None:
                continue
            kind = "plurals" if el.tag == "plurals" else (
                "array" if el.tag == "string-array" else "string")
            items[name] = (kind, el, fname)
    return items


def signature(kind, el):
    """Comparable content signature: string value, plural items, array items."""
    if kind == "string":
        return ("".join(el.itertext()),)
    if kind == "plurals":
        return tuple(sorted(
            (i.get("quantity"), "".join(i.itertext()))
            for i in el if i.tag == "item"))
    return tuple("".join(i.itertext()) for i in el if i.tag == "item")


def main():
    english = parse_dir(VALUES_DIR)
    chinese = parse_dir(SRC_DIR)

    errors = []
    for name, (kind, el, fname) in chinese.items():
        base = english.get(name)
        if base is None:
            errors.append(f"{fname}: key '{name}' has no English base")
            continue
        bkind, bel, _ = base
        if bkind != kind:
            errors.append(f"{fname}: key '{name}' is {kind}, English side is {bkind}")
            continue
        if kind == "plurals":
            # Quantities may legitimately differ (CLDR: zh only needs
            # "other"); compare per quantity for the ones both sides have.
            zh_items = {i.get("quantity"): "".join(i.itertext())
                        for i in el if i.tag == "item"}
            en_items = {i.get("quantity"): "".join(i.itertext())
                        for i in bel if i.tag == "item"}
            for q, zh_text in zh_items.items():
                if q in en_items and placeholders(zh_text) != placeholders(en_items[q]):
                    errors.append(
                        f"{fname}: plurals '{name}' quantity '{q}' "
                        f"placeholders differ from English")
        elif placeholders("".join(el.itertext())) != placeholders("".join(bel.itertext())):
            errors.append(f"{fname}: key '{name}' placeholders differ from English")

    if errors:
        for line in errors:
            print("ERROR:", line, file=sys.stderr)
        sys.exit(1)

    # Group keys by source file so the mirror keeps the per-feature split.
    chinese_by_file = {}
    for name, (kind, el, fname) in chinese.items():
        chinese_by_file.setdefault(fname, []).append(name)

    written = []
    for fname, names in sorted(chinese_by_file.items()):
        root = ET.Element("resources")
        for name in sorted(names):
            kind, el, _ = chinese[name]
            root.append(el)
        dst_path = os.path.join(DST_DIR, fname)
        with open(dst_path, "w", encoding="utf-8") as fh:
            fh.write('<?xml version="1.0" encoding="utf-8"?>\n')
            fh.write(ET.tostring(root, encoding="unicode"))
            fh.write("\n")
        written.append((dst_path, len(names)))

    # Remove stale mirrors no longer produced by the source dir.
    for fname in sorted(os.listdir(DST_DIR)):
        if fname.endswith(".xml") and fname not in chinese_by_file:
            os.remove(os.path.join(DST_DIR, fname))
            written.append((os.path.join(DST_DIR, fname), "removed"))

    total = sum(n for _, n in written if isinstance(n, int))
    for path, n in written:
        print(f"  {path}: {n}")
    print(f"mirrored {total} keys into {DST_DIR}")


if __name__ == "__main__":
    main()
