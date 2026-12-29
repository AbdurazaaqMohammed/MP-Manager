#!/usr/bin/env python3
"""Verify one card without running Gradle or modifying source files."""

import argparse
import json
import os
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
JUNIT_FALLBACK = Path("/data/docker/overlay2/2721074783dafc5955af6c6db3bcff7bc523b0f4b59474b7edc59113c824fd18/diff/opt/hadoop/share/hadoop/common/lib/junit-4.11.jar")
HAMCREST_FALLBACK = Path("/data/docker/overlay2/2721074783dafc5955af6c6db3bcff7bc523b0f4b59474b7edc59113c824fd18/diff/opt/hadoop/share/hadoop/common/lib/hamcrest-core-1.3.jar")


def find_jars():
    junit = os.environ.get("JUNIT_JAR")
    hamcrest = os.environ.get("HAMCREST_JAR")
    if not junit:
        matches = list(Path.home().glob(".gradle/caches/modules-2/files-2.1/junit/junit/*/junit-*.jar"))
        junit = str(matches[0]) if matches else str(JUNIT_FALLBACK)
    if not hamcrest:
        matches = list(Path.home().glob(".gradle/caches/modules-2/files-2.1/org.hamcrest/hamcrest-core/*/hamcrest-core-*.jar"))
        hamcrest = str(matches[0]) if matches else str(HAMCREST_FALLBACK)
    return junit, hamcrest


def run_pair(domain_path, test_path, package, cls):
    junit, hamcrest = find_jars()
    with tempfile.TemporaryDirectory(prefix="local-refactor-", dir=ROOT / "tmp") as tmp:
        classes = Path(tmp) / "classes"
        classes.mkdir()
        compile_cmd = [
            "javac", "-encoding", "UTF-8", "-cp", junit + ":" + hamcrest,
            "-d", str(classes), str(domain_path), str(test_path),
        ]
        compiled = subprocess.run(compile_cmd, capture_output=True, text=True, timeout=60)
        if compiled.returncode != 0:
            return False, "javac exit " + str(compiled.returncode) + "\n" + compiled.stderr[-3000:]
        run_cmd = [
            "java", "-cp", str(classes) + ":" + junit + ":" + hamcrest,
            "org.junit.runner.JUnitCore", package + "." + cls + "Test",
        ]
        tested = subprocess.run(run_cmd, capture_output=True, text=True, timeout=60)
        summary = tested.stdout.strip()
        ok = tested.returncode == 0 and "OK (" in tested.stdout
        return ok, ("java exit " + str(tested.returncode) + "\n" + summary[-1500:])


def run_holder(edits, domain_path):
    junit, hamcrest = find_jars()
    android = Path("/opt/android-sdk/platforms/android-37.0/android.jar")
    with tempfile.TemporaryDirectory(prefix="holder-", dir=ROOT / "tmp") as tmp:
        holder = Path(tmp) / "Holder.java"
        holder.write_text("public class Holder {\n" + "\n".join(e["newString"] for e in edits) + "\n}\n", encoding="utf-8")
        cmd = ["javac", "-encoding", "UTF-8", "-cp", junit + ":" + hamcrest + ":" + str(android),
               "-d", str(Path(tmp) / "classes"), str(domain_path), str(holder)]
        result = subprocess.run(cmd, capture_output=True, text=True, timeout=60)
        if result.returncode != 0:
            return False, result.stderr[-3000:]
    return True, "OK"


def verify(card_path):
    card_path = Path(card_path).resolve()
    card = json.loads(card_path.read_text(encoding="utf-8"))
    errors = []
    target = ROOT / card["targetRel"]
    domain = ROOT / card["domainRel"]
    test = ROOT / card["testRel"]
    current_lines = 0
    if not target.exists():
        errors.append("missing target " + card["targetRel"])
    else:
        target_text = target.read_text(encoding="utf-8")
        current_lines = len(target_text.splitlines())
        for index, edit in enumerate(card["edits"], 1):
            if target_text.count(edit["newString"]) != 1:
                errors.append("delegation " + str(index) + " missing or not unique")
            if edit["oldString"] in target_text:
                errors.append("original method still present " + str(index))
            head = edit["newString"].split("return", 1)[0]
            if "{" not in head:
                errors.append("delegation signature missing brace " + str(index))
    for path in (domain, test):
        if not path.exists():
            errors.append("missing file " + str(path.relative_to(ROOT)))
            continue
        lines = path.read_text(encoding="utf-8").splitlines()
        if len(lines) > 600:
            errors.append("new file above 600 lines: " + path.name + " = " + str(len(lines)))
    if domain.exists():
        domain_text = domain.read_text(encoding="utf-8")
        for item in card["methods"]:
            if item["body"] not in domain_text:
                errors.append("method body changed: " + item["name"])
    tests_ok = False
    test_summary = "skipped"
    holder_ok = False
    if domain.exists():
        holder_ok, holder_summary = run_holder(card["edits"], domain)
        if not holder_ok:
            errors.append("delegation Holder compile failed: " + holder_summary)
    if domain.exists() and test.exists():
        tests_ok, test_summary = run_pair(domain, test, card["package"], card["cls"])
        if not tests_ok:
            errors.append("domain tests failed: " + test_summary)
    result = {
        "card": card["id"],
        "ok": not errors and tests_ok and holder_ok,
        "target": card["targetRel"],
        "beforeLines": card["baselineLines"],
        "afterLines": current_lines,
        "savedLines": card["baselineLines"] - current_lines,
        "testSummary": test_summary.splitlines()[-1] if test_summary else "",
        "errors": errors[:20],
    }
    print(json.dumps(result, ensure_ascii=False))
    return 0 if result["ok"] else 1


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--card", action="append", default=[])
    parser.add_argument("--dir")
    parser.add_argument("--mark", action="store_true", help="Mark passing cards as verified.")
    args = parser.parse_args()
    paths = list(args.card)
    if args.dir:
        for path in sorted(Path(args.dir).glob("*.json")):
            card = json.loads(path.read_text(encoding="utf-8"))
            if args.mark or card.get("status") != "verified":
                paths.append(str(path))
    if not paths:
        parser.error("provide --card or --dir with cards")
    exit_code = 0
    for path in paths:
        code = verify(path)
        exit_code = max(exit_code, code)
        if args.mark and code == 0:
            card_path = Path(path)
            card = json.loads(card_path.read_text(encoding="utf-8"))
            card["status"] = "verified"
            card_path.write_text(json.dumps(card, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    raise SystemExit(exit_code)


if __name__ == "__main__":
    main()
