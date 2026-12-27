# Paged editor and byte diff

Large-file text editor, paged IO layer, shared diff kernel and hex diff.
Consolidates PAGED_IO.md, DIFF_KERNEL.md, PAGED_EDITOR.md and HEX_DIFF.md.

## Paged IO

`io.github.abdurazaaqmohammed.util.io` paged layer:

- `PagedSource` — read-only random access contract with a snapshot size.
- `ChannelPagedSource` — page cache over any `SeekableByteChannel`.
- `PagedLineReader` — bounded-memory UTF-8 line walker over a `PagedSource`.

Memory ceiling: page size 64 KiB and page cache 8 pages (512 KiB). The line
buffer is capped at 4 MiB by default. A 1 GB file costs about 512 KiB plus the
current line. The cache is LRU.

```java
try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ);
     ChannelPagedSource source = new ChannelPagedSource(channel);
     PagedLineReader reader = new PagedLineReader(source)) {
    PagedLineReader.Line line;
    while ((line = reader.next()) != null) {
        // line.number, line.byteOffset, line.byteLength, line.text
    }
}
```

`ChannelPagedSource` accepts any `SeekableByteChannel`: plain files, SAF
descriptors exposed as a channel, split archives through
`MultiFileSeekableByteChannel`. This includes future remote or decrypted streams
that implement the channel contract. `PagedSource.read(offset, target,
targetOffset, length)` returns the bytes copied, or `-1` at end of source. It
returns `0` for a zero-length request. A single call may return less than
requested. Loop when a full range is required.

`PagedLineReader` semantics:

- UTF-8; invalid sequences decode with the usual replacement character.
- `\n` terminates a line; a trailing `\r` is removed from `text`.
- `byteLength` includes `\n` and `\r`, so `seek(line.byteOffset, line.number - 1)`
  resumes on the same line.
- Return a final line without a newline. Do not create an extra empty line after
  a trailing newline. Return blank lines as empty text.
- Throw `IOException` for lines longer than `maxLineBytes` instead of truncating or
  growing without bound.

Size changes after open: growth is invisible (the reader stops at the captured
size). Shrinkage below the captured size makes the affected read fail with
`IOException` instead of returning stale bytes. Callers that need to follow a
growing log must reopen the source.

Tests: `ChannelPagedSourceTest` (5) covers in-page/cross-boundary/EOF ranges,
unaligned full-file reads, LRU eviction, bad offsets and
`MultiFileSeekableByteChannel` boundaries. `PagedLineReaderTest` (12) covers mixed
terminators, offsets, empty source, blank lines, multi-byte splits, line-numbered
seek, and the line-length cap. It also covers a 65,536-line file through a 4 KiB
buffer.

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.domain.editor.text.ChannelPagedSourceTest" ^
  --tests "io.github.abdurazaaqmohammed.domain.editor.text.PagedLineReaderTest"
```

## Diff kernel

`io.github.abdurazaaqmohammed.util.diff`:

- `DiffKind` — EQUAL / INSERT / DELETE / CHANGE.
- `DiffDelta` — one changed range between two sequences, 0-based, exclusive end.
- `DiffHunk` — a block of nearby deltas covering only the change span (a renderer
  expands the context itself), with `group`.
- `LineDeltas` — adapter from `TextDiffEngine.DiffLine` rows to deltas.
- `ByteRangeDiffer` — positional byte comparison over two `PagedSource`s.

Every renderer (unified export, dual-pane view, minimap, report text) understands
one shape. Every producer (text, hex, AXML, ARSC, hash list) emits one shape.

```java
public final class DiffDelta {
    public final DiffKind kind;
    public final int oldStart, oldEnd;   // 0-based, end exclusive
    public final int newStart, newEnd;
}
```

Constructor-enforced rules: ranges never overlap and are ordered. An `INSERT` has
`oldStart == oldEnd` and a non-empty new range. A `DELETE` has `newStart == newEnd`
and a non-empty old range. A `CHANGE` has both ranges non-empty. A delta covers at
least one element, and `EQUAL` is not a stored delta. Unchanged elements are implied
by the gaps, so the model costs O(changes), not O(file).

`DiffHunk.group(deltas, context)` merges deltas whose unchanged gap is at most
`2 * context` elements. This is the same rule a unified diff uses. Mixed blocks collapse to
`CHANGE`. A hunk covers only its change span; `context` is only the merge
threshold, and a renderer expands ranges itself.

`LineDeltas.fromRows` accepts the unfiltered `TextDiffEngine` row list and returns
line deltas. The text engine keeps ownership of matching (ignore modes, case,
patience anchors). Pass `FilterMode.ALL` rows; a filtered list leaves gaps the
adapter would report as changes.

`ByteRangeDiffer` reads fixed windows (64 KiB default) from two `PagedSource`s and
emits one `CHANGE` per maximal differing run. Memory is O(changes). Comparison is
positional. When one side ends first, the remaining bytes are one `DELETE` or
`INSERT`. Deltas crossing a window boundary are emitted once. Reject sources larger
than `Integer.MAX_VALUE` or reporting a negative size. The differ does not close
its sources; the caller closes them.

```java
try (ChannelPagedSource left = new ChannelPagedSource(leftChannel);
     ChannelPagedSource right = new ChannelPagedSource(rightChannel)) {
    List<DiffDelta> deltas = new ByteRangeDiffer(left, right).compare();
    List<DiffHunk> hunks = DiffHunk.group(deltas, 16);
}
```

Tests: `DiffDeltaTest` (6), `DiffHunkTest` (8), `LineDeltasTest` (7),
`ByteRangeDifferTest` (10). Run:

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.diff.*"
```

