#!/usr/bin/env python3
"""Create read-only-rule cards for exact duplicate production methods."""

import argparse
import importlib.util
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
MAIN = ROOT / "app/src/main/java"
TEST = ROOT / "app/src/test/java"
RET_TYPES = {"String", "boolean", "int", "long"}


def load_script(name):
    path = Path(__file__).resolve().parent / name
    spec = importlib.util.spec_from_file_location(name[:-3], path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


VERIFY = load_script("verify_cards.py")


def parse_method(source, start):
    ob = source.index("{", start)
    index = ob
    depth = 0
    in_string = False
    in_char = False
    while index < len(source):
        char = source[index]
        if in_char:
            if char == "\\":
                index += 1
            elif char == "'":
                in_char = False
        elif in_string:
            if char == "\\":
                index += 1
            elif char == '"':
                in_string = False
        else:
            if char == '"':
                in_string = True
            elif char == "'":
                in_char = True
            elif char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                if depth == 0:
                    return source[start:index + 1], ob
        index += 1
    return None, -1


def params_info(raw):
    types, names = [], []
    for item in [part.strip() for part in raw.split(",") if part.strip()]:
        parts = item.replace("final ", "").strip().split()
        if len(parts) != 2 or parts[0] not in ("String", "boolean", "int", "long", "char"):
            return None, None
        types.append(parts[0])
        names.append(parts[1])
    return types, names


def body_key(body, names):
    token_map = {name: "P" + str(index) for index, name in enumerate(names)}
    tokens = re.findall(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[A-Za-z_$][\w$]*|\S', body)
    return tuple(token_map.get(token, token) for token in tokens)


def iter_methods(source, only_public):
    pattern = r"^    ((?:[\w<>\[\],]+\s+)+)(\w+)\(([^)]*)\)\s*\{"
    for match in re.finditer(pattern, source, re.M):
        modifiers = match.group(1).strip().split()
        if not modifiers or modifiers[-1] not in RET_TYPES:
            continue
        if only_public and ("public" not in modifiers or "static" in modifiers):
            continue
        ptypes, pnames = params_info(match.group(3))
        if ptypes is None or not (1 <= len(ptypes) <= 4):
            continue
        full, ob = parse_method(source, match.start())
        if not full:
            continue
        body = full[full.index("{") + 1:-1]
        if not (2 <= len(full.splitlines()) <= 80):
            continue
        yield {
            "full": full, "ob": ob, "body": body, "ret": modifiers[-1],
            "name": match.group(2), "ptypes": ptypes, "pnames": pnames,
            "sigHead": source[match.start():ob].rstrip(),
        }


def rule_test_paths(domain_rel, cls):
    main_rel = domain_rel.replace("app/src/main/java/", "", 1)
    test_rel = main_rel[:-len(cls + ".java")] + cls + "Test.java"
    return domain_rel, "app/src/test/java/" + test_rel


def write_card(card, card_dir):
    json_path = card_dir / (card["id"] + ".json")
    prompt_path = card_dir / (card["id"] + ".prompt.txt")
    card["promptRel"] = str(prompt_path)
    json_path.write_text(json.dumps(card, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    lines = [
        "Execute card " + card["id"] + ". Only edit this target Java file: " + str(ROOT / card["targetRel"]),
        "Read-only rule and test: " + str(ROOT / card["domainRel"]) + " and " + str(ROOT / card["testRel"]),
        "Do not edit rule classes, tests, prompts, scripts, or ledgers. Do not run Git or Gradle.",
        "Apply these exact edits with newString verbatim.",
        "Add each required import to the target once and use the short class name:",
        *["import " + fq + ";" for fq in card.get("imports", [])],
    ]
    for index, edit in enumerate(card["edits"], 1):
        lines.extend([
            "EDIT " + str(index) + " oldString:",
            "<<<OLD_" + str(index) + "_START",
            edit["oldString"],
            "OLD_" + str(index) + "_END>>>",
            "EDIT " + str(index) + " newString:",
            "<<<NEW_" + str(index) + "_START",
            edit["newString"],
            "NEW_" + str(index) + "_END>>>",
        ])
    command = "python3 .opencode/skills/local-refactor/scripts/verify_cards.py --card " + str(json_path)
    lines.extend([
        "",
        "Then run and record exit status:",
        command,
        "Repair only the target file if needed, at most twice. Do not edit the rule or test.",
        "Return before/after line counts, verification command, exit status, and unresolved errors.",
    ])
    prompt_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=24)
    parser.add_argument("--min-lines", type=int, default=1)
    parser.add_argument("--out", default="tmp/local-refactor/cards")
    args = parser.parse_args()
    card_dir = ROOT / args.out
    card_dir.mkdir(parents=True, exist_ok=True)
    dirty = {
        line[3:].strip().split(" -> ")[-1]
        for line in subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT, text=True).splitlines()
    }
    active_targets = set()
    sequence = 1
    for path in card_dir.glob("*.json"):
        try:
            card = json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            continue
        match = re.search(r"ru-(\d+)$", card.get("id", ""))
        if match:
            sequence = max(sequence, int(match.group(1)) + 1)
        if card.get("status") not in ("verified", "rejected", "restored"):
            active_targets.add(card.get("targetRel"))

    tracked = set(subprocess.check_output(["git", "ls-files", "--", "app/src/main/java"], cwd=ROOT, text=True).splitlines())
    rules = {}
    for path in sorted(MAIN.rglob("*Rules.java")):
        rel_path = path.relative_to(MAIN)
        if "io/github/abdurazaaqmohammed/domain/" not in str(rel_path):
            continue
        source = path.read_text(encoding="utf-8")
        if "defaultInstance" not in source:
            continue
        cls = path.stem
        package = str(rel_path.parent).replace("/", ".")
        domain_rel = "app/src/main/java/" + str(rel_path)
        if domain_rel not in tracked or domain_rel in dirty:
            continue
        _, test_rel = rule_test_paths(domain_rel, cls)
        test_file = ROOT / test_rel
        if not test_file.exists():
            continue
        for method in iter_methods(source, only_public=True):
            key = (method["ret"], tuple(method["ptypes"]), body_key(method["body"], method["pnames"]))
            rules.setdefault(key, []).append((cls, package, domain_rel, test_rel, method))
    # Prefer existing semantic packages over general scratch packages.
    for values in rules.values():
        values.sort(key=lambda item: ("/perf" in item[1], item[0]))

    targets = []
    for path in MAIN.rglob("*.java"):
        rel_path = str(path.relative_to(MAIN))
        if "io/github/abdurazaaqmohammed/domain/" in rel_path:
            continue
        rel = "app/src/main/java/" + rel_path
        if rel in dirty or rel in active_targets or "/ui/reader/" in rel or "Decoder.java" in rel:
            continue
        source = path.read_text(encoding="utf-8")
        if len(source.splitlines()) < args.min_lines:
            continue
        targets.append((rel, path, source))
    targets.sort(key=lambda item: -len(item[2].splitlines()))

    pair_cache = {}
    made = 0
    for rel, path, source in targets:
        if made >= args.count:
            break
        grouped = {}
        for method in iter_methods(source, only_public=False):
            key = (method["ret"], tuple(method["ptypes"]), body_key(method["body"], method["pnames"]))
            matches = rules.get(key)
            if not matches:
                continue
            chosen = None
            for candidate in matches:
                cls, package, domain_rel, test_rel, _ = candidate
                cache_key = (domain_rel, test_rel, cls)
                if cache_key not in pair_cache:
                    pair_cache[cache_key] = VERIFY.run_pair(ROOT / domain_rel, ROOT / test_rel, package, cls)
                if pair_cache[cache_key][0]:
                    chosen = candidate
                    break
            if chosen is None:
                continue
            cls, package, domain_rel, test_rel, rule_method = chosen
            conflict = re.search(r"^import\s+([\w.]+)\." + re.escape(cls) + r";", source, re.M)
            if conflict and conflict.group(0) != "import " + package + "." + cls + ";":
                continue
            new_string = (
                method["sigHead"] + " {\n        return " + cls + ".defaultInstance."
                + rule_method["name"] + "(" + ", ".join(method["pnames"]) + ");\n    }"
            )
            grouped.setdefault((cls, package, domain_rel, test_rel), []).append((method, new_string))
        if not grouped:
            continue
        group_key = max(grouped.keys(), key=lambda key: sum(
            len(item[0]["full"].splitlines()) - len(item[1].splitlines()) for item in grouped[key]
        ))
        items = grouped[group_key]
        edits = [{"oldString": item[0]["full"], "newString": item[1]} for item in items]
        saved = sum(len(item["oldString"].splitlines()) - len(item["newString"].splitlines()) for item in edits) - 1
        if saved < 1:
            continue
        cls, package, domain_rel, test_rel = group_key
        baseline = len(source.splitlines())
        card = {
            "id": "ru-" + str(sequence),
            "status": "prepared",
            "kind": "reuse",
            "package": package,
            "cls": cls,
            "imports": [package + "." + cls],
            "targetRel": rel,
            "domainRel": domain_rel,
            "testRel": test_rel,
            "baselineLines": baseline,
            "expectedLines": baseline - saved,
            "expectedSaved": saved,
            "methods": [],
            "edits": edits,
            "ownedPaths": [rel],
        }
        sequence += 1
        write_card(card, card_dir)
        made += 1
        print(card["id"], rel, "saved", saved, "methods", len(edits), "rule", cls)


if __name__ == "__main__":
    main()
