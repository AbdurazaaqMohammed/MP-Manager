#!/usr/bin/env python3
"""Audit MP Manager layouts and first-party Java code against the UI design system.

Usage:
  python3 tools/check-ui-system.py
  python3 tools/check-ui-system.py --strict
  python3 tools/check-ui-system.py --files path1 path2 ...
  python3 tools/check-ui-system.py --json
  python3 tools/check-ui-system.py --include-vendored
"""
import argparse
import collections
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES_DIR = ROOT / "mp-ui" / "src" / "main" / "res"
JAVA_DIR = ROOT / "mp-ui" / "src" / "main" / "java" / "io" / "github" / "abdurazaaqmohammed"

VENDORED_MARKERS = (
    "modder/hub/dexeditor",
    "io/github/ratul/topactivity",
    "com/luoye",
)

VENDORED_LAYOUTS = {
    "layout-v21/floating_menu_items.xml",
    "layout-v21/item_instruction.xml",
    "layout-v21/method_list.xml",
    "layout-v21/string_list.xml",
    "layout/ai_overview_activity.xml",
    "layout/class_holder.xml",
    "layout/content_activity_history_item.xml",
    "layout/dex_editor.xml",
    "layout/dialog_compilation_options.xml",
    "layout/dialog_instructions.xml",
    "layout/floating_menu_items.xml",
    "layout/floating_menus_customize.xml",
    "layout/layout_activity_history.xml",
    "layout/layout_activity_info.xml",
    "layout/list_method_layout.xml",
    "layout/tab_item.xml",
}

XML_COMMENT_RE = re.compile(r"<!--.*?-->", re.DOTALL)
LEGACY_TOOLBAR_RE = re.compile(r"<(?:androidx\.appcompat\.widget\.Toolbar|Toolbar)\b")
RAW_LEGACY_WIDGET_RE = re.compile(r"<(Button|EditText|Spinner)\b")
HARDCODED_COLOR_RE = re.compile(r"#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?\b")
RTL_ATTR_RE = re.compile(
    r"\b(?:android:)?(paddingLeft|paddingRight|layout_marginLeft|layout_marginRight"
    r"|drawableLeft|drawableRight|layout_alignParentLeft|layout_alignParentRight"
    r"|layout_toLeftOf|layout_toRightOf)\s*="
)
HARDCODED_RADIUS_RE = re.compile(
    r"(?:app:)?(cornerRadius|cardCornerRadius"
    r"|boxCornerRadius(?:TopStart|TopEnd|BottomStart|BottomEnd))\s*=\s*\"([0-9]+(?:\.[0-9]+)?)dp\""
)
LEGACY_TEXT_APPEARANCE_RE = re.compile(r"TextAppearance\.MaterialComponents\.")
IMAGE_BUTTON_TAG_RE = re.compile(r"<ImageButton\b[^>]*>", re.DOTALL)
TARGET_WIDGET_TAG_RE = re.compile(
    r"<(?:ImageButton|com\.google\.android\.material\.button\.MaterialButton)\b[^>]*>",
    re.DOTALL,
)
DIMEN_DP_ATTR_RE = re.compile(
    r"\b(?:android:)?(minWidth|minHeight|layout_width|layout_height)\s*=\s*\"([0-9]+(?:\.[0-9]+)?)dp\""
)

RAW_DIALOG_BUILDER_RE = re.compile(r"\bnew\s+MaterialAlertDialogBuilder\s*\(")
RAW_BOTTOM_SHEET_RE = re.compile(r"\bnew\s+BottomSheetDialog\s*\(")
RAW_POPUP_MENU_RE = re.compile(r"\bnew\s+PopupMenu\s*\(")
ACTIVITY_TOAST_RE = re.compile(r"\bToast\.makeText\s*\(")
RAW_APPCOMPAT_ACTIVITY_RE = re.compile(r"\bextends\s+AppCompatActivity\b")
EXTENDS_BASE_ACTIVITY_RE = re.compile(r"\bextends\s+BaseActivity\b")
SCAFFOLD_USE_RE = re.compile(r"\b(SettingsPageScaffold|FormPageScaffold|ListPageScaffold)\b")


def rel(path: Path) -> str:
    try:
        return path.resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return path.as_posix()


