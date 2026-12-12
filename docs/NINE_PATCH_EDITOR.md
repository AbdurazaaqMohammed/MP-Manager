# Nine-patch editor

Edit the stretch regions of a compiled nine-patch PNG without leaving the app.

Android nine-patch files (`.9.png`) that go through `aapt` keep their region
data in a private `npTc` PNG chunk and lose the 1-pixel guide border. The
editor edits that chunk directly, so it works on compiled resources found in
APKs and theme packs — the format designers hand in.

## Pieces

| Class | Role |
| --- | --- |
| `NinePatchChunk` | Parse/encode the `npTc` payload (divs, padding colors) |
| `NinePatchPng` | Walk PNG chunks, read `npTc`, rewrite it with a fresh CRC |
| `NinePatchEditorDialog` | Bitmap preview, div overlay, tap to add/remove, atomic save |
| `ImageViewerActivity.showEditMenu` | Chooser when the opened PNG carries `npTc` |

## Format

Two payload layouts exist, and the pair is preserved on save.

Legacy (older `aapt`):

```
byte wasDeserialized
byte numXDivs
byte numYDivs
byte numColors
int[numXDivs]  x divs
int[numYDivs]  y divs
int[numColors] color components
```

Modern (`aapt`/`aapt2` with padding support, 32-byte prefix):

```
byte[4]  wasDeserialized, numXDivs, numYDivs, numColors
int32    xDivsOffset      (little-endian; readers skip it)
int32    yDivsOffset      (little-endian; readers skip it)
int32    paddingLeft      (big-endian)
int32    paddingRight
int32    paddingTop
int32    paddingBottom
int32    colorsOffset     (little-endian; readers skip it)
int[numXDivs]  x divs
int[numYDivs]  y divs
int[numColors] color components
```

- Divs pair up in order: `[0,1]` is the first stretch band, `[2,3]` the second.
  An odd count cannot describe a region, so parsing and saving both reject it.
- Padding is the content box written from the right/bottom guide lines. The
  editor shows it as a dashed green box on the canvas and edits it through
  four numeric fields in `[left, right, top, bottom]` order. `colors` (the
  per-region solid/transparent flags) are preserved verbatim.
- A legacy payload has nowhere to store padding. Leaving the box at zero
  keeps the legacy layout byte-identical; entering any non-zero value
  promotes the chunk to the modern layout so the padding has a home.
- The layout is detected from the payload length: `4 + 4*(x+y+colors)` is
  legacy, `32 + 4*(x+y+colors)` is modern, anything else is rejected.
- A real `aapt2` chunk from `abc_cab_background_top_mtrl_alpha.9.png`
  (36x36, divs 18/21 and 30/32, zero padding) is pinned in the unit tests and
  must re-encode byte-for-byte.

## PNG rewrite

`NinePatchPng` does not decode the image. It walks the chunk stream:

1. check the 8-byte PNG signature;
2. read each chunk length, bounds-check it against the file, read the 4-byte
   type;
3. on `npTc`, replace the payload and recompute only that chunk's CRC32;
4. without `npTc`, insert a new chunk before `IEND`;
5. fail with `IOException` on a truncated header, an out-of-bounds length, a
   non-PNG, or a file with no `IEND`.

Every other chunk is copied byte-for-byte, so `IHDR`, `PLTE`, `IDAT`, `tRNS`
and any vendor chunks survive unchanged. The image is never re-encoded, which
avoids recompression artifacts and keeps file size stable when the div count
is unchanged.

`npOl` (the older `npLb`-style chunk some tools emit) is left alone.

## Editor

`NinePatchEditorDialog.show(activity, pngFile, onSaved)`:

- decodes the bitmap for preview only;
- overlays x divs in red, y divs in blue, and shades each stretch band;
- draws the content box in dashed green from the chunk's padding;
- **X stretch / Y stretch** toggle picks the axis for editing;
- tap on the image adds a div at that coordinate on the selected axis;
- tap within ~12 dp of an existing div removes it;
- **Content padding (px)** fields edit left/right/top/bottom live on the
  canvas; the content scrolls with the rest of the dialog on short screens;
- **Save** refuses while either axis has an unpaired div, so an invalid chunk
  is never written, and refuses padding that would leave no content area
  inside the bitmap;
- the write is atomic: bytes go to `<name>.tmp`, `fsync`, then rename over the
  target (with a `Files.write` fallback).

A PNG without `npTc` shows a message instead of an empty grid: loose `.9.png`
files with the 1-pixel guide border are not compiled nine-patches and are not
edited here. Scrollable vs stretchable markers are the same divs to Android;
the editor treats them as stretch bands.

## Entry point

`ImageViewerActivity.showEditMenu`:

1. JPEG goes straight to `ImageEditActivity`;
2. PNG is checked on the IO executor — a file carrying `npTc` opens a chooser
   with **Edit stretch regions** and **Crop / adjust image**;
3. other PNGs keep the previous single-tap image editor flow.

Reading the header happens off the main thread, so opening a large PNG does not
block the UI. The check uses the same strict chunk walk as the editor, so a
corrupt file falls back to the normal image editor instead of failing.

## Tests

`NinePatchChunkTest` (15) — legacy encode/parse round trip, modern `aapt2`
bytes parsed and re-encoded byte-for-byte, region pairing, length and
odd-count rejection, empty chunk acceptance, sorted/unique `withXDivs`, chunk
lookup among other chunks, null lookup on plain PNG, in-place replacement with
CRC verification, insertion before `IEND`, truncated header and missing `IEND`
rejection, modern padding replacement, legacy-to-modern padding promotion
(including the zero-value no-op), and negative padding rejection.

## Limits

- Div coordinates are clamped to `[1, size-2]`; a div on the first or last
  pixel would be clipped by Android's own drawable bounds check.
- At most 255 divs per axis (unsigned count byte).
- Color components (per-region solid/transparent flags) are preserved but not
  editable in this version; padding is editable as of the content-box update.
