#!/usr/bin/env python3
"""Translate missing locale strings with the Google Translate web endpoint.

The script keeps Android escapes, XML tags, URLs, string references, line
breaks and the product name behind bracket tokens. Format specifiers stay
raw because the endpoint preserves them and keeps their grammar position.
"""

import argparse
import concurrent.futures
import json
import os
import re
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mp_strings import parse_values, encode_android_string, ANDROID_NS

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE_DIR = os.path.join(ROOT, "app", "src", "main", "res", "values")
TRANS_DIR = os.path.join(ROOT, "translations")
CACHE_PATH = os.path.join(tempfile.gettempdir(), "mp_translation_cache.json")

GOOGLE_LANG = {
    "ar": "ar", "de": "de", "es": "es", "fa": "fa", "fr": "fr", "hi": "hi",
    "in": "id", "it": "it", "ja": "ja", "ko": "ko", "pt": "pt", "ru": "ru",
    "th": "th", "tr": "tr", "uk": "uk", "vi": "vi", "zh-rCN": "zh-CN",
}

DISPLAY_ARRAYS = [
    "install_locations", "font_styles", "pref_magnifier_size_entries",
    "pref_capture_range_entries", "pref_capture_speed_entries",
    "line_spacing_entries", "native_re_tabs", "network_sftp_auth_options",
    "ftp_security_options",
]

FORMAT_TOKEN_RE = re.compile(r"%(?:\d+\$)?[-+ #0,(]*\d*(?:\.\d+)?[a-zA-Z%]")
ENDPOINT = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=en&dt=t&tl="

RATE_LOCK = threading.Lock()
NEXT_ALLOWED = 0.0


def format_tokens(text):
    return sorted(FORMAT_TOKEN_RE.findall(text or ""))


def mask_text(text):
    """Replace protected fragments with bracket tokens."""
    prefix = "ZXQ" if "ZXQ" not in text else "QZP"
    tokens = []
    masked = text

    def add(match):
        tokens.append(match.group(0))
        return f"[{prefix}{len(tokens) - 1}QXZ]"

    patterns = [
        r"\\(?:u[0-9a-fA-F]{4}|.)",
        r"<[^>]+>",
        r"https?://[^\s<>\"']+",
        r"@(?:string|array|plurals)/[A-Za-z0-9_]+",
        r"MP Manager",
        r"\n",
    ]
    for pat in patterns:
        masked = re.sub(pat, add, masked)
    used = sorted({int(i) for i in re.findall(rf"\[{prefix}(\d+)QXZ\]", masked)})
    token_map = {i: tokens[i] for i in used}
    return masked, token_map, prefix


def unmask_text(text, token_map, prefix):
    for i in token_map:
        if f"[{prefix}{i}QXZ]" not in text:
            return None
    out = re.sub(
        rf"\[{prefix}(\d+)QXZ\]",
        lambda m: token_map.get(int(m.group(1)), m.group(0)),
        text,
    )
    if re.search(rf"{prefix}\d+QXZ", out):
        return None
    return out


def clean_translation(restored, source):
    restored = restored.strip()
    if (len(restored) >= 2 and restored[0] in '"\u201c' and restored[-1] in '"\u201d'
            and not source.startswith('"') and not source.endswith('"')):
        restored = restored[1:-1].strip()
    return restored


def wait_rate_limit():
    global NEXT_ALLOWED
    with RATE_LOCK:
        now = time.monotonic()
        if now < NEXT_ALLOWED:
            time.sleep(NEXT_ALLOWED - now)


def mark_rate_limited(seconds):
    global NEXT_ALLOWED
    with RATE_LOCK:
        NEXT_ALLOWED = max(NEXT_ALLOWED, time.monotonic() + seconds)


