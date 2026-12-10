# Archive integrity checking

`ArchiveIntegrityChecker` reads an archive from start to finish and reports what
it finds, one row per file entry. It is the engine behind the file menu action
**Archive integrity** (`FileMenuOrder.VERIFY_ARCHIVE`), and it can also be run
headless from tests or future automation.

## Entry points

```java
ArchiveIntegrityReport report =
        ArchiveIntegrityChecker.test(archiveFile, passwordOrNull, listenerOrNull);
```

- `archiveFile` — any file the archive browser can open.
- `password` — optional `char[]`; callers normally pass
  `ArchiveBrowseUtil.getCachedPassword(file)`, which returns the password the
  browser already unlocked for this archive or `null`.
- `listener` — optional progress and cancellation hook; `onProgress(done,
  total, path)` fires and `isCancelled()` is polled before every entry, and
  `checkpoint()` (default: delegates to `isCancelled()`) is polled at least
  once per buffer while an entry drains. A checkpoint that returns `false`
  aborts the entry being drained — no row is recorded for it — and stops the
  run as cancelled. Pause-capable listeners park inside `checkpoint()` (the
  UI delegates to `ProgressManager`'s `TransferControl.checkpoint()`).

The method never throws for a bad archive. Container failures land in
`report.fatalError`, per-entry failures in `ArchiveIntegrityReport.Entry`.
Run it off the main thread; the UI wrapper uses `AppExecutors.io()`.

## What gets verified

| Format | Reader | Verified |
| --- | --- | --- |
| ZIP | `java.util.zip.ZipFile`, zip4j for encrypted entries | stored CRC32 and declared uncompressed size |
| 7z | `SevenZFile` | stored CRC32 when the header records one, declared size |
| TAR, RAR, gzip, other single-file compressors | `ArchiveBrowseUtil` streaming | declared uncompressed size where the format records one; decode errors and short reads |
| bzip2, xz, zstd, lz4 (bare single-stream) | `ArchiveBrowseUtil` streaming | decode only — declared size is `0`, so no size check is possible; a decode error is the failure signal |

ZIP and 7z are read directly because both expose a stored checksum; anything
else goes through the existing browser readers, which already own per-format
quirks and password handling. Directories are skipped. An entry passes when the
read length matches the declared size and, where a CRC exists, the computed
CRC32 matches. The size check happens after the drain: `drain` has no early
bound against the declared size, so a bomb-shaped entry is decompressed in
full (streamingly) before its length is judged.

The generic path is not purely streaming to memory: `ArchiveBrowseUtil.openEntry`
stages RAR entries (junrar decodes to an `OutputStream`) and PAYLOAD entries in
temp files, streams from them, and deletes them on close.

Encrypted ZIPs are the one case the platform reader cannot open at all: its
central-directory pass rejects any entry with the encryption bit set. When the
open failure's cause chain contains a message mentioning "encrypted" — any
such message, not one specific platform string — the checker re-runs the ZIP
through zip4j, which reads the encryption headers and verifies CRC and size
through the decrypted stream. A missing or wrong password then becomes a
per-entry failure with the reader's message instead of a container-level abort.
The UI asks for the password before starting when
`ArchiveUtil.needsPassword` says the archive needs one and no session password
is cached.

CRC is compared as an unsigned 32-bit value, so entries over 2 GiB behave the
same as small ones. Reported CRCs are printed as `%08x` in error rows.

## Report model

`ArchiveIntegrityReport` carries:

- `archiveName`, `format` (`ZIP`, `SEVEN_Z`, …),
- `entries` — retained `Entry` rows in archive order, capped (1000 ok +
  1000 failed) so a 10^5-entry archive cannot grow the list without bound;
  a truncated run is flagged by `entriesTruncated`,
- `totalChecked` / `totalFailed` — true completed/failed counts, tracked
  separately from the retained rows so summaries stay correct when capped,
- `fatalError` — container-level message or `null`,
- `cancelled` — true when the listener stopped the run (including a
  mid-entry checkpoint abort, which records no row for the aborted entry),
- `bytesChecked`, `durationMs`,
- `failedCount()` (the true `totalFailed`) and `isOk()` convenience predicates.

`Entry` carries `path`, `declaredSize`, `bytesRead`, `expectedCrc`,
`actualCrc`, `ok` and `error`. `expectedCrc` and `actualCrc` are `-1` when the
format does not store or expose a CRC.

A cancelled run is not `isOk()`, but the entries collected before the stop are
still valid and displayed.

## UI behavior

The **Archive integrity** menu item appears for a single, non-directory file
that `ArchiveBrowseUtil.isBrowsable` accepts, except `SafFile`/`ShizukuFile`
rows whose synthetic paths the checker cannot open (excluded both when the
menu item is added and when the action dispatches). It opens a cancellable
progress dialog showing the entry currently being read — Pause really parks
the worker via the `ProgressManager` `TransferControl` checkpoint — then a
result dialog:

- healthy archive: one summary line with entry count, bytes read and duration;
- failures: the summary plus a monospace list of failed paths with the exact
  reason (size mismatch, CRC mismatch, read error), capped at 100 rendered
  rows followed by a "…and N more failed entries" line;
- fatal container failure: the message replaces the entry list.

**Copy report** copies a plain-text version (one `OK`/`FAIL` line per retained
entry, the fatal-error text when present, and a truncation note when rows were
capped away) for pasting into an issue.

## Known limits

- A ZIP with an encrypted entry is handled through zip4j. If the password is
  unknown, every entry is listed as failed with the reader's message, which is
  accurate rather than a false pass.
- The commons-compress 7z writer does not always record per-entry CRCs. When
  `getHasCrc()` is false the checker validates size only, which is the strongest
  check the header supports.
- Split / multi-part archives are unsupported: the checker opens a single
  file, so a `.zip.001`-style part set is not reassembled.
- Would-be decompression bombs pass through the streaming read in full; the
  declared-size check only judges the completed drain (there is no early
  bound in `drain`), and the RAR/PAYLOAD generic paths additionally stage
  each entry in a temp file.
- Memory is flat per entry (one 128 KiB drain buffer), but the per-format
  entry listing and the retained row lists are O(n) in the entry count
  before the report cap applies: retained rows are capped at 1000 ok +
  1000 failed, while totals (`totalChecked`/`totalFailed`) stay exact.

## Tests

`app/src/test/java/io/github/abdurazaaqmohammed/util/archive/ArchiveIntegrityCheckerTest.java`
covers: stored and deflated ZIP, corrupted stored payload (CRC mismatch),
truncated ZIP, directory skipping, empty ZIP, missing file, non-archive input,
cancellation between entries, mid-entry cancellation of a single large stored
entry (cancelled, no row for the aborted entry, prompt return), retained-row
capping with true totals, valid 7z, TAR through the generic path, and encrypted
ZIP with correct, missing and wrong passwords.

## Emulator smoke test

API 35 emulator, `full` debug build, files pushed to
`/sdcard/Download/IntegrityProbe`:

- `good.zip` (stored) → “1 entries verified, 20.00B read”.
- `bad.zip` (payload byte flipped) → “1 of 1 entries failed” with
  `CRC mismatch: expected e973725e, read 06a84dcb`.
- `good.7z`, `deflated.zip` (40 entries), `sample.tar` → all pass.
- `encrypted.zip` (ZipCrypto) → password dialog, then pass with `hunter2`.
- `truncated.zip` → container error `zip END header not found`, not a crash.