def is_vendored(path: Path) -> bool:
    posix = path.as_posix()
    return any(marker in posix for marker in VENDORED_MARKERS)


def is_vendored_layout(path: Path) -> bool:
    return f"{path.parent.name}/{path.name}" in VENDORED_LAYOUTS


def line_number(text: str, offset: int) -> int:
    return text.count("\n", 0, offset) + 1


def mask_xml_comments(text: str) -> str:
    def repl(match: re.Match) -> str:
        return re.sub(r"[^\n]", " ", match.group(0))

    return XML_COMMENT_RE.sub(repl, text)


def has_exemption(lines, idx_zero_based: int, keywords=("intentional", "triage")) -> bool:
    start = max(0, idx_zero_based - 2)
    window = "\n".join(lines[start : idx_zero_based + 1]).lower()
    return any(kw in window for kw in keywords)


def has_rationale_comment(lines, idx_zero_based: int) -> bool:
    start = max(0, idx_zero_based - 2)
    window = "\n".join(lines[start : idx_zero_based + 1])
    return "//" in window


def scan_layout_xml(path: Path):
    findings = []
    raw_text = path.read_text(encoding="utf-8", errors="replace")
    lines = raw_text.splitlines()
    masked = mask_xml_comments(raw_text)
    path_str = rel(path)

    for m in LEGACY_TOOLBAR_RE.finditer(masked):
        findings.append((path_str, line_number(masked, m.start()), "legacy-toolbar", m.group(0)))

    for m in RAW_LEGACY_WIDGET_RE.finditer(masked):
        findings.append((path_str, line_number(masked, m.start()), "raw-legacy-widget", m.group(1)))

    for m in HARDCODED_COLOR_RE.finditer(masked):
        ln = line_number(masked, m.start())
        if not has_exemption(lines, ln - 1):
            findings.append((path_str, ln, "hardcoded-color", m.group(0)))

    for m in RTL_ATTR_RE.finditer(masked):
        findings.append((path_str, line_number(masked, m.start()), "rtl-left-right", m.group(1)))

    for m in HARDCODED_RADIUS_RE.finditer(masked):
        val = float(m.group(2))
        if val != 0:
            findings.append(
                (path_str, line_number(masked, m.start()), "hardcoded-radius", f"{m.group(1)}={m.group(2)}dp")
            )

    for m in LEGACY_TEXT_APPEARANCE_RE.finditer(masked):
        findings.append((path_str, line_number(masked, m.start()), "legacy-text-appearance", m.group(0)))

    for m in IMAGE_BUTTON_TAG_RE.finditer(masked):
        tag = m.group(0)
        if "android:contentDescription=" not in tag:
            findings.append((path_str, line_number(masked, m.start()), "missing-content-desc", "ImageButton"))

    for m in TARGET_WIDGET_TAG_RE.finditer(masked):
        tag = m.group(0)
        base_offset = m.start()
        for dm in DIMEN_DP_ATTR_RE.finditer(tag):
            val = float(dm.group(2))
            if 0 < val < 48:
                ln = line_number(masked, base_offset + dm.start())
                findings.append((path_str, ln, "sub-48dp-target", f"{dm.group(1)}={dm.group(2)}dp"))

    return findings


def scan_java(path: Path):
    findings = []
    text = path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()
    name = path.name
    path_str = rel(path)

    if name not in ("BaseDialog.java", "DialogUtil.java"):
        for m in RAW_DIALOG_BUILDER_RE.finditer(text):
            findings.append((path_str, line_number(text, m.start()), "raw-dialog-builder", m.group(0).strip()))

    if name != "BaseDialog.java":
        for m in RAW_BOTTOM_SHEET_RE.finditer(text):
            findings.append((path_str, line_number(text, m.start()), "raw-bottom-sheet", m.group(0).strip()))

    if name != "PopupMenus.java":
        for m in RAW_POPUP_MENU_RE.finditer(text):
            findings.append((path_str, line_number(text, m.start()), "raw-popup-menu", m.group(0).strip()))

    if name.endswith("Activity.java"):
        for m in ACTIVITY_TOAST_RE.finditer(text):
            ln = line_number(text, m.start())
            if not has_rationale_comment(lines, ln - 1):
                findings.append((path_str, ln, "activity-toast", m.group(0).strip()))

    if name != "BaseActivity.java":
        for m in RAW_APPCOMPAT_ACTIVITY_RE.finditer(text):
            findings.append((path_str, line_number(text, m.start()), "raw-appcompat-activity", m.group(0).strip()))

    return findings