def translate_batch_api(texts, tl, retries=6):
    """Send several q parameters. The endpoint returns one item per q."""
    url = ENDPOINT + tl + "&" + "&".join(
        "q=" + urllib.parse.quote(text) for text in texts
    )
    last = None
    for attempt in range(retries):
        wait_rate_limit()
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
            with urllib.request.urlopen(req, timeout=40) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            if isinstance(data, str):
                data = [data]
            if not isinstance(data, list) or len(data) != len(texts):
                raise ValueError(f"unexpected response shape: {type(data).__name__}")
            out = []
            for item in data:
                if isinstance(item, list):
                    item = "".join(str(x) for x in item if isinstance(x, str))
                if not isinstance(item, str):
                    raise ValueError("non-string translation item")
                out.append(item)
            return out
        except urllib.error.HTTPError as exc:
            last = exc
            if exc.code in (429, 503):
                mark_rate_limited(8 * (attempt + 1))
            else:
                time.sleep(1.5 * (attempt + 1))
        except Exception as exc:  # noqa: BLE001
            last = exc
            time.sleep(1.5 * (attempt + 1))
    raise last


def translate_line(stripped, tl):
    masked, token_map, prefix = mask_text(stripped)
    if not re.search(r"[A-Za-z\u00C0-\u024F]", re.sub(rf"\[{prefix}\d+QXZ\]", "", masked)):
        return stripped
    last_error = None
    for attempt in range(4):
        try:
            raw = translate_batch_api([masked], tl)[0]
            restored = unmask_text(raw, token_map, prefix)
            if restored is None:
                raise ValueError("token mismatch")
            restored = clean_translation(restored, stripped)
            if not restored:
                raise ValueError("empty translation")
            if format_tokens(restored) != format_tokens(stripped):
                raise ValueError("format token mismatch")
            return restored
        except Exception as exc:  # noqa: BLE001
            last_error = exc
            if "empty translation" in str(exc) or "token mismatch" in str(exc):
                mark_rate_limited(2 * (attempt + 1))
                continue
            break
    raise last_error


def translate_one(text, tl, cache, lock):
    key = (tl, text)
    with lock:
        if key in cache:
            return cache[key]
    stripped = text.strip()
    if not stripped:
        return text
    lead = text[:len(text) - len(text.lstrip())]
    trail = text[len(text.rstrip()):]
    try:
        result = lead + translate_line(stripped, tl) + trail
    except Exception as exc:  # noqa: BLE001
        if "\n" in stripped:
            try:
                parts = []
                for line in stripped.split("\n"):
                    parts.append(translate_line(line, tl) if line.strip() else "")
                result = lead + "\n".join(parts) + trail
            except Exception as exc2:  # noqa: BLE001
                print(f"  ! failed [{tl}] {text[:60]!r}: {exc2}", file=sys.stderr)
                result = None
        else:
            print(f"  ! failed [{tl}] {text[:60]!r}: {exc}", file=sys.stderr)
            result = None
    if result is not None:
        with lock:
            cache[key] = result
    return result