## Paged text editor

For very large UTF-8 text files the tabbed editor holds the whole document in
memory. It builds a single Sora `Content`. Past a few megabytes that ANRs or gets
killed. The paged editor loads the file **one page at a time** from an on-disk page
session. Memory stays flat regardless of file size. Entry point: **Open with →
Paged text editor**, or the large-file warning dialog's hint.

`PagedTextFile` (Android-free model):

- `create(source, sessionDir, pageChars)` streams the file once with a strict UTF-8
  decoder (`CodingErrorAction.REPORT`). Reject invalid UTF-8 with
  `IOException("File is not valid UTF-8: …")` instead of silently corrupting the
  file on a later save. Strip a leading BOM from the pages and restore it on save.
- Pages are line-aligned: a page ends at a line break once it holds at least
  `pageChars` characters. Lines are never split. Surrogate pairs are never
  split.
- Each page is written to `sessionDir/pages/p<N>`. The page's line count goes in
  `session.properties`, so opening a saved session never re-reads page bodies to
  count lines.
- `openIfFresh(source, sessionDir)` reuses a session only when the stored source
  path, size and mtime still match.
- `writePage(index, text)` replaces one page atomically. `saveTo(target)`
  concatenates pages plus BOM through a temp file and swaps it into place. When the
  target is the original source, refresh the session stamp so the session stays
  fresh after a save.

`PagedTextEditorActivity` hosts a normal `UnifiedEditorFragment`:

- Run the split and each page load on `AppExecutors.io()`, including the Sora
  `Content` construction. Building `Content` on the UI thread was the ANR cause.
- Page size is **256K characters**. Switching pages commits an edited current page
  to the session (`writePage`). A three-page LRU cache holds recently viewed pages
  and prefetches neighbours. Reads plus cache insertion and writes plus cache
  replacement share a background IO lock.
- `onSaveInstanceState` posts dirty-page writes to the IO executor; a recreated
  activity awaits pending writes before reopening its session. Untouched pages are
  not rewritten, preserving their original line endings.
- Toolbar: save, undo, redo, search, Search all pages, page jump dialog, and
  "reload page from disk".
- Search all pages performs a bounded literal scan with optional case matching and
  at most 200 results. Search the dirty current page through an immutable text
  override without writing page files. Choosing a result on another page commits
  edits through the usual page-switch path.
- Reload discards the current buffer back to the last session page, including any
  earlier navigation or recreate commit.
- The subtitle leads with `Page X / Y` and shows `•` while there are unsaved
  changes. Back triggers a Save / Close without saving / Cancel dialog.
- The manual pager bar is hidden by default. The **Page bar** overflow item toggles
  it and persists in `paged_editor` prefs (`page_bar_visible`).
- Saving writes the staged file, then for privileged sources streams it back
  through `PrivilegeManager.Staging.writeBack(sourceFile, rootOriginalPath)`. The
  saved page also replaces its cached text before another page can load it.
- Delete the session directory when the editor closes; stale sessions are rebuilt
  from the source.
- Archive entries are not routed here; they open in the tabbed editor which
  handles its own staging.

Seamless scrolling: `PagedScrollTurnPolicy` watches the editor's vertical offset.
Reaching the bottom loads the next page; reaching the top loads the previous one.
Only user drags and flings turn pages; text selection, search jumps and
make-visible scrolls never turn. After a turn the policy latches both edges. The
user must scroll at least twice the 12 dp edge threshold away before another turn
can fire. A `reset()` on every programmatic page change stops the fresh page from
immediately turning back. Edge turns are quiet (no progress dialog) and abort any
in-flight fling. A previous page lands with the viewport anchored to its last line;
a next page lands at its first line. Short pages never turn by scrolling; use the
bar or jump dialog. The subscription retries on the content root until the fragment
has inflated the editor.