def collect_targets(args):
    layout_files = []
    java_files = []
    if args.files:
        for raw in args.files:
            p = Path(raw)
            if not p.is_absolute():
                p = (ROOT / p).resolve()
            if not p.is_file():
                continue
            if p.suffix == ".xml" and any(part.startswith("layout") for part in p.parts):
                if args.include_vendored or not is_vendored_layout(p):
                    layout_files.append(p)
            elif p.suffix == ".java":
                if args.include_vendored or not is_vendored(p):
                    java_files.append(p)
    else:
        for layout_dir in sorted(RES_DIR.glob("layout*")):
            if layout_dir.is_dir():
                for p in sorted(layout_dir.glob("*.xml")):
                    if args.include_vendored or not is_vendored_layout(p):
                        layout_files.append(p)
        if args.include_vendored:
            java_root = ROOT / "mp-ui" / "src" / "main" / "java"
            java_files = sorted(java_root.rglob("*.java"))
        else:
            java_files = [
                p for p in sorted(JAVA_DIR.rglob("*.java")) if not is_vendored(p)
            ]
    return layout_files, java_files


def adoption_metrics(include_vendored: bool):
    root = ROOT / "mp-ui" / "src" / "main" / "java" if include_vendored else JAVA_DIR
    base_activities = 0
    scaffold_users = 0
    for p in root.rglob("*.java"):
        if not include_vendored and is_vendored(p):
            continue
        text = p.read_text(encoding="utf-8", errors="replace")
        if EXTENDS_BASE_ACTIVITY_RE.search(text):
            base_activities += 1
        if "ui/common/components/" not in p.as_posix() and SCAFFOLD_USE_RE.search(text):
            scaffold_users += 1
    return base_activities, scaffold_users


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description="Audit MP Manager UI design system compliance.")
    parser.add_argument("--strict", action="store_true", help="Exit 1 if any violation is found.")
    parser.add_argument("--files", nargs="+", help="Check only the listed files (exits 1 on violations).")
    parser.add_argument("--json", action="store_true", help="Emit JSON output.")
    parser.add_argument("--include-vendored", action="store_true", help="Include vendored Java trees.")
    args = parser.parse_args(argv)

    layout_files, java_files = collect_targets(args)
    findings = []
    for p in layout_files:
        findings.extend(scan_layout_xml(p))
    for p in java_files:
        findings.extend(scan_java(p))

    by_rule = collections.Counter(item[2] for item in findings)
    by_file = collections.Counter(item[0] for item in findings)
    base_activities, scaffold_users = adoption_metrics(args.include_vendored)

    if args.json:
        payload = {
            "total_violations": len(findings),
            "scanned_layouts": len(layout_files),
            "scanned_java": len(java_files),
            "by_rule": dict(by_rule.most_common()),
            "top_files": [{"file": f, "count": c} for f, c in by_file.most_common(15)],
            "adoption": {
                "base_activity_subclasses": base_activities,
                "scaffold_users": scaffold_users,
            },
            "violations": [
                {"file": f, "line": ln, "rule": r, "detail": d}
                for f, ln, r, d in findings
            ] if args.files else [],
        }
        print(json.dumps(payload, indent=2))
    else:
        print(
            f"UI System Audit: {len(findings)} violation(s) "
            f"across {len(layout_files)} layout(s) and {len(java_files)} Java file(s)."
        )
        print(
            f"Adoption: {scaffold_users} file(s) use *PageScaffold; "
            f"{base_activities} class(es) extend BaseActivity."
        )
        if by_rule:
            print("\nViolations by rule:")
            for rule, count in by_rule.most_common():
                print(f"  {rule:<26} {count}")
        if args.files and findings:
            print("\nDetails:")
            for f, ln, rule, detail in findings:
                print(f"  {f}:{ln}: [{rule}] {detail}")
        elif by_file:
            print("\nTop 15 offending files:")
            for f, count in by_file.most_common(15):
                print(f"  {count:>4}  {f}")

    if args.files:
        return 1 if findings else 0
    if args.strict:
        return 1 if findings else 0
    return 0


if __name__ == "__main__":
    sys.exit(main())
