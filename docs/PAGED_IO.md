# Paged text and byte IO

Foundation for the large-document work in the MT parity roadmap (Phase 0,
large-document IO). The classes live in
`io.github.abdurazaaqmohammed.util.io`:

- `PagedSource` — read-only random access contract with a snapshot size.
- `ChannelPagedSource` — page cache over any `SeekableByteChannel`.
- `PagedLineReader` — bounded-memory UTF-8 line walker over a `PagedSource`.

## Why not read the whole file

`CompareTextActivity` currently loads both sides into memory before diffing.
That is fine for source files and small documents, but the roadmap calls for
opening 100 MB text files and hex diffs without an OOM. The paged layer gives
the editor a deterministic memory ceiling regardless of file size:

| Setting | Default | Memory |
| --- | --- | --- |
| Page size | 64 KiB | one page being filled |
| Page cache | 8 pages | 512 KiB |
| Line buffer | grows to the line length | capped at 4 MiB by default |

A 1 GB file therefore costs about 512 KiB for cached pages plus the current
line, not 1 GB. The cache is LRU: sequential scans evict the page behind the
cursor; random access keeps the hot pages.

## API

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

`ChannelPagedSource` accepts any `SeekableByteChannel`, so the same reader
works on:

- plain files (`FileChannel`);
- SAF descriptors exposed as a channel;
- split archives through the existing `MultiFileSeekableByteChannel`;
- future remote or decrypted streams that implement the channel contract.

`PagedSource.read(offset, target, targetOffset, length)` returns the bytes
copied, `-1` at end of source, and `0` for a zero-length request. A single call
may return less than requested; loop when a full range is required.

`PagedLineReader` semantics:

- UTF-8; invalid sequences decode with the usual replacement character.
- `\n` terminates a line; a trailing `\r` is removed from `text`.
- `byteLength` includes `\n` and `\r`, so `seek(line.byteOffset, line.number - 1)`
  resumes on the same line.
- A final line without a newline is returned.
- A trailing newline does not create an extra empty line.
- Blank lines are returned as empty text.
- Lines longer than `maxLineBytes` throw `IOException` instead of truncating or
  growing without bound.

## Size changes

The source captures the channel size when it is opened. Events after open:

- **Growth** is invisible; the reader stops at the captured size.
- **Shrinkage** below the captured size makes the affected read fail with
  `IOException` instead of returning stale bytes.

This keeps the line offsets stable while a document is open. Callers that need
to follow a growing log must reopen the source.

## Tests

`ChannelPagedSourceTest` (5 cases):

- ranges inside a page, across a page boundary, and at EOF;
- full-file reads in unaligned chunks;
- LRU eviction stays within the cache limit and reuses pages;
- bad offsets/lengths rejected; close is idempotent;
- reads across `MultiFileSeekableByteChannel` boundaries.

`PagedLineReaderTest` (12 cases):

- mixed `\n` / `\r\n` terminators, offsets and byte lengths;
- empty source, trailing newline, blank lines;
- lines and multi-byte UTF-8 characters split across the input buffer;
- line-numbered seek, skip, and position tracking;
- the line-length cap;
- a 65,536-line file read through a 4 KiB buffer.

Run:

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.io.ChannelPagedSourceTest" ^
  --tests "io.github.abdurazaaqmohammed.util.io.PagedLineReaderTest"
```

## Next consumers

- Paginated/smooth text mode: a page window maps visible line numbers to
  `PagedLineReader` lines and only materialises the current page.
- Hex diff on large files: `PagedSource` supplies byte ranges to the byte
  differ instead of two full `byte[]` copies.
- Paged save: an output-side abstraction will be added when the editor starts
  writing edits; the reader side is deliberately read-only for now.
