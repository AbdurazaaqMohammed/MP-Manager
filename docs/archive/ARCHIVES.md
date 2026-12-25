# Archives

Archive integrity checking and saved archive passwords.
Consolidates ARCHIVE_INTEGRITY.md and ARCHIVE_PASSWORDS.md.

## Integrity checking

`ArchiveIntegrityChecker` reads an archive from start to finish and reports one row
per file entry. It is the engine behind the file menu action **Archive integrity**
(`FileMenuOrder.VERIFY_ARCHIVE`), and it can run headless.

```java
ArchiveIntegrityReport report =
        ArchiveIntegrityChecker.test(archiveFile, passwordOrNull, listenerOrNull);
```

- `archiveFile` — any file the archive browser can open.
- `password` — optional `char[]`; callers normally pass
  `ArchiveBrowseUtil.getCachedPassword(file)`.
- `listener` — optional progress/cancellation hook. `onProgress(done, total,
  path)` fires and `isCancelled()` is polled before every entry. `checkpoint()`
  (default: delegates to `isCancelled()`) is polled at least once per buffer while
  an entry drains. A `false` checkpoint aborts the entry and stops the run as
  cancelled. Pause-capable listeners park inside `checkpoint()` (the UI delegates
  to `ProgressManager`'s `TransferControl.checkpoint()`).

The method never throws for a bad archive. Container failures land in
`report.fatalError`; per-entry failures land in `ArchiveIntegrityReport.Entry`. Run
it off the main thread; the UI wrapper uses `AppExecutors.io()`.

### What gets verified

| Format | Reader | Verified |
| --- | --- | --- |
| ZIP | `java.util.zip.ZipFile`, zip4j for encrypted entries | stored CRC32 and declared uncompressed size |
| 7z | `SevenZFile` | stored CRC32 when the header records one, declared size |
| TAR, RAR, gzip, other single-file compressors | `ArchiveBrowseUtil` streaming | declared uncompressed size where recorded; decode errors and short reads |
| bzip2, xz, zstd, lz4 (bare single-stream) | `ArchiveBrowseUtil` streaming | decode only — declared size is `0`; a decode error is the failure signal |

ZIP and 7z are read directly because both expose a stored checksum. Anything else
goes through the existing browser readers, which own per-format quirks and password
handling. Directories are skipped. An entry passes when the read length matches the
declared size and, where a CRC exists, the computed CRC32 matches. The size check
happens after the drain. `drain` has no early bound against the declared size. So a
bomb-shaped entry is decompressed in full (streamingly) before its length is
judged. `ArchiveBrowseUtil.openEntry` stages RAR entries and PAYLOAD entries in
temp files, streams from them, and deletes them on close.

Encrypted ZIPs are the one case the platform reader cannot open at all. Its
central-directory pass rejects any entry with the encryption bit set. When the open
failure's cause chain contains a message mentioning "encrypted", re-run the ZIP
through zip4j. zip4j reads the encryption headers and verifies CRC and size through
the decrypted stream. A missing or wrong password becomes a per-entry failure with
the reader's message instead of a container-level abort. The UI asks for the
password before starting in two cases. First, `ArchiveUtil.needsPassword` says the
archive needs one. Second, no session password is cached.

Compare CRC as an unsigned 32-bit value, so entries over 2 GiB behave the same as
small ones. Reported CRCs are printed as `%08x` in error rows.

### Report model

`ArchiveIntegrityReport` carries:

- `archiveName`, `format` (`ZIP`, `SEVEN_Z`, …),
- `entries` — retained `Entry` rows in archive order, capped at 1000 ok + 1000
  failed; a truncated run sets `entriesTruncated`,
- `totalChecked` / `totalFailed` — true counts, tracked separately from retained
  rows so summaries stay correct when capped,
- `fatalError` — container-level message or `null`,
- `cancelled` — true when the listener stopped the run. A cancelled run is not
  `isOk()`, but entries collected before the stop stay valid,
- `bytesChecked`, `durationMs`, `failedCount()` and `isOk()`.

`Entry` carries `path`, `declaredSize`, `bytesRead`, `expectedCrc`, `actualCrc`,
`ok` and `error`. `expectedCrc` and `actualCrc` are `-1` when the format does not
store or expose a CRC.

### UI behaviour

The **Archive integrity** menu item appears for a single, non-directory file that
`ArchiveBrowseUtil.isBrowsable` accepts. The exception is `SafFile`/`ShizukuFile`
rows whose synthetic paths the checker cannot open. Those rows are excluded when
the menu item is added and when the action dispatches. It opens a cancellable
progress dialog showing the entry currently being read, then a result dialog:

- healthy archive: one summary line with entry count, bytes read and duration;
- failures: the summary plus a monospace list of failed paths with the exact reason
  (size mismatch, CRC mismatch, read error). The list is capped at 100 rendered
  rows, followed by a "…and N more failed entries" line;
- fatal container failure: the message replaces the entry list.

**Copy report** copies a plain-text version for pasting into an issue. The text has
one `OK`/`FAIL` line per retained entry. It adds the fatal-error text when present,
and a truncation note when rows were capped away.

### Integrity limits

- Handle a ZIP with an encrypted entry through zip4j. With an unknown password,
  every entry is listed as failed with the reader's message. That message is
  accurate rather than a false pass.
- The commons-compress 7z writer does not always record per-entry CRCs. When
  `getHasCrc()` is false the checker validates size only, the strongest check the
  header supports.
- Split / multi-part archives are unsupported: the checker opens a single file.
- Decompression bombs pass through the streaming read in full; the declared-size
  check only judges the completed drain. RAR/PAYLOAD generic paths additionally
  stage each entry in a temp file.
- Memory is flat per entry (one 128 KiB drain buffer). Retained row lists are
  O(n) before the cap applies.

### Integrity tests

`ArchiveIntegrityCheckerTest` covers these cases: stored and deflated ZIP,
corrupted stored payload (CRC mismatch), truncated ZIP, directory skipping, and
empty ZIP. It also covers missing file, non-archive input, and cancellation
between entries. It also covers mid-entry cancellation of a single large stored
entry. Further cases: retained-row capping with true totals, valid 7z, and TAR
through the generic path. A final case: encrypted ZIP with correct, missing and
wrong passwords.

## Archive passwords

Saved passwords for encrypted archives, on top of the shared encrypted credential
vault (`docs/CREDENTIAL_VAULT.md`).

| Class | Role |
| --- | --- |
| `ArchivePasswordStore` | Archive-specific rules over `CredentialVault` entries of kind `archive` |
| `SavedPasswordAutofill` | Bounded candidate loop: tries saved secrets against an archive operation |
| `ArchivePasswordsDialog` | List / add / copy / delete manager |
| `ArchivePasswordPrompt` | Prompt wiring: autofill first, remember checkbox, manager button |

Store rules:

- Keep one entry per label, case-insensitive. Remembering `Backup.zip` again
  updates the existing entry (keeps `createdAt`, refreshes `updatedAt`) instead of
  adding a duplicate.
- `saved()` returns newest-updated first; `candidates()` skips blank secrets.
- Keep at most `MAX_SAVED = 64` entries; saving past the cap evicts the least
  recently updated entries.
- Reject a blank label or blank password with `IllegalArgumentException`.
- The vault owns encryption, atomic writes and validation. This layer never touches
  the file format and never logs a secret.

Autofill: `ArchivePasswordPrompt.runWithPassword` and `promptAndCache` call
`SavedPasswordAutofill.trySaved` before showing UI:

1. Try up to `DEFAULT_LIMIT = 8` non-blank candidates, newest first.
2. Treat a password error as "next candidate". Propagate any other failure
   unchanged, so a broken archive is not hidden behind a password retry.
3. Cache the winning password for the session via `ArchiveBrowseUtil`.
4. Show the normal prompt when nothing fits.

The password-error retry path also consults saved passwords. A typed password that
failed is cleared, and the saved list is tried again before re-prompting. Vault
failures are non-fatal: a missing Keystore key or unreadable vault logs a warning
and falls through to the prompt.

The prompt shows `Remember this password for <archive>` only on paths that know the
archive file (`runWithPassword`, `promptAndCache`). The bare `prompt(activity,
wrongRetry)` overload keeps its signature and shows no checkbox, but still offers
the saved-passwords button. Save passwords only after the operation verifies them; a
wrong password never reaches the vault.

### Manager

`ArchivePasswordsDialog.show(activity)` lists saved entries (label, optional note).
**Add password** has inline field errors. **Copy** puts plaintext on the clipboard
at the user's request. **Delete** asks for confirmation naming the entry. Entry
points: the **Saved passwords** neutral button on the password prompt, and
**Tools Hub → Archive passwords**. The tool has `ToolRegistry` id
`archive_passwords` and the storage category. It is hub-only by default and
sidebar-addable. Shortcuts launch `MainActivity` through `ToolLauncher`.

### Password tests

- `ArchivePasswordStoreTest` (7): these cases. Remember/list/find with a
  case-insensitive update instead of duplicate. Forget. Newest-first candidates
  with blank skipping. Persistence across reopen. Blank rejection. 64-entry cap
  eviction.
- `SavedPasswordAutofillTest` (6): these cases. The first working password stops
  the loop. Blank candidates do not consume attempts. Non-password failures
  propagate. It also covers attempt limit, empty inputs, negative limit rejection.
