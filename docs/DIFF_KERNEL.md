# Shared diff kernel

Foundation for the diff family in the MT parity roadmap (Phase 0, diff kernel
extraction). The classes live in
`io.github.abdurazaaqmohammed.util.diff`:

- `DiffKind` — EQUAL / INSERT / DELETE / CHANGE.
- `DiffDelta` — one changed range between two sequences, 0-based, exclusive end.
- `DiffHunk` — a block of nearby deltas covering only the change span (a
  renderer expands the context itself), with `group`.
- `LineDeltas` — adapter from `TextDiffEngine.DiffLine` rows to deltas.
- `ByteRangeDiffer` — positional byte comparison over two `PagedSource`s.

The point of the model is that every renderer (unified export, dual-pane
Bezier view, minimap, report text) only has to understand one shape, and every
producer (text, hex, AXML, ARSC, hash list) only has to emit one shape.

## Delta model

```java
public final class DiffDelta {
    public final DiffKind kind;
    public final int oldStart, oldEnd;   // 0-based, end exclusive
    public final int newStart, newEnd;
}
```

Rules, enforced in the constructor:

- Ranges never overlap and are ordered.
- An insertion (`INSERT`) has `oldStart == oldEnd` and a non-empty new range.
- A deletion (`DELETE`) has `newStart == newEnd` and a non-empty old range.
- A change (`CHANGE`) has both ranges non-empty.
- A delta must cover at least one element; `EQUAL` is not a stored delta.
- Unchanged elements are implied by the gaps, so the model costs O(changes),
  not O(file).

`DiffHunk.group(deltas, context)` merges deltas whose unchanged gap is at most
`2 * context` elements, which is the same rule a unified diff uses to decide
whether two changes share a hunk. Mixed blocks (a delete followed by an insert
inside one region) collapse to `CHANGE`. A hunk covers only its change span,
from the first grouped delta's start to the last one's end: the `context`
argument is only the merge threshold, and a renderer expands the hunk ranges
by that many unchanged elements itself when it wants to show context.

## Text adapter

`LineDeltas.fromRows` accepts the unfiltered `TextDiffEngine` row list and
returns line deltas. The text engine keeps ownership of matching (ignore
modes, case, patience anchors); the adapter only normalises its output, so
existing text behavior is unchanged.

```java
List<TextDiffEngine.DiffLine> rows = TextDiffEngine.buildDiff(
        left, leftEndsWithNewline, right, rightEndsWithNewline,
        TextDiffEngine.IgnoreMode.NONE, true);
List<DiffDelta> deltas = LineDeltas.fromRows(rows);
List<DiffHunk> hunks = LineDeltas.toHunks(rows, TextDiffEngine.CONTEXT);
```

Pass `FilterMode.ALL` rows; a filtered list leaves gaps that the adapter would
report as changes.

## Byte engine

`ByteRangeDiffer` reads fixed windows (64 KiB default) from two `PagedSource`s
and emits one `CHANGE` per maximal differing run. Memory is O(changes): the two
fixed window buffers plus the returned delta list, which grows with the number
of differing runs, so large files compare without loading them, but memory
still grows when the changes themselves are many.

- Comparison is positional: byte `n` on the left against byte `n` on the right.
- When one side ends first, the remaining bytes are one `DELETE` or `INSERT`.
- Deltas crossing a window boundary are emitted once, not per window.
- Sources larger than `Integer.MAX_VALUE`, or reporting a negative size, are
  rejected; the model uses int ranges to match the rest of the diff code.
- The differ does not close its sources: they are caller-owned, and the caller
  closes them (as in the try-with-resources example below).

Typical use for large-file hex diff:

```java
try (ChannelPagedSource left = new ChannelPagedSource(leftChannel);
     ChannelPagedSource right = new ChannelPagedSource(rightChannel)) {
    List<DiffDelta> deltas = new ByteRangeDiffer(left, right).compare();
    List<DiffHunk> hunks = DiffHunk.group(deltas, 16);
}
```

The hex UI then asks the sources for the bytes of the visible rows only.

## Tests

`DiffDeltaTest` (6): valid insert/delete/change, per-kind empty-side
rejections, `EQUAL`/empty and bad-range/null-kind rejections.

`DiffHunkTest` (8): adjacency merge, context thresholds, mixed kind collapse,
pure insert, empty input, invalid context, constructor validation.

`LineDeltasTest` (7): changed + inserted lines, deletion positions, identical
input, whitespace mode, `WHITESPACE_EMPTY` dropped-blank regression, hunk
grouping and splitting.

`ByteRangeDifferTest` (10): identical files, single byte, separate runs,
cross-window run, trailing delete/insert, empty vs content, tail larger than a
window, 2 MiB sparse changes, negative source size.

Run:

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.diff.*"
```

## Next consumers

- Hex Diff UI: map deltas to visible rows, jump-to-next-difference, byte paint
  from `PagedSource`.
- Paginated text mode: line deltas from `LineDeltas` drive row rendering
  without materialising both files.
- AXML / ARSC: emit `DiffDelta` over element or resource indices instead of
  their own row types.
- Hash lists: compare hash arrays as int sequences and reuse the same views.