def translate_batch(texts, tl, cache, lock):
    results = [None] * len(texts)
    pending = []
    for i, text in enumerate(texts):
        key = (tl, text)
        with lock:
            cached = cache.get(key)
            if cached:
                results[i] = cached
            else:
                pending.append((i, text))
    if not pending:
        return results

    batches = []
    cur = []
    cur_len = 0
    for idx, text in pending:
        length = len(text) + 20
        if cur and (len(cur) >= 20 or cur_len + length > 2400):
            batches.append(cur)
            cur = []
            cur_len = 0
        cur.append((idx, text))
        cur_len += length
    if cur:
        batches.append(cur)

    def handle(batch):
        if len(batch) == 1:
            idx, text = batch[0]
            results[idx] = translate_one(text, tl, cache, lock)
            return
        prepared = []
        for idx, text in batch:
            stripped = text.strip()
            if not stripped:
                results[idx] = text
                continue
            lead = text[:len(text) - len(text.lstrip())]
            trail = text[len(text.rstrip()):]
            masked, token_map, prefix = mask_text(stripped)
            if not re.search(r"[A-Za-z\u00C0-\u024F]", re.sub(rf"\[{prefix}\d+QXZ\]", "", masked)):
                results[idx] = text
                continue
            prepared.append((idx, text, masked, token_map, prefix, lead, trail, stripped))
        if not prepared:
            return
        if len(prepared) == 1:
            idx, text, masked, token_map, prefix, lead, trail, stripped = prepared[0]
            try:
                raw = translate_batch_api([masked], tl)[0]
                restored = unmask_text(raw, token_map, prefix)
                if restored is None:
                    raise ValueError("token mismatch")
                restored = clean_translation(restored, stripped)
                if not restored or format_tokens(restored) != format_tokens(stripped):
                    raise ValueError("format mismatch")
                results[idx] = lead + restored + trail
                with lock:
                    cache[(tl, text)] = results[idx]
            except Exception:  # noqa: BLE001
                results[idx] = translate_one(text, tl, cache, lock)
            return
        try:
            raws = translate_batch_api([p[2] for p in prepared], tl)
        except Exception as exc:  # noqa: BLE001
            print(f"  ! batch error [{tl}]: {exc}", file=sys.stderr)
            mid = len(batch) // 2
            if mid > 0:
                handle(batch[:mid])
                handle(batch[mid:])
            else:
                handle(batch)
            return
        failed = []
        for (idx, text, masked, token_map, prefix, lead, trail, stripped), raw in zip(prepared, raws):
            restored = unmask_text(raw, token_map, prefix)
            if restored is None:
                failed.append((idx, text))
                continue
            restored = clean_translation(restored, stripped)
            if not restored or format_tokens(restored) != format_tokens(stripped):
                failed.append((idx, text))
                continue
            results[idx] = lead + restored + trail
            with lock:
                cache[(tl, text)] = results[idx]
        for idx, text in failed:
            results[idx] = translate_one(text, tl, cache, lock)

    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        list(pool.map(handle, batches))
    return results


