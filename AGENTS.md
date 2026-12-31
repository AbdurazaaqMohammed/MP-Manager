# AGENTS.md — Instructions for Agents and Humans

This file gives work instructions to agents and to humans.

## 1. Read These Documents First

Read the documents in this table before you change code.

| Document | Authority |
| --- | --- |
| `docs/UI_STANDARD.md` | Mandatory standard for all UI work. This document governs new screens and new dialogs. |
| `docs/UI_THEME_CONSISTENCY_PLAN.md` | Archived UI plan. Historical record only. Do not add new work to it. |
| `docs/THREE_LAYER_ARCHITECTURE.md` | Mandatory standard for three-layer ownership, interfaces, and dependencies. |

If two documents conflict, obey the document in the higher row.
Report the conflict to the user in the same message.
Do not resolve a conflict silently.

## 2. Writing Rule: ASD-STE100

Write all new documentation in ASD-STE100 Simplified Technical English.

Apply this rule to these texts:

- new or changed Markdown documents
- new or changed document sections in existing documents
- commit messages, pull request text, and review replies that this project owns
- instructions that you add to code comments

Follow these rules in every sentence:

1. Use a maximum of 20 words per sentence.
2. Put one idea in each sentence.
3. Use the active voice.
4. Use the imperative form for instructions.
5. Use the same word for the same thing.
6. Do not replace a technical term with a synonym.
7. Do not use contractions.
8. Do not use slang.
9. Do not use the passive voice.
10. Use articles correctly: a, an, and the.
11. Keep each paragraph to a maximum of 6 sentences.
12. Use short verbs. Use "use", not "utilize".
13. Use "do" and "do not" for instructions.
14. Start an instruction with a verb.

Use these labels for risk:

- WARNING: A step can cause data loss or injury.
- CAUTION: A step can cause damage to the product or to the work.
- NOTE: A step gives important information.

These items are exempt from the 20-word limit:

- code blocks
- code identifiers and file paths
- quoted text from legacy documents
- URLs and commit hashes

Before you commit a document, run the STE100 check:

```powershell
python tools/check-ste100.py AGENTS.md docs/UI_STANDARD.md
```

Fix every sentence that the check reports.

## 3. Non-Negotiable UI Rules

Obey these rules for every screen and dialog.

1. Build pages with a scaffold. See `docs/UI_STANDARD.md` §3.
2. Build dialogs with `BaseDialog.builder`. Do not use a raw builder.
3. Build dialog widgets with `builder.getContext()`. Do not use the activity context.
4. Build input fields with `MpFields`. See `docs/UI_STANDARD.md` §5.
5. Build buttons with `UiButtons`. Keep a 48dp minimum target.
6. Show menus with `PopupMenus.show`. Do not use a raw `PopupMenu`.
7. Send feedback with `MpFeedback.show`. Do not use `Toast.makeText` in activity code.
8. Get colors from `ThemeRegistry` and from the applied theme. Do not add a new palette.
9. Do not infer colors from theme identifiers.
10. Apply the app font with `AppFont.applyTo`. Keep bold and italic.
11. Use start and end layout attributes. Do not use left and right attributes.
12. Give every icon button a content description.
13. Keep monospace text only for data text and pager text.
14. Do not add speculative facade APIs. See the archived plan §1.

## 4. Work Rules

Follow these rules for every change.

1. Make one slice at a time.
2. Preserve preference keys, view identifiers, and callbacks.
3. Preserve strings, result codes, and storage formats.
4. Preserve edit and restoration behavior.
5. Search for an existing helper before you write new code.
   Check `docs/PUBLIC_APIS.md` before you add a cross-domain capability or UI.
6. Extend a shared helper. Do not copy a shared helper.
7. Build new UI to `docs/UI_STANDARD.md` from the first change.
8. A feature merge does not complete theme migration.
9. Record only executed checks as evidence.
10. Do not claim coverage that you did not execute.
11. Keep vendored trees unchanged unless `docs/UI_STANDARD.md` names the tree.
12. During a domain move, move screens verbatim. Do not restyle a moved screen.

## 5. Design Rules

Follow these rules for every change.

### 5.1 General Principles

1. Keep the code simple, efficient, readable, and robust.
2. Reuse existing code before you write new code.
3. Keep dependencies one-way. A lower layer must not import a higher layer.
4. Keep related code inside one module. Keep modules independent.
5. Connect modules through their public APIs only.
6. Remove dead code and dead dependencies as you find them. Do not let them accumulate.

### 5.2 Module Boundary Rules

