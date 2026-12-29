#!/usr/bin/env python3
"""Generate verified medium cards from legacy files above 600 lines."""

import argparse
import base64
import itertools
import json
import re
import shutil
import subprocess
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
MAIN = ROOT / "app/src/main/java"
PKG = "io.github.abdurazaaqmohammed.domain.rules"
SKILL_VERIFY = ".opencode/skills/local-refactor/scripts/verify_cards.py"
EXCLUDE_FILES = {
    "io/github/abdurazaaqmohammed/ui/main/MainFilesArrayAdapter.java",
    "io/github/abdurazaaqmohammed/ui/apk/APKExtractorActivity.java",
    "io/github/abdurazaaqmohammed/ui/system/shell/CommandShellActivity.java",
}
BAD_TOKENS = re.compile(
    r"R\.|Context|ServiceLocator|io\.github|Rules\b|android\.|File\b|Thread|Handler|Toast|"
    r"\bLog\.|shortcut|Prefs?\b|getSharedPreferences"
)
BARE_ALLOWED = {"if", "for", "while", "switch", "catch", "return"}
BAD_CLASS_PARTS = (
    "Impl", "ClassTree", "ArscData", "HexUndoHistory", "PagedTextFile",
    "EditorSession", "EditorDocument",
)
IMPORTS = (
    "import java.math.*;\nimport java.nio.charset.*;\nimport java.util.*;\nimport java.util.regex.*;\n"
)
VALS = {
    "String": ['""', '"a"', '"abc"', '"a,b"', '"/x/y/"', '" 42 "', '"0x1F"', '"true"', '"zh-CN"', '"  "'],
    "int": ["0", "1", "-1", "10", "255", "-16"],
    "long": ["0L", "1L", "-1L", "100L", "1024L"],
    "boolean": ["true", "false"],
    "char": ["'a'", "'0'", "','", "'/'"],
}


def run(cmd, cwd=None, timeout=30):
    return subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, timeout=timeout)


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


def jesc(value):
    out = []
    for char in value:
        code = ord(char)
        if char == "\\":
            out.append("\\\\")
        elif char == '"':
            out.append('\\"')
        elif char == "\n":
            out.append("\\n")
        elif char == "\r":
            out.append("\\r")
        elif char == "\t":
            out.append("\\t")
        elif code < 32 or code > 126:
            return None
        else:
            out.append(char)
    return "".join(out)


def assertions_for(results, combos, ret, name):
    out = []
    for index, value in sorted(results.items()):
        argstr = ", ".join(combos[index])
        call = "r." + name + "(" + argstr + ")"
        if value is None:
            out.append("assertNull(" + call + ");")
        elif ret == "boolean":
            if value not in ("true", "false"):
                continue
            out.append(("assertTrue(" if value == "true" else "assertFalse(") + call + ");")
        elif ret == "int":
            if re.match(r"^-?\d+$", value):
                out.append("assertEquals(" + value + ", " + call + ");")
        elif ret == "long":
            if re.match(r"^-?\d+$", value):
                out.append("assertEquals(" + value + "L, " + call + ");")
        else:
            esc = jesc(value)
            if esc is not None:
                out.append('assertEquals("' + esc + '", ' + call + ");")
    return out[:12]


