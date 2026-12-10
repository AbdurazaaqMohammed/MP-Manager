# Paged text editor

For very large UTF-8 text files the tabbed editor has to hold the whole
document in memory and build a single Sora `Content`; past a few megabytes that
ANRs or gets killed. The paged editor loads the file **one page at a time** from
an on-disk page session, so memory stays flat regardless of file size.

Entry point: **Open with → Paged text editor**, or the large-file warning
dialog's hint (the dialog itself still opens the read-only tabbed editor).

## How it works

`PagedTextFile` (`app/src/main/java/.../util/io/PagedTextFile.java`) is an
Android-free model:

- `create(source, sessionDir, pageChars)` streams the file once with a strict
  UTF-8 decoder (`CodingErrorAction.REPORT`). Invalid UTF-8 is rejected with
  `IOException("File is not valid UTF-8: …")` instead of silently corrupting
  the file on a later save. A leading BOM is stripped from the pages and
  restored on save.
- Pages are line-aligned: a page ends at a line break once it holds at least
  `pageChars` characters, so lines are never split across pages. Surrogate
  pairs are also never split (the splitter checks for a dangling high
  surrogate).
- Each page is written to `sessionDir/pages/p<N>` and the page's line count is
  stored in `session.properties`, so opening a saved session never re-reads
  page bodies just to count lines.
- `openIfFresh(source, sessionDir)` reuses a session only when the stored
  source path, size, and mtime still match; otherwise the caller rebuilds.
- `writePage(index, text)` replaces one page atomically; `saveTo(target)`
  concatenates pages plus BOM through a temp file and swaps it into place.
  When the target is the original source, the session stamp (size/mtime) is
  refreshed so the session stays "fresh" after a save.

`PagedTextEditorActivity` hosts a normal `UnifiedEditorFragment`:

- The split and each page load happen on `AppExecutors.io()`, including the
  construction of the Sora `Content` — building `Content` on the UI thread was
  the ANR cause in earlier testing (5+ s in `TextBidi.couldAffectRTL`).
- Page size is **256K characters** (roughly 256 KB–1 MB depending on content),
  chosen after the ANR repro; a 4.2 MB / 60k-line sample becomes 16 pages and
  splits in ~13 s on the API 35 emulator (debug build).
- Switching pages commits the current page to the session (`writePage`) and
  loads the target from disk; the current page is committed again on
  `onSaveInstanceState` so theme recreate or process death restores the
  in-flight text.
- Toolbar: save, undo, redo, search (host search panel), page jump dialog, and
  "reload page from disk".
- The subtitle shows `•` while there are unsaved changes; back triggers a
  Save / Close without saving / Cancel dialog.
- Saving writes the staged file, then for privileged sources streams it back
  through `PrivilegeManager.Staging.writeBack(sourceFile, rootOriginalPath)`.
- The session directory is deleted when the editor closes (with or without
  saving); stale sessions are rebuilt from the source.
- Archive entries are not routed here: an entry has no writable path to stream
  back to, so they open in the tabbed editor which handles its own staging.

## Limits (documented, intentional)

- UTF-8 only. Other encodings fall back to the tabbed editor / hex editor;
  the paged editor refuses rather than guessing and corrupting on save.
- Undo history is per page: switching pages clears it along with the Sora
  document.
- Search runs inside the current page only. Cross-page search would need a
  page-by-page iterator and is not implemented yet.
- The initial split is O(file size) with one full stream pass and is not
  incremental; a progress spinner covers it. For multi-GB files a foreground
  service would be the next step.

## Tests

- `app/src/test/.../util/io/PagedTextFileTest.java` (7 JVM tests): byte-exact
  round-trip, line-boundary splits, surrogate safety, line offsets, edit +
  reopen, empty file, BOM restore, invalid-UTF-8 rejection.
- Emulator (API 35): 4.2 MB UTF-8 file split into 16 pages; page 1 rendered
  with non-ASCII intact; edit → save persisted marker with exact byte delta;
  edit → page switch → back preserved the edit and saved it; jump dialog
  reached page 16/16; back dialog's Cancel stayed, Close without saving
  finished and deleted the session; no ANR after moving `Content` off the UI
  thread.