1. Use the public API of another module. Do not use its internals.
2. Run privileged commands through `privilege/api/PrivilegeManager`. Do not run `su` or `sh` directly.
3. Run background work through `util/misc/AppExecutors`. Do not create ad-hoc threads, executors, or handlers.
4. Copy streams with `util/io/FileUtils`. Do not write a new copy loop.
5. Add a shared API only when two modules must connect. Do not add a speculative API.

### 5.3 UI Control Reuse Rules

1. Search the standard controls before you write a new widget.
2. Reuse an existing control when it fits the requirement.
3. Adapt, compose, or extend an existing control for a new shape.
4. Do not draw a custom widget when a composition of standard controls works.
5. Do not copy a widget layout into a new file.
6. Record a new shared pattern in `docs/UI_STANDARD.md`.

### 5.4 Design Review Step

1. Review your change against section 5 before you finish every change.
2. State which rules your change satisfies in the pull request text.
3. Fix every violation before you commit.

### 5.5 Hygiene Scan

1. Scan for dead code and dead dependencies at regular intervals.
2. Run a scan after every feature merge and every dependency upgrade.
3. Check imports, reflection strings, and class-name references.
4. Delete a dependency only when all three checks find nothing.
5. Verify every deletion with a debug build and a release build.
6. Record deletions in the change log or the pull request text.
7. Do not delete a candidate that fails one check. Re-scan it later.

### 5.6 Line-Count Budget (Shrink Only)

1. Keep every new Java source file at or below 600 lines.
2. Keep every existing Java source file at or below its frozen cap in `FileLineCapsRatchetTest`.
3. Do not raise a frozen cap in `FileLineCapsRatchetTest`.
4. Shrink a file's cap entry when a change reduces its line count.
5. Delete a file's cap entry when its line count drops to 600 or below.
6. Move dialog bodies to a same-package helper to reduce a file.
7. Use `public static` methods with explicit parameters for helpers in `ui/` that serve `feature/`.
8. Move pure decisions into domain classes and add JUnit tests for them.
9. Keep every moved method body identical. Do not change public method signatures in an extraction.

## 6. Verification Rule

Use the smallest evidence path that checks the change.
Follow the commands in `docs/UI_STANDARD.md` §14.
Follow the checklist in `docs/UI_STANDARD.md` §15.
Record the exact command, the exit status, and the test count.
Record material scope limits in the pull request text.

## 7. Compliance Scan

Run this scan before you open a pull request:

```powershell
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest'
```

Run it again after you merge a feature branch.
The scan enforces section 3 and section 5 mechanically.
Do not add code that the scan forbids.
If a real need breaks a rule, add a `// shortcut:` comment.
State the limit in that comment and state when to upgrade.
The scan also holds composition ratchets for hand-built buttons, field rows, and bold typeface overrides.
A ratchet constant shrinks only.
Lower a constant in the same commit that removes sites.
Never raise a constant.

## 8. Agent Collaboration

Follow these rules when several agents work on the repository at once.

1. **Delegation scope.** Assign each delegated agent exactly one file or one bounded concern. Do not let two agents edit the same file. Do not touch a file that another lane owns.
2. **Verification duty.** The integrating agent runs the final build and the final checks. Treat a delegated result as unverified until the integrating agent confirms it. Record only executed checks as evidence.
3. **User-request handling.** Carry each user request verbatim into the delegated task. Do not paraphrase a request in a way that changes its scope.
4. **Evidence discipline.** Cite paths and line numbers in reports, not file contents. Keep project documents as a factual record of results. Record agent-process narration in these rules, not in project documents.
5. **Change discipline.** Keep move diffs honestly mechanical. Land refactors as their own commits. Update the import; never lengthen call-site class names to survive a move.

## 9. Three-Layer Architecture

Read `docs/THREE_LAYER_ARCHITECTURE.md` before you write domain, data, or interface code.
Keep editor code in `ui/editor/<family>/`, `domain/editor/<family>/`, and `data/editor/<family>/`.
Follow the same three-layer split for readers, viewers, and players.
Keep main UI screens in `ui/` and business rules behind domain interfaces.
Reuse existing engines through interfaces and adapters. Do not rewrite working algorithms.
Obtain rule and engine instances through `ServiceLocator` or the documented factory interface.
Do not reference concrete `*Impl` classes from consumer code.
`ArchRulesTest` enforces these layer boundaries.
The end state is three Gradle modules `:mp-ui`, `:mp-core`, `:mp-data`. Keep package names stable during the split.
