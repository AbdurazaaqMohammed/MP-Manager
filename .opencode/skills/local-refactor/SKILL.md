---
name: Local Refactor Queue
description: Run bounded local-model refactoring cards and keep legacy file line counts shrinking.
---

Use this skill with `dispatch`, `safe-refactor`, and `verify-and-stop`.

## Scope

Reduce legacy Java files without changing behavior.
Keep every new Java file at or below 600 lines.
Keep the root integration authority with the main agent.

## Workflow

1. Reuse existing rules before you create new rule classes.
2. Run `python3 .opencode/skills/local-refactor/scripts/prepare_reuse_cards.py --count 24`.
3. Run `python3 .opencode/skills/local-refactor/scripts/prepare_cards.py --count 12` after that.
4. Dispatch each card to `local-worker`.
5. Override the worker model when a specific local channel is required.
6. Give each card a distinct target file.
7. Do not assign files that another agent already owns.
8. Keep root authority for Git commits and line-cap ledgers.

Each card contains an exclusive target file and exact anchors.
Each card also contains generated domain and test content.
Do not pass one target file to two active workers.

## Integration

1. Read each returned worker summary.
2. Run `python3 .opencode/skills/local-refactor/scripts/verify_cards.py --card <card-json>`.
3. Send failures back to the same worker session for a bounded repair.
4. Reject repeated failures and restore only that card's owned files.
5. Run focused architecture checks after a clean batch.
6. Tighten `FileLineCapsRatchetTest` entries after line reductions.
7. Delete a frozen entry when its file reaches 600 lines.
8. Commit each coherent batch locally with executed evidence only.

Use local tests during worker execution.
Run Gradle integration checks only at the root.
Do not run overlapping Gradle builds.

## Logic and Business Boundaries

1. Treat extraction complete only when production code delegates to it.
2. Never count JUnit-only rule classes as separated logic.
3. Move business use cases through domain ports with typed results.
4. Keep retry, polling, and state policy out of UI helpers.
5. Prefer domain enums and records over UI indices in rule results.
6. Keep UI resource text out of new domain result contracts.

## Dead Code

1. Allow `noop` reports when no exact production match exists.
2. Never force non-equivalent cards to pass a validator.
3. Prune still-uncalled methods after wiring a rule class.
4. Delete unreferenced scratch rules and their tests together.
5. Check imports, references, and reflection strings before deletion.
6. Verify deletions with debug and release builds.
7. Keep `UnwiredRulesRatchetTest` frozen entries shrinking only.

## Reporting

Report command lines, exit statuses, and test counts.
Report legacy line reductions and current card ownership.
Do not report a delegated check as root-verified evidence.
