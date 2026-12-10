# Hex Diff

Read-only byte-level comparison of two files, or of two entries inside an
archive. The feature is intentionally separate from the existing compare
screens: it answers "which bytes moved" rather than "which lines changed", and
it never writes to either input.

## Entry points

`Compare Hex` appears on the file selection menu when exactly two non-directory
items are selected, in the same pane or across panes. The menu entry is wired
through `FileMenuOrder.CMP_HEX` like the other compare actions.

The two items go through the same `resolveCompareFile` path used by ARSC
comparison. A real file is passed straight through; a `ZipEntryInfo` is
extracted to a cache file first, so the activity always receives two ordinary
paths. The display names of the original entries travel with the intent and
are shown in the toolbar subtitle.

## Alignment algorithm

`HexDiffEngine` aligns the inputs in three layers. The result is a list of runs;
the run lengths, in order, tile each input exactly, and every `EQUAL` run is
byte-identical on both sides.

1. **Prefix and suffix trim.** The identical head and tail are compared in
   64 KiB blocks and removed from the problem. Plain insertions and appends
   collapse to one `INSERT` run without any hashing.

2. **Content-defined chunk anchors.** The remaining middle is cut into chunks
   with a gear rolling hash (minimum 64 bytes, maximum 1024, boundary mask
   `0xFF`). A chunk boundary depends only on the bytes inside the chunk, so a
   local edit only disturbs the chunks that span it. The left chunks are
   indexed by a mix64 hash of their content; the right side is scanned with the
   same chunker, and a hash hit is only accepted after a direct byte compare of
   the whole chunk. Accepted chunks become anchors.

3. **Gap refinement.** Text between two anchors is aligned with a
   patience-style split: 8-byte windows that occur exactly once in the left
   gap are indexed, the right gap is scanned for the longest match, and the
   regions around it are refined recursively. A comparison budget and a depth
   cap keep the worst case bounded. Gaps whose side exceeds 256 KiB are not
   materialised at all; they stay one `MODIFIED` run.

The engine classifies each run as `EQUAL`, `MODIFIED`, `INSERT` or `DELETE`
and precomputes the numbers the header needs: changed regions, changed bytes,
inserted bytes and removed bytes.

## Viewer

`CompareHexActivity` renders the runs as stacked rows of 8 bytes. Each row has
a line for the left file and a line for the right file, so phone-width screens
stay readable. Offsets use the minimum width that fits the larger input
(4 to 8 hex digits).

- `MODIFIED`: differing byte pairs get a red tint on the left and a green tint
  on the right; bytes that only exist on one side get the soft tint.
- `INSERT`: only the right line is shown, softly green.
- `DELETE`: only the left line is shown, softly red.
- `EQUAL`: both lines, no tint.

Bytes are read lazily through `HexPageCache`, a 64 KiB LRU page reader over a
`FileChannel`. The RecyclerView only binds the visible rows, so a large file
does not allocate a byte array of its size. ASCII columns use the same tints.

## Controls

- **Differences only** filters the list to rows belonging to non-equal runs.
  The filter is capped at 3,000,000 rows; above that the toggle reports that
  the row set is too large instead of building the array.
- **Previous / next difference** jump between runs and wrap around at the
  ends, in both the full and the filtered list.
- **Go to offset** accepts a hex offset for either side (`0x` optional) and
  scrolls to the run that contains it. A left offset is tried first, then a
  right offset.

The header summarises the result: changed size against total size with one
decimal below 10%, "<0.1%" for sub-0.1% changes, then changed regions and
inserted/removed byte counts.

## Limits and behaviour

- Inputs are opened read-only with positional reads; no file content is
  written or modified.
- ZIP entries are extracted to a temporary file by the file-list adapter before
  the activity starts. The temp file lives for the session and follows the
  existing compare flow.
- Alignment row indices are `long`; the activity's RecyclerView positions are
  `int`, which caps a single session at roughly 2.1 billion rows (8 bytes per
  row).
- A gap larger than 256 KiB on either side is left as a single `MODIFIED` run.
  It is still displayed and still counts toward the summary; it is simply not
  split into finer equal segments.
- The comparison runs on the shared IO executor with a `ProgressManager`
  dialog; the activity is finished safely if it is destroyed mid-compare.

## Testing

JVM tests live in `HexDiffEngineTest` and cover:

1. identical files produce one equal run;
2. empty files produce no rows;
3. a 37-byte insertion is anchored at its offset;
4. a deletion is reported as left-only;
5. a same-length replacement is one modified run;
6. a different-length replacement keeps both sides covered;
7. appended bytes become an insert run;
8. a single insertion on a 256 KiB file stays compact (region and byte caps);
9. repeated content still tiles both files;
10. 40 rounds of random insert/delete/replace edits always tile both files and
    agree with `Arrays.equals` on the identical flag;
11. `FileHexSource` reads across 64 KiB page boundaries and returns `-1` at EOF.

Run with:

```
gradlew.bat :app:testFullDebugUnitTest --tests "io.github.abdurazaaqmohammed.feature.diff.*"
```

Manual verification on an API 35 x86_64 emulator:

- 64 KiB pair with a 37-byte insert at `0x4E20` and a 64-byte XOR replacement
  at `0x9C40`: header `101 B of 66 kB differ (0.2%)`, two changed regions, the
  insert occupies five single-line green rows, and the equal run resumes with a
  `+0x25` offset shift.
- 100-byte deletion at `0x7530`: header `100 B of 66 kB differ (0.2%)`,
  one region, thirteen single-line red rows, then a `-0x64` shift.
- Identical 64 KiB pair: single identical run, 8192 rows.
- 2 MiB pair with a 500-byte XOR block at `0xF4240` and a 200-byte insert at
  `0x16E360`: header `700 B of 2.1 MB differ (<0.1%)`, two regions; the
  differences-only filter, next/previous wrap and both go-to sides were checked
  on this pair.

Cold start after a fresh install is dominated by dexopt and JIT on the debug
build (about 30 s for the 2 MiB pair on the emulator); a warm process finishes
the same pair in roughly the time it takes the activity to start and the
progress dialog to dismiss. Release builds are not affected by the debug
verification overhead.

## Files

- `app/src/main/java/io/github/abdurazaaqmohammed/feature/diff/HexSource.java`
- `app/src/main/java/io/github/abdurazaaqmohammed/feature/diff/FileHexSource.java`
- `app/src/main/java/io/github/abdurazaaqmohammed/feature/diff/HexDiffEngine.java`
- `app/src/main/java/io/github/abdurazaaqmohammed/ui/editor/CompareHexActivity.java`
- `app/src/main/java/io/github/abdurazaaqmohammed/util/misc/HexPageCache.java` (existing reader reused)
- `app/src/main/res/layout/activity_compare_hex.xml`
- `app/src/main/res/layout/item_hex_diff_row.xml`
- `app/src/main/res/menu/menu_compare_hex.xml`
- `app/src/test/java/io/github/abdurazaaqmohammed/feature/diff/HexDiffEngineTest.java`

## Relationship to MT Manager

MT Manager exposes comparison as a dedicated screen per type, with jump-to
offset and difference highlighting as the core interactions. Its result areas
were not observable during this work because MT gates them behind VIP, so the
parity claim here is interaction level, not pixel level: a dedicated read-only
comparator, 8-byte rows, tinted differing bytes, difference-only filtering,
offset jumps for either side, and archive-entry support through the normal
compare pipeline.
