#!/usr/bin/env python3
"""Check Markdown prose against the project ASD-STE100 sentence limit.

Usage: python tools/check-ste100.py FILE.md [FILE.md ...]
Exit 1 if any sentence has more than 20 words.
Code fences, headings, and table rows are exempt.
"""
import re
import sys

LIMIT = 20
WORD = re.compile(r"[A-Za-z0-9]+(?:[-'][A-Za-z0-9]+)*")


def prose_lines(text):
    in_fence = False
    buf = []
    start = 0
    for number, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if line.startswith("```"):
            in_fence = not in_fence
            continue
        if in_fence or not line or line.startswith("#") or line.startswith("|") or line.startswith("---"):
            if buf:
                yield start, " ".join(buf)
                buf = []
            continue
        if re.match(r"(\d+\.|[-*+])\s+", line) and buf:
            yield start, " ".join(buf)
            buf = []
            start = number
        line = re.sub(r"^\d+\.\s+", "", line)
        line = re.sub(r"^[-*+]\s+", "", line)
        line = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", line)
        if not buf:
            start = number
        buf.append(line)
    if buf:
        yield start, " ".join(buf)


def main(argv):
    failures = 0
    for path in argv[1:]:
        with open(path, encoding="utf-8") as handle:
            text = handle.read()
        for line_no, paragraph in prose_lines(text):
            for sentence in re.split(r"(?<=[.!?])\s+", paragraph):
                words = WORD.findall(sentence)
                if len(words) > LIMIT:
                    failures += 1
                    print(f"{path}:{line_no}: {len(words)} words: {sentence.strip()}")
    if failures:
        print(f"FAIL: {failures} sentence(s) exceed {LIMIT} words.")
        return 1
    print("OK: no sentence exceeds 20 words.")
    return 0


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("Usage: python tools/check-ste100.py FILE.md [FILE.md ...]")
        sys.exit(2)
    sys.exit(main(sys.argv))
