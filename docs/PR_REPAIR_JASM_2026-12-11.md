# PR repair supplement — #193 and #195

This scoped supplement addresses the #193/#195 findings in the parent's full
2026-12-11 review. It is not a remote merge decision or a combined validation
report. Base: `origin/main` at `45f3851cca5981013e24c3ad652a698f9fed728e`.
Local integration merges #193 `f9f5c579942b9cff553d0f7b693eaf3c15779c02`
then #195 `68fb67b5bbdbbd89367d9cadc6522da02eb70f2c`.

## #193 — bounded disassembly and text IPC

- A shared budget checks Textifier's nested model as visitation appends text,
  rather than relying on a StringWriter after the complete model exists.
  Large individual expansions are checked before rendering. Exhaustion stops
  visitation; listing text has a hard 256 Ki-character cap plus a marker.
- Both class views copy at most 65,536 UTF-16 units with a surrogate boundary
  guard and clipboard error feedback. Share writes a unique cache text file
  asynchronously and grants the existing FileProvider URI; no EXTRA_TEXT.
- Existing ClassFileViewer layout, monospace body, app-font factory and shared
  dialog/feedback components are retained. Bytecode reuses that viewer layout.
- Executable fixtures: `BytecodeDisassemblerTest` adds a valid, loadable class
  whose repeated literal would otherwise expand to ~480M characters, a single
  huge bootstrap-argument expansion and a global-cap stress case.
  `ClassTextActionsInstrumentedTest` checks parcel sizes and FileProvider bytes.

## #195 — literals, frame preservation and drafts

- Comment parsing ignores quoted/escaped `#`; JVM-load regressions cover hashes,
  quotes, slashes, controls and isolated UTF-16 surrogates in ldc strings.
- Saves accept only same-verifier-type constant substitutions. Original frames,
  labels, handlers, maxs and debug metadata remain on the edited method.
  A reader-backed ClassWriter directly copies unrelated methods. Hierarchy
  guesses and frame recomputation are removed. Structural edits fail before
  original/backup writes. Re-reading emitted bytes is only an integrity check.
- `ClassAssemblerTest` loads original and rewritten fixtures with target types
  absent from the assembler classpath, interface merges and reference arrays,
  exercises both branches, and compares unrelated method/frame snapshots.
- `ClassMethodDraft` separates saved baseline from draft and persists bounded
  exact UTF-16 privately. A ViewModel owns loading/saving across recreation;
  Bundles carry only token/signature. Switch/Back use shared Save/Discard/Cancel
  dialogs, failures retain drafts, saves commit snapshots and disable editing.
- `ClassMethodDraftTest` and `ClassMethodEditInstrumentedTest` cover baselines,
  file restoration, failed saves, picker Cancel/Discard/Save, activity recreation
  and save completion during recreation.

## Checks and limits

Assigned source/test-integrity checks only: direct `javac --release 11 -encoding
UTF-8` against cached ASM 9.8/JUnit and Android-free jasm production/unit sources;
Java syntax parse, XML parsing, conflict-marker scan and `git diff --check`.
Final exact results are reported with the repair commit to the parent.

No Gradle, device/emulator command, GitHub mutation, publication or runtime test
execution is claimed here. Parent owns combined validation. Broader structural
editing remains explicitly unsupported until a target hierarchy/verifier is
provided; this repair requires no additional architecture decision to accept
the conservative scope. Theme/accessibility matrix and archive write-back are
not established by these source changes.
