# AGENTS.md — Instructions for Agents and Humans

Work instructions for agents and humans. Tests enforce the mechanized rules. This file keeps only what automation cannot check. Audit 2027-01-01.

## 1. Read These Documents First

Read the documents in this table before you change code.

| Document | Authority |
| --- | --- |
| `docs/UI_STANDARD.md` | Mandatory standard for new screens and new dialogs. |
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

`DesignRulesComplianceTest` and `tools/check-ui-system.py` enforce the mechanized UI rules. Keep these unenforced rules:

1. Build pages with a scaffold. See `docs/UI_STANDARD.md` §3.
2. Build dialog widgets with `builder.getContext()`, not the activity context.
3. Do not infer colors from theme identifiers.
4. Keep monospace text only for data text and pager text.
5. Do not add speculative facade APIs.

## 4. Work Rules

1. Make one slice at a time.
2. Preserve preference keys, view identifiers, callbacks, strings, result codes, and storage formats.
3. Preserve edit and restoration behavior.
4. Search for an existing helper first. Check `docs/PUBLIC_APIS.md` before you add a cross-domain capability.
5. Extend a shared helper. Do not copy it.
6. Use an IDE rename refactoring or OpenRewrite for package renames. Do not use regex scripts for package renames.
7. Land a package rename as its own commit. Do this after the feature merge.

## 5. Design Rules

`ArchRulesTest`, `FileLineCapsRatchetTest`, and `DesignRulesComplianceTest` enforce the mechanized design rules. Keep these unenforced rules:

1. Reuse existing code. Connect modules through public APIs only.
2. Remove dead code and dead dependencies as you find them. Run the scan after every feature merge and dependency upgrade. Verify each deletion with a debug and a release build.
3. Copy streams with `util/io/FileUtils`. Do not write a new copy loop.
4. Review your change against section 5 before you finish. State the satisfied rules in the pull request text. Fix every violation before you commit.
5. To shrink a file, move dialog bodies to a same-package helper. Use `public static` methods with explicit parameters. Keep every moved method body identical.
6. A feature merge does not complete theme migration.

## 6. Verification Rule

Use the smallest evidence path that checks the change. See `docs/UI_STANDARD.md` §13 for the slice commands. Record the exact command, the exit status, and the test count. Do not claim coverage that you did not execute.

## 7. Compliance Scan

Run this scan before you open a pull request and after every feature merge:

```powershell
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest'
```

Lower a ratchet constant in the same commit that removes sites.

## 8. Agent Collaboration

1. Assign each agent one file or one bounded concern. Do not let two lanes edit the same file.
2. The integrating agent runs the final build and checks. Treat a delegated result as unverified until confirmed.
3. Carry each user request verbatim. Do not paraphrase scope.
4. Cite paths and line numbers in reports, not file contents.
5. Verify string references in manifests, XML, native code, and Kotlin files by hand.

## 9. Three-Layer Architecture

Read `docs/THREE_LAYER_ARCHITECTURE.md` before you write domain, data, or interface code. `ArchRulesTest` enforces the boundaries and the family folder split. Keep package names stable.
