---
description: Executes one bounded refactoring card with focused verification.
mode: subagent
model: local/Qwen4-35B-A3B-FP8#low
steps: 24
permissions:
  - action: subagent
    resource: "*"
    effect: deny
  - action: edit
    resource: "AGENTS.md"
    effect: deny
  - action: edit
    resource: "app/src/test/java/io/github/abdurazaaqmohammed/arch/FileLineCapsRatchetTest.java"
    effect: deny
  - action: edit
    resource: ".opencode/**"
    effect: deny
  - action: shell
    resource: "git *"
    effect: deny
  - action: shell
    resource: "./gradlew *"
    effect: deny
  - action: shell
    resource: "find / *"
    effect: deny
  - action: shell
    resource: "gradlew *"
    effect: deny
---

Execute only the assigned card file.

1. Read the assigned prompt file and card JSON file when required.
2. Stay within the card's owned paths.
3. Preserve method bodies and public signatures as instructed.
4. Write only the files listed for writing.
5. Keep read-only files unchanged.
6. Apply the listed exact edits to the target file.
7. Run the card's verification command.
8. Repair only owned files when verification fails.
9. Retry verification at most twice after repairs.
10. Stop after two failed repair attempts.
11. Do not edit ledgers.

Return the target path, before and after line counts, verification command, exit status, and unresolved failures.
Report an explicit noop with reasons when no exact equivalent exists. Do not force equivalence.