Limits: UTF-8 only (other encodings fall back to the tabbed/hex editor). Undo
history is per page. File-wide search is literal, capped at 200 hits, and does not
report a match spanning page boundaries. The initial split is O(file size) with one
full stream pass and is not incremental.

Tests: `PagedTextFileTest` covers a byte-exact round trip, line-boundary splits,
surrogate safety, line offsets, and edit + reopen. It also covers empty file, BOM
restore, and invalid-UTF-8 rejection. Also covered: `PagedPageCacheTest`,
`PagedSearchTest`, `PagedScrollTurnPolicyTest` (7), plus instrumented page-cache
and cross-search flows.

## Hex diff

Read-only byte-level comparison of two files, or of two entries inside an archive.
It answers "which bytes moved" rather than "which lines changed", and it never
writes to either input. **Compare Hex** appears on the file selection menu when
exactly two non-directory items are selected, wired through `FileMenuOrder.CMP_HEX`.
Both items go through the same `resolveCompareFile` path used by ARSC comparison.
A `ZipEntryInfo` is extracted to a cache file first. The activity always receives
two ordinary paths. Display names travel with the intent and appear in the toolbar
subtitle.

`HexDiffEngine` aligns the inputs in three layers. The run lengths tile each input
exactly, and every `EQUAL` run is byte-identical on both sides:

1. **Prefix and suffix trim.** Compare the identical head and tail in 64 KiB
   blocks and remove them. Plain insertions and appends collapse to one `INSERT`
   run without hashing.
2. **Content-defined chunk anchors.** Cut the middle into chunks. Use a gear
   rolling hash (minimum 64 bytes, maximum 1024, boundary mask `0xFF`). A chunk
   boundary depends only on the bytes inside the chunk. A local edit only
   disturbs the chunks that span it. Index left chunks by a mix64 hash of their
   content. Scan the right side with the same chunker. Accept a hash hit only
   after a direct byte compare of the whole chunk.
3. **Gap refinement.** Align text between two anchors with a patience-style split.
   Index 8-byte windows that occur exactly once in the left gap. Scan the right gap
   for the longest match. Refine recursively. A comparison budget and a depth
   cap keep the worst case bounded. Gaps whose side exceeds 256 KiB are not
   materialised; they stay one `MODIFIED` run.

The engine classifies each run as `EQUAL`, `MODIFIED`, `INSERT` or `DELETE`. It
precomputes changed regions, changed bytes, inserted bytes and removed bytes.

`CompareHexActivity` renders runs as stacked rows of 8 bytes, one line per side.
Offsets use the minimum width that fits the larger input (4 to 8 hex digits).
`MODIFIED` pairs get a red tint (left) and green tint (right). Bytes that exist on
one side get the soft tint. Bytes are read lazily through `HexPageCache`, a 64 KiB
LRU page reader over a `FileChannel`. The RecyclerView binds only visible rows.

Controls: **Differences only** (capped at 3,000,000 rows). **Previous / next
difference** (wraps around). **Go to offset**: hex offset for either side, `0x`
optional; left tried first. The header summarises changed size against total size
with one decimal below 10%, and "<0.1%" for sub-0.1% changes. It then shows changed
regions and inserted/removed byte counts.

Limits: inputs are opened read-only. ZIP entries are extracted to a session temp
file. Row indices are `long` while RecyclerView positions are `int` (about 2.1
billion rows at 8 bytes per row). A gap larger than 256 KiB stays one `MODIFIED`
run. The comparison runs on the shared IO executor with a `ProgressManager` dialog.

Tests: `HexDiffEngineTest` (11 cases) covers identical files, empty files, anchored
insertion, deletion, and replacement at the same or different length. It covers
appended bytes, 256 KiB compaction, repeated content tiling, and `FileHexSource`
page boundaries. It runs 40 rounds of random edits against `Arrays.equals`. Run:

```bat
gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.feature.diff.*"
```

Files: `feature/diff/HexSource.java`, `feature/diff/FileHexSource.java`, and
`feature/diff/HexDiffEngine.java`. Also `ui/editor/CompareHexActivity.java` and
`util/misc/HexPageCache.java`. Also `res/layout/activity_compare_hex.xml` and
`res/layout/item_hex_diff_row.xml`. Also `res/menu/menu_compare_hex.xml`. Also
`test/.../feature/diff/HexDiffEngineTest.java`.
