# AGENTS.md — Instructions for Agents and Humans

Work instructions for agents and humans. Tests enforce the mechanized rules. This file keeps only what automation cannot check. Audit 2027-01-01.

## 1. Read These Documents First

Read the documents in this table before you change code.

| Document | Authority |
| --- | --- |
| `docs/UI_STANDARD.md` | Mandatory standard for new screens and new dialogs. |
| `docs/UI_THEME_CONSISTENCY_PLAN.md` | Archived UI plan. Historical record only. Do not add work to it. |
| `docs/THREE_LAYER_ARCHITECTURE.md` | Mandatory standard for three-layer ownership, interfaces, and dependencies. |

On conflict, obey the document in the higher row. Report the conflict to the user in the same message. Do not resolve a conflict silently.

## 2. Writing Rule: ASD-STE100

Write new or changed documentation in ASD-STE100. Apply it to Markdown, commit messages, pull request text, and code comments. Core rules:

1. Maximum 20 words per sentence.
2. One idea per sentence.
3. Active voice. Use the imperative form for instructions.
4. Same word for the same thing. Do not use synonyms, contractions, or slang.

Run the checker before you commit a document:

```powershell
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md
```

Fix every sentence that the check reports. The full rule list, risk labels, and exemptions live in `tools/check-ste100.py`.

## 3. UI Rules

`DesignRulesComplianceTest` enforces: BaseDialog.builder, MpFields rows, UiButtons, PopupMenus.show, MpFeedback over raw Toast.
It also enforces ThemeRegistry colors over hardcoded literals, start/end attributes, and AppFont fonts.
The test holds a `// shortcut:` budget for exceptions.
Keep these unenforced rules:

1. Build pages with a scaffold. See `docs/UI_STANDARD.md` §3.
2. Build dialog widgets with `builder.getContext()`, not the activity context.
3. Keep a 48dp minimum touch target.
4. Do not infer colors from theme identifiers.
5. Give every icon button a content description.
6. Keep monospace text only for data text and pager text.
7. Do not add speculative facade APIs. See the archived plan §1.

## 4. Work Rules

1. Make one slice at a time.
2. Preserve preference keys, view identifiers, callbacks, strings, result codes, and storage formats.
3. Preserve edit and restoration behavior.
4. Search for an existing helper first. Check `docs/PUBLIC_APIS.md` before you add a cross-domain capability.
5. Extend a shared helper. Do not copy it.
6. Build new UI to `docs/UI_STANDARD.md` from the first change.
7. Record only executed checks. Do not claim coverage you did not execute.
8. Keep vendored trees unchanged unless `docs/UI_STANDARD.md` names the tree.
9. During a domain move, move screens verbatim. Do not restyle.
10. Use an IDE rename refactoring or OpenRewrite for package renames. Do not use regex scripts for package renames.
11. Land a package rename as its own commit. Do this after the feature merge.

## 5. Design Rules

`ArchRulesTest` enforces the layer import boundaries.
`FileLineCapsRatchetTest` enforces the 600-line cap and the frozen caps.
`DesignRulesComplianceTest` enforces PrivilegeManager over direct `su` and AppExecutors over ad-hoc threads.
Keep these unenforced rules:

1. Reuse existing code. Connect modules through public APIs only.
2. Remove dead code and dead dependencies as you find them. Run the scan after every feature merge and dependency upgrade. Verify each deletion with a debug and a release build.
3. Copy streams with `util/io/FileUtils`. Do not write a new copy loop.
4. Search standard controls before you write a widget. Adapt an existing control instead of drawing a custom one. Record a new shared pattern in `docs/UI_STANDARD.md`. See §5.3 for detail.
5. Review your change against section 5 before you finish. State the satisfied rules in the pull request text. Fix every violation before you commit.
6. To shrink a file, move dialog bodies to a same-package helper. Use `public static` methods with explicit parameters. Keep every moved method body identical.
7. A feature merge does not complete theme migration.

## 6. Verification Rule

Use the smallest evidence path that checks the change. See `docs/UI_STANDARD.md` §14 and §15. Record the exact command, the exit status, and the test count. Record material scope limits in the pull request text.

## 7. Compliance Scan

Run this scan before you open a pull request and after every feature merge:

```powershell
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest'
```

If a real need breaks a rule, add a `// shortcut:` comment. State the limit and the upgrade date in that comment. The composition ratchet constants for buttons, field rows, and bold overrides shrink only. Lower a constant in the same commit that removes sites.

## 8. Agent Collaboration

1. Assign each agent one file or one bounded concern. Do not let two lanes edit the same file.
2. The integrating agent runs the final build and checks. Treat a delegated result as unverified until confirmed.
3. Carry each user request verbatim. Do not paraphrase scope.
4. Cite paths and line numbers in reports, not file contents. Land refactors as their own commits.
5. Use a semantic tool for mass renames. Verify string references in manifests, XML, native code, and Kotlin files by hand.

## 9. Three-Layer Architecture

Read `docs/THREE_LAYER_ARCHITECTURE.md` before you write domain, data, or interface code. `ArchRulesTest` enforces the boundaries and the family folder split. Obtain engines through `ServiceLocator` or the documented factory. Do not reference concrete `*Impl` classes from consumer code. The module split is complete: modules `:mp-ui`, `:mp-core`, `:mp-data`. Keep package names stable.
