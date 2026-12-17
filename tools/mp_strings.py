"""Shared helpers for Android string resources and downloadable language packs."""

import glob
import os
import re
import xml.etree.ElementTree as ET

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
RESOURCE_TAGS = ("string", "plurals", "string-array", "array", "integer-array")

_ESCAPE_RE = re.compile(r"\\(u[0-9a-fA-F]{4}|.)")


def decode_android_string(raw):
    """Decode Android XML string text into the runtime value aapt2 stores."""
    out = []
    quoted = False
    i = 0
    n = len(raw)
    while i < n:
        ch = raw[i]
        if ch == '"':
            quoted = not quoted
            i += 1
            continue
        if ch == "\\" and i + 1 < n:
            nxt = raw[i + 1]
            if nxt == "u" and i + 6 <= n and re.fullmatch(r"[0-9a-fA-F]{4}", raw[i + 2:i + 6]):
                out.append((raw[i + 2:i + 6], quoted))
                try:
                    out[-1] = (chr(int(raw[i + 2:i + 6], 16)), quoted)
                except ValueError:
                    pass
                i += 6
                continue
            mapping = {
                "n": "\n",
                "t": "\t",
                "r": "\r",
                "b": "\b",
                "f": "\f",
                "'": "'",
                '"': '"',
                "\\": "\\",
                "@": "@",
                "?": "?",
                " ": " ",
            }
            out.append((mapping.get(nxt, nxt), True))
            i += 2
            continue
        out.append((ch, quoted))
        i += 1
    # Unquoted leading/trailing whitespace is trimmed by aapt2.
    start = 0
    end = len(out)
    while start < end and not out[start][1] and out[start][0].isspace():
        start += 1
    while end > start and not out[end - 1][1] and out[end - 1][0].isspace():
        end -= 1
    return "".join(c for c, _ in out[start:end])


def encode_android_string(text):
    """Encode a runtime value as Android XML string content."""
    if text is None:
        text = ""
    escaped = []
    for ch in text:
        if ch == "\\":
            escaped.append("\\\\")
        elif ch == "\n":
            escaped.append("\\n")
        elif ch == "\t":
            escaped.append("\\t")
        elif ch == "\r":
            escaped.append("\\r")
        elif ch == "'":
            escaped.append("\\'")
        elif ch == '"':
            escaped.append('\\"')
        elif ch == "&":
            escaped.append("&amp;")
        elif ch == "<":
            escaped.append("&lt;")
        elif ch == ">":
            escaped.append("&gt;")
        else:
            escaped.append(ch)
    s = "".join(escaped)
    if text != text.strip() and text:
        s = '"' + s + '"'
    return s


def parse_dir(directory):
    """Return {(tag, name): value} for one values-like directory.

    Values:
      string -> str (runtime text)
      plurals -> {quantity: str}
      string-array/array -> [str, ...]
    """
    result = {}
    for path in sorted(glob.glob(os.path.join(directory, "*.xml"))):
        root = ET.parse(path).getroot()
        for child in root:
            tag = child.tag.split("}")[-1]
            name = child.get("name")
            if not name or tag not in RESOURCE_TAGS:
                continue
            if tag == "string":
                value = decode_android_string("".join(child.itertext()))
                result[(tag, name)] = (value, path, child)
            elif tag == "plurals":
                forms = {}
                for item in child:
                    q = item.get("quantity")
                    if q:
                        forms[q] = decode_android_string("".join(item.itertext()))
                result[(tag, name)] = (forms, path, child)
            elif tag in ("string-array", "array"):
                items = [decode_android_string("".join(item.itertext())) for item in child]
                result[(tag, name)] = (items, path, child)
    return result


def parse_values(directory):
    """Return {(tag, name): runtime value} without file metadata."""
    return {k: v[0] for k, v in parse_dir(directory).items()}


def base_values(res_values_dir):
    return parse_values(res_values_dir)
