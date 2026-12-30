#!/usr/bin/env python3
"""Build downloadable language pack JSON files from translations/ sources."""

import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mp_strings import parse_dir, parse_values, ANDROID_NS

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE_DIR = os.path.join(ROOT, "app", "src", "main", "res", "values")
TRANSLATIONS_DIR = os.path.join(ROOT, "translations")
OUT_DIR = os.path.join(ROOT, "language-packs")

PACK_FORMAT = 1
PACK_VERSION = 1

DISPLAY_ARRAYS = {
    "install_locations",
    "font_styles",
    "pref_magnifier_size_entries",
    "pref_capture_range_entries",
    "pref_capture_speed_entries",
    "line_spacing_entries",
    "native_re_tabs",
    "network_sftp_auth_options",
    "ftp_security_options",
}

FORMAT_TOKEN_RE = re.compile(r"%(?:\d+\$)?[-+ #0,(]*\d*(?:\.\d+)?[a-zA-Z%]")
STRING_REF_RE = re.compile(r"^@string/([A-Za-z0-9_]+)$")


def read_version_code():
    text = open(os.path.join(ROOT, "app", "build.gradle"), encoding="utf-8").read()
    m = re.search(r"\bversionCode\s+(\d+)", text)
    return int(m.group(1)) if m else 0


def format_tokens(text):
    return sorted(FORMAT_TOKEN_RE.findall(text or ""))


def main():
    base_meta = parse_dir(BASE_DIR)
    base = {k: v[0] for k, v in base_meta.items()}
    untranslatable = set()
    for (tag, name), (_, _, el) in base_meta.items():
        if el.get("translatable") == "false" or el.get(ANDROID_NS + "translatable") == "false":
            untranslatable.add(name)

    app_version = read_version_code()
    os.makedirs(OUT_DIR, exist_ok=True)
    packs = sorted(
        d for d in os.listdir(TRANSLATIONS_DIR)
        if os.path.isdir(os.path.join(TRANSLATIONS_DIR, d))
    )

    warnings = []
    total_size = 0
    for pack in packs:
        loc_dir = os.path.join(TRANSLATIONS_DIR, pack)
        loc = parse_values(loc_dir)
        strings = {}
        plurals = {}
        arrays = {}

        for (tag, name), val in loc.items():
            if name in untranslatable:
                continue
            if tag == "string":
                base_val = base.get(("string", name))
                if not isinstance(base_val, str):
                    warnings.append(f"{pack}: orphan string {name}")
                    continue
                if val == base_val:
                    continue
                if format_tokens(val) != format_tokens(base_val):
                    warnings.append(
                        f"{pack}: format mismatch {name}: {format_tokens(val)} != {format_tokens(base_val)}"
                    )
                    continue
                strings[name] = val
            elif tag == "plurals":
                base_forms = base.get(("plurals", name))
                if not isinstance(base_forms, dict):
                    warnings.append(f"{pack}: orphan plurals {name}")
                    continue
                forms = {}
                for q, text in val.items():
                    if text == base_forms.get(q):
                        continue
                    ref = base_forms.get(q) or base_forms.get("other") or ""
                    if format_tokens(text) != format_tokens(ref):
                        warnings.append(f"{pack}: plural format mismatch {name}[{q}]")
                        continue
                    forms[q] = text
                if forms:
                    plurals[name] = forms
            elif tag in ("string-array", "array"):
                if name not in DISPLAY_ARRAYS:
                    continue
                base_arr = base.get(("string-array", name))
                if not isinstance(base_arr, list) or len(base_arr) != len(val):
                    continue
                if val == base_arr:
                    continue
                arrays[name] = val

        # Arrays that reference @string entries resolve through translated strings.
        for name in DISPLAY_ARRAYS:
            if name in arrays:
                continue
            base_arr = base.get(("string-array", name))
            if not isinstance(base_arr, list):
                continue
            resolved = []
            changed = False
            for item in base_arr:
                m = STRING_REF_RE.match(item)
                if m:
                    key = m.group(1)
                    tr = strings.get(key, base.get(("string", key), item))
                    resolved.append(tr)
                    if tr != base.get(("string", key), item):
                        changed = True
                else:
                    resolved.append(item)
            if changed:
                arrays[name] = resolved

        payload = {
            "format": PACK_FORMAT,
            "locale": pack,
            "version": PACK_VERSION,
            "appVersionCode": app_version,
            "strings": strings,
            "plurals": plurals,
            "arrays": arrays,
        }
        out_path = os.path.join(OUT_DIR, pack + ".json")
        with open(out_path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(payload, f, ensure_ascii=False, separators=(",", ":"))
            f.write("\n")
        size = os.path.getsize(out_path)
        total_size += size
        print(f"{pack}: {len(strings)} strings, {len(plurals)} plurals, {len(arrays)} arrays, {size} bytes")

    if warnings:
        print("\nWarnings:", file=sys.stderr)
        for w in warnings:
            print("  " + w, file=sys.stderr)
    print(f"Total: {total_size} bytes")


if __name__ == "__main__":
    main()