def insert_before_close(path, snippet, header):
    if os.path.exists(path):
        text = open(path, encoding="utf-8").read()
    else:
        text = header
    idx = text.rfind("</resources>")
    if idx < 0:
        raise ValueError(f"no </resources> in {path}")
    before = text[:idx].rstrip()
    if before and not before.endswith("\n"):
        before += "\n"
    new_text = before + snippet + "\n</resources>\n"
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(new_text)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--locales", nargs="*", default=None)
    parser.add_argument("--exclude", nargs="*", default=["zh-rCN"])
    args = parser.parse_args()

    base_meta = {}
    for path in sorted(os.listdir(BASE_DIR)):
        if not path.endswith(".xml"):
            continue
        root = ET.parse(os.path.join(BASE_DIR, path)).getroot()
        for child in root:
            tag = child.tag.split("}")[-1]
            name = child.get("name")
            if not name or tag not in ("string", "plurals", "string-array", "array"):
                continue
            base_meta[(tag, name)] = (child, path)

    base = parse_values(BASE_DIR)
    untranslatable = {
        name for (tag, name), (el, _) in base_meta.items()
        if el.get("translatable") == "false" or el.get(ANDROID_NS + "translatable") == "false"
    }

    cache = {}
    if os.path.exists(CACHE_PATH):
        try:
            raw_cache = json.load(open(CACHE_PATH, encoding="utf-8"))
            for tl, mapping in raw_cache.items():
                for text, tr in mapping.items():
                    if tr:
                        cache[(tl, text)] = tr
        except Exception:  # noqa: BLE001
            cache = {}
    lock = threading.Lock()

    locales = args.locales or sorted(
        d for d in os.listdir(TRANS_DIR) if os.path.isdir(os.path.join(TRANS_DIR, d))
    )
    locales = [l for l in locales if l not in set(args.exclude or [])]

    for pack in locales:
        loc_dir = os.path.join(TRANS_DIR, pack)
        loc = parse_values(loc_dir)
        tl = GOOGLE_LANG[pack]
        print(f"== {pack} ({tl})", flush=True)

        tm = {}
        for (tag, name), val in base.items():
            if tag != "string" or name in untranslatable:
                continue
            translated = loc.get((tag, name))
            if isinstance(translated, str) and translated != val and format_tokens(translated) == format_tokens(val):
                tm.setdefault(val, translated)

        missing_strings = []
        for (tag, name), val in base.items():
            if tag != "string" or name in untranslatable:
                continue
            if (tag, name) not in loc:
                missing_strings.append((name, val))

        to_translate = []
        resolved = {}
        for name, val in missing_strings:
            if val in tm:
                resolved[name] = tm[val]
            else:
                to_translate.append((name, val))
        unique_texts = list(dict.fromkeys(val for _, val in to_translate))
        print(f"  strings missing={len(missing_strings)} tm={len(resolved)} api_texts={len(unique_texts)}", flush=True)
        translated_list = translate_batch(unique_texts, tl, cache, lock) if unique_texts else []
        text_map = dict(zip(unique_texts, translated_list))
        for name, val in to_translate:
            tr = text_map.get(val)
            if tr:
                resolved[name] = tr

        if resolved:
            lines = []
            for name, val in missing_strings:
                if name in resolved:
                    lines.append(f'    <string name="{name}">{encode_android_string(resolved[name])}</string>')
            insert_before_close(
                os.path.join(loc_dir, "strings.xml"),
                "\n".join(lines),
                '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n',
            )
            print(f"  wrote {len(lines)} strings", flush=True)

        missing_plurals = []
        for (tag, name), forms in base.items():
            if tag != "plurals":
                continue
            if (tag, name) not in loc:
                missing_plurals.append((name, forms))
        if missing_plurals:
            texts = [text for _, forms in missing_plurals for text in forms.values()]
            unique = list(dict.fromkeys(texts))
            vals = translate_batch(unique, tl, cache, lock)
            vmap = dict(zip(unique, vals))
            blocks = []
            for name, forms in missing_plurals:
                items = []
                for q, text in forms.items():
                    tr = vmap.get(text)
                    if tr:
                        items.append(f'        <item quantity="{q}">{encode_android_string(tr)}</item>')
                if items:
                    blocks.append(f'    <plurals name="{name}">\n' + "\n".join(items) + "\n    </plurals>")
            if blocks:
                insert_before_close(
                    os.path.join(loc_dir, "strings.xml"),
                    "\n".join(blocks),
                    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n',
                )
                print(f"  wrote {len(blocks)} plurals", flush=True)

        array_blocks = []
        for name in DISPLAY_ARRAYS:
            base_arr = base.get(("string-array", name))
            if not isinstance(base_arr, list):
                continue
            if ("string-array", name) in loc or ("array", name) in loc:
                continue
            resolved_items = []
            api_items = []
            for item in base_arr:
                m = re.match(r"^@string/([A-Za-z0-9_]+)$", item)
                if m:
                    key = m.group(1)
                    resolved_items.append(loc.get(("string", key), base.get(("string", key), item)))
                else:
                    resolved_items.append(None)
                    api_items.append(item)
            if api_items:
                unique = list(dict.fromkeys(api_items))
                vals = translate_batch(unique, tl, cache, lock)
                vmap = dict(zip(unique, vals))
                for i, item in enumerate(resolved_items):
                    if item is None:
                        orig = base_arr[i]
                        resolved_items[i] = vmap.get(orig) or orig
            if resolved_items:
                lines = [f'    <string-array name="{name}">']
                for item in resolved_items:
                    lines.append(f"        <item>{encode_android_string(item)}</item>")
                lines.append("    </string-array>")
                array_blocks.append("\n".join(lines))
        if array_blocks:
            insert_before_close(
                os.path.join(loc_dir, "arrays.xml"),
                "\n\n".join(array_blocks),
                '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n',
            )
            print(f"  wrote {len(array_blocks)} arrays", flush=True)

        with lock:
            snapshot = {}
            for (lang, text), tr in cache.items():
                snapshot.setdefault(lang, {})[text] = tr
            json.dump(snapshot, open(CACHE_PATH, "w", encoding="utf-8"), ensure_ascii=False)
        print(f"  done {pack}", flush=True)


if __name__ == "__main__":
    main()