def probe_file(rel, candidates):
    work_root = ROOT / "tmp/local-refactor/work"
    work_root.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="probe-", dir=work_root) as tmp_name:
        tmp = Path(tmp_name)
        pkg_name = "p" + str(abs(hash((rel, len(candidates)))) % 100000000)
        pkg_dir = tmp / pkg_name
        pkg_dir.mkdir()
        package_stmt = "package " + pkg_name + ";\n" + IMPORTS
        for index, candidate in enumerate(candidates):
            cls = "T" + str(index)
            candidate["probeCls"] = cls
            source = package_stmt + "public class " + cls + " {\n" + candidate["publicMethod"] + "\n}\n"
            (pkg_dir / (cls + ".java")).write_text(source, encoding="utf-8")
        classes = tmp / "classes"
        classes.mkdir()
        active = list(range(len(candidates)))
        for _ in range(4):
            files = [str(pkg_dir / ("T" + str(i) + ".java")) for i in active]
            compiled = run(["javac", "-encoding", "UTF-8", "-d", str(classes)] + files, timeout=45)
            if compiled.returncode == 0:
                break
            bad = {int(x) for x in re.findall(r"T(\d+)\.java:", compiled.stderr)}
            remaining = [i for i in active if i not in bad]
            if len(remaining) == len(active):
                return {}
            active = remaining
        else:
            return {}
        calls = []
        combos_by_index = {}
        for index in active:
            candidate = candidates[index]
            combos = list(itertools.islice(itertools.product(*[VALS[t] for t in candidate["ptypes"]]), 24))
            combos_by_index[index] = combos
            for ci, combo in enumerate(combos):
                call = "new " + candidate["probeCls"] + "()." + candidate["name"] + "(" + ", ".join(combo) + ")"
                calls.append(
                    "        try { Object v = " + call + "; String s = v == null ? null : String.valueOf(v); "
                    "String e = s == null ? null : java.util.Base64.getEncoder().encodeToString("
                    "s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); System.out.println(\"R" + str(index)
                    + "_" + str(ci) + "=\" + (e == null ? \"NULL\" : e)); } catch (Throwable ignored) {}\n"
                )
        probe_source = package_stmt + "public class Probe {\n    public static void main(String[] args) {\n"
        probe_source += "".join(calls) + "    }\n}\n"
        (pkg_dir / "Probe.java").write_text(probe_source, encoding="utf-8")
        probe_file_path = str(pkg_dir / "Probe.java")
        compiled = run(["javac", "-encoding", "UTF-8", "-cp", str(classes), "-d", str(classes), probe_file_path], timeout=45)
        if compiled.returncode != 0:
            return {}
        try:
            tested = run(["java", "-cp", str(classes), pkg_name + ".Probe"], timeout=20)
        except subprocess.TimeoutExpired:
            return {}
        raw = {}
        for line in tested.stdout.splitlines():
            if "=" not in line or not line.startswith("R"):
                continue
            key, value = line.split("=", 1)
            parts = key[1:].split("_")
            if len(parts) != 2:
                continue
            index, ci = int(parts[0]), int(parts[1])
            if value == "NULL":
                decoded = None
            else:
                try:
                    decoded = base64.b64decode(value).decode("utf-8")
                except Exception:
                    continue
            raw.setdefault(index, {})[ci] = decoded
        result = {}
        for index, values in raw.items():
            combo_values = combos_by_index[index]
            selected = [(ci, combo_values[ci], values[ci]) for ci in sorted(values.keys())]
            # Rebuild assertion text from the probe values.
            fake_results = {ci: item[2] for ci, item in enumerate(selected)}
            combos = [item[1] for item in selected]
            candidate = candidates[index]
            asserts = assertions_for(fake_results, combos, candidate["ret"], candidate["name"])
            # Only keep assertions whose indices correspond to contiguous probe results when possible.
            if len(asserts) >= 3:
                candidate["asserts"] = asserts
                result[index] = candidate
        return result


def line_count(text):
    return len(text.splitlines())


def build_prompt(card, card_path):
    verify_cmd = "python3 " + SKILL_VERIFY + " --card " + str(card_path)
    lines = [
        "Execute this one card only. Do not run Git or Gradle commands.",
        "Read the target file if needed. Preserve every listed body verbatim.",
        "Do not edit this prompt, the card JSON, scripts, or ledgers.",
        "",
        "Owned paths:",
        *["- " + str(ROOT / rel) for rel in card["ownedPaths"]],
        "",
        "STEP 1. Write the domain file with exact content below.",
        "Path: " + str(ROOT / card["domainRel"]),
        "<<<DOMAIN_START",
        card["domainContent"].rstrip("\n"),
        "DOMAIN_END>>>",
        "",
        "STEP 2. Write the test file with exact content below.",
        "Path: " + str(ROOT / card["testRel"]),
        "<<<TEST_START",
        card["testContent"].rstrip("\n"),
        "TEST_END>>>",
        "",
        "STEP 3. Apply each exact edit to the target file.",
        "Target: " + str(ROOT / card["targetRel"]),
    ]
    for index, edit in enumerate(card["edits"], 1):
        lines.extend([
            "EDIT " + str(index),
            "<<<OLD_" + str(index) + "_START",
            edit["oldString"],
            "OLD_" + str(index) + "_END>>>",
            "<<<NEW_" + str(index) + "_START",
            edit["newString"],
            "NEW_" + str(index) + "_END>>>",
        ])
    lines.extend([
        "",
        "STEP 4. Run this verification command and record its exit status:",
        verify_cmd,
        "If it fails, repair only owned Java files and run it again.",
        "Do not change method bodies or assertion expectations to force a pass.",
        "Stop after two failed repair attempts.",
        "Return target lines, saved lines, command, exit status, and remaining errors.",
    ])
    return "\n".join(lines) + "\n"


def make_group(rel, path, candidates, baseline_lines, reserved, out_dir, sequence):
    stem = path.stem
    cls = stem + "DomainRules"
    suffix = 2
    while cls in reserved or (MAIN / ("io/github/abdurazaaqmohammed/domain/rules/" + cls + ".java")).exists():
        cls = stem + "DomainRules" + str(suffix)
        suffix += 1
    chosen = []
    saved = 0
    projected = 12
    for candidate in sorted(candidates, key=lambda item: -item["methodLines"]):
        new_method = (
            candidate["sigHead"].rstrip() + " {\n        return " + PKG + "." + cls + ".defaultInstance."
            + candidate["name"] + "(" + ", ".join(candidate["pnames"]) + ");\n    }"
        )
        candidate["newMethod"] = new_method
        reduction = candidate["methodLines"] - line_count(new_method)
        if reduction < 3 or len(chosen) >= 8:
            continue
        if projected + candidate["methodLines"] > 540:
            continue
        chosen.append(candidate)
        saved += reduction
        projected += candidate["methodLines"]
        if saved >= 120 and len(chosen) >= 3:
            break
    if not chosen or saved < 18:
        return None
    if len(chosen) == 1 and saved < 20:
        return None
    method_text = "\n\n".join(item["publicMethod"] for item in chosen)
    domain_content = (
        "package " + PKG + ";\n\n" + IMPORTS + "\npublic final class " + cls + " {\n"
        + "    public static final " + cls + " defaultInstance = new " + cls + "();\n\n"
        + "    private " + cls + "() {}\n\n" + method_text + "\n}\n"
    )
    all_asserts = []
    for item in chosen:
        all_asserts.extend(item["asserts"])
    chunks = [all_asserts[i:i + 24] for i in range(0, len(all_asserts), 24)]
    test_methods = []
    for index, chunk in enumerate(chunks):
        body = "\n".join("        " + item for item in chunk)
        test_methods.append("    @Test\n    public void cases" + str(index) + "() {\n" + body + "\n    }")
    test_content = (
        "package " + PKG + ";\n\n"
        + "import static org.junit.Assert.assertEquals;\nimport static org.junit.Assert.assertFalse;\n"
        + "import static org.junit.Assert.assertNull;\nimport static org.junit.Assert.assertTrue;\n\n"
        + "import org.junit.Test;\n\npublic class " + cls + "Test {\n"
        + "    private final " + cls + " r = " + cls + ".defaultInstance;\n\n"
        + "\n\n".join(test_methods) + "\n}\n"
    )
    if line_count(domain_content) > 600 or line_count(test_content) > 600:
        return None
    domain_rel = "app/src/main/java/io/github/abdurazaaqmohammed/domain/rules/" + cls + ".java"
    test_rel = "app/src/test/java/io/github/abdurazaaqmohammed/domain/rules/" + cls + "Test.java"
    # Verify the combined class and tests before issuing a card.
    with tempfile.TemporaryDirectory(prefix="group-", dir=ROOT / "tmp/local-refactor/work") as tmp_name:
        tmp = Path(tmp_name)
        domain_file = tmp / (cls + ".java")
        test_file = tmp / (cls + "Test.java")
        domain_file.write_text(domain_content, encoding="utf-8")
        test_file.write_text(test_content, encoding="utf-8")
        from importlib.machinery import SourceFileLoader
        verifier = SourceFileLoader("local_verifier", str(ROOT / ".opencode/skills/local-refactor/scripts/verify_cards.py")).load_module()
        junit, hamcrest = verifier.find_jars()
        compiled = run([
            "javac", "-encoding", "UTF-8", "-cp", junit + ":" + hamcrest,
            "-d", str(tmp / "classes"), str(domain_file), str(test_file),
        ], timeout=60)
        if compiled.returncode != 0:
            return None
        tested = run([
            "java", "-cp", str(tmp / "classes") + ":" + junit + ":" + hamcrest,
            "org.junit.runner.JUnitCore", PKG + "." + cls + "Test",
        ], timeout=60)
        if tested.returncode != 0 or "OK (" not in tested.stdout:
            return None
    expected_lines = baseline_lines - saved
    card = {
        "id": "mr-" + str(sequence),
        "status": "prepared",
        "package": PKG,
        "cls": cls,
        "targetRel": rel,
        "domainRel": domain_rel,
        "testRel": test_rel,
        "domainContent": domain_content,
        "testContent": test_content,
        "baselineLines": baseline_lines,
        "expectedLines": expected_lines,
        "expectedSaved": saved,
        "methods": [
            {"name": item["name"], "body": item["body"], "publicMethod": item["publicMethod"]}
            for item in chosen
        ],
        "edits": [{"oldString": item["full"], "newString": item["newMethod"]} for item in chosen],
        "ownedPaths": [rel, domain_rel, test_rel],
    }
    json_path = out_dir / (card["id"] + ".json")
    prompt_path = out_dir / (card["id"] + ".prompt.txt")
    card["promptRel"] = str(prompt_path.relative_to(ROOT))
    json_path.write_text(json.dumps(card, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    prompt_path.write_text(build_prompt(card, json_path), encoding="utf-8")
    reserved.add(cls)
    return card


def file_candidates(rel, source):
    found = []
    used_methods = set()
    for match in re.finditer(r"^    private static (String|boolean|int|long) (\w+)\(([^)]*)\) \{", source, re.M):
        ret, name, params = match.group(1), match.group(2), match.group(3).strip()
        if name in used_methods:
            continue
        ptypes, pnames = [], []
        ok = True
        raw_params = [item.strip() for item in params.split(",") if item.strip()]
        if not (1 <= len(raw_params) <= 3):
            continue
        for raw in raw_params:
            parts = raw.replace("final ", "").strip().split()
            if len(parts) != 2 or parts[0] not in VALS:
                ok = False
                break
            ptypes.append(parts[0])
            pnames.append(parts[1])
        if not ok:
            continue
        full, ob = parse_method(source, match.start())
        if not full:
            continue
        body = full[full.index("{") + 1:-1]
        method_lines = line_count(full)
        if not (4 <= method_lines <= 100) or BAD_TOKENS.search(body):
            continue
        if re.search(r"(?<![\w.])" + re.escape(name) + r"\s*\(", body):
            continue
        bare = set(re.findall(r"(?<![\w.])([a-zA-Z]\w*)\s*\(", body))
        if any(item not in BARE_ALLOWED for item in bare):
            continue
        old_line = source[:match.start()].count("\n") + 1
        pre = "\n".join(source.split("\n")[max(0, old_line - 3):old_line - 1])
        if "shortcut" in pre or source.count(full) != 1:
            continue
        used_methods.add(name)
        found.append({
            "full": full, "body": body, "methodLines": method_lines,
            "publicMethod": full.replace("private static ", "public ", 1),
            "sigHead": source[match.start():ob], "ret": ret, "name": name,
            "ptypes": ptypes, "pnames": pnames,
        })
        if len(found) >= 24:
            break
    return found


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--count", type=int, default=12)
    parser.add_argument("--out", default="tmp/local-refactor/cards")
    args = parser.parse_args()
    out_dir = ROOT / args.out
    out_dir.mkdir(parents=True, exist_ok=True)
    work_dir = ROOT / "tmp/local-refactor/work"
    work_dir.mkdir(parents=True, exist_ok=True)
    dirty_out = run(["git", "status", "--porcelain"], cwd=ROOT).stdout
    dirty = set()
    for line in dirty_out.splitlines():
        path = line[3:].strip()
        if " -> " in path:
            path = path.split(" -> ")[1]
        dirty.add(path)
    active_targets = set()
    active_classes = set()
    sequence = 1
    for old_json in out_dir.glob("*.json"):
        try:
            card = json.loads(old_json.read_text(encoding="utf-8"))
        except Exception:
            continue
        match = re.search(r"mr-(\d+)$", card.get("id", ""))
        if match:
            sequence = max(sequence, int(match.group(1)) + 1)
        if card.get("status") not in ("verified", "rejected", "restored"):
            active_targets.add(card["targetRel"])
            active_classes.add(card.get("cls", ""))
    used_names = {path.stem for path in MAIN.rglob("*.java")} | active_classes
    files = []
    for path in MAIN.rglob("*.java"):
        rel_path = str(path.relative_to(MAIN))
        rel = "app/src/main/java/" + rel_path
        if (rel_path in EXCLUDE_FILES or rel in dirty or rel in active_targets
                or "/ui/reader/" in str(path) or "ArmDisasmDecoder" in rel or "Arm32DisasmDecoder" in rel):
            continue
        lines = line_count(path.read_text(encoding="utf-8", errors="replace"))
        if lines > 600:
            files.append((-lines, path, rel, lines))
    files.sort(key=lambda item: item[0])

    def prepare_one(item):
        _, path, rel, baseline_lines = item
        source = path.read_text(encoding="utf-8")
        basic = file_candidates(rel, source)
        if len(basic) < 2:
            return None
        verified = probe_file(rel, basic)
        candidates = [verified[i] for i in sorted(verified.keys())]
        return (rel, path, baseline_lines, candidates)

    cards = []
    # Process small groups concurrently. Class names are assigned sequentially below.
    with ThreadPoolExecutor(max_workers=8) as pool:
        for result in pool.map(prepare_one, files):
            if result is None:
                continue
            rel, path, baseline_lines, candidates = result
            if not candidates:
                continue
            # Reserve class names inside the single-threaded collector.
            card = make_group(rel, path, candidates, baseline_lines, used_names, out_dir, sequence)
            if card is not None:
                sequence += 1
                cards.append(card)
                print(card["id"] + " " + rel + " " + str(baseline_lines) + "->" + str(card["expectedLines"])
                      + " (-" + str(card["expectedSaved"]) + ") methods=" + str(len(card["methods"])))
                if len(cards) >= args.count:
                    break
    print("GENERATED " + str(len(cards)) + " cards in " + str(out_dir))


if __name__ == "__main__":
    main()
