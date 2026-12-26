# Media tools

Image viewer reading modes, video picture-in-picture and the nine-patch editor.
Consolidates IMAGE_VIEWER_MODES.md, VIDEO_PIP.md and NINE_PATCH_EDITOR.md.

## Image viewer reading modes

The image viewer has two reading modes for a folder of images:

| Mode | Layout | Use case |
| --- | --- | --- |
| Page by page | Horizontal pager with snapping | Screenshots, photos, slides |
| Continuous scroll | Vertical list, fit width or fit height | Webtoons, long strips, comics |

Switch with the button in the viewer header (the three stacked bars). The choice is
remembered per app session (`image_viewer` / `comic_mode`) and survives restarts.
Keep the current page across a switch.

In continuous mode a second header button (the tune icon) opens **Comic mode
options**:

- **Fit width** (default) fills the viewport width and lets tall pages flow.
- **Fit height** makes every row exactly one viewport tall. It letterboxes the page
  with fit-center, so a full composition is visible at once.
- **Page spacing** adds a 0–32 dp gap between rows (continuous mode only).

Both values persist in `image_viewer` prefs (`comic_fit_height`, `comic_spacing_dp`)
and are reapplied on the next open. Toggling fit re-pins the page that was on
screen. The options button is hidden in page-by-page mode.

`ComicLayoutPlanner.rowHeight` decides each row's height: use full viewport width
and keep the source aspect ratio. In fit-height mode make the row exactly one
viewport tall. Cap the height at `64 × viewport height` so a corrupt or absurd
aspect ratio cannot create an endless row. Fall back to one viewport height for
unknown dimensions. Keep the result at least one pixel. `ComicRow` (a
`FrameLayout`) applies this at measure time using the width it is actually given,
not a bind-time snapshot. Orientation changes stay correct. On a configuration
change, capture the page under the viewport centre before the layout changes and
pin it again afterwards.

Page tracking: in continuous mode the page under the viewport centre is reported.
The footer counter and title/subtitle follow as you scroll. In paged mode the
snap position is used. The zoom guard still disables horizontal paging while an
image is zoomed in.

Tests: `ComicLayoutPlannerTest` (14) covers fit-width aspect sizing, the 64× cap,
unknown dimensions, and the one-pixel floor. It also covers fit-height rows and
the overload with four arguments.

## Video picture-in-picture

The media player can keep a playing video visible in a small window while you use
another app.

- **PiP button** in the player toolbar. It only appears when the current item is a
  video and the device supports PiP.
- **Home or Recents** while a video is playing enters PiP automatically; audio-only
  playback keeps its normal background behaviour.

PiP needs API 26 and `PackageManager.FEATURE_PICTURE_IN_PICTURE`; the activity
declares `android:supportsPictureInPicture="true"`. The platform only accepts an
aspect ratio between 1/2.39 and 2.39. `PipSupport.aspectRatio` reduces the decoded
video dimensions by their greatest common divisor and clamps outside that range:

| Source | PiP aspect |
| --- | --- |
| 1920×1080 | 16:9 |
| 1080×1920 | 9:16 |
| 600×1500 (0.40) | 21:50 (0.42) |
| 10000×1000 (10) | 119:50 (2.38) |
| unknown | 16:9 |

Unknown or zero dimensions fall back to 16:9 instead of failing the transition.

Entering PiP calls `onPause`. Skip the usual "pause the video when the UI goes
away" rule while `isInPictureInPictureMode()` is true so playback continues.
`onPictureInPictureModeChanged` hides the toolbar, controls, queue and lock button
in the small window, and restores the normal UI when expanded. Closing the PiP
window finishes the activity through the existing path, which stops the queue and
the foreground service. No changes to audio-only playback, subtitles, A-B repeat
or the queue.

## Nine-patch editor

Edit the stretch regions of a compiled nine-patch PNG without leaving the app.
Android `.9.png` files that go through `aapt` keep their region data in a private
`npTc` PNG chunk. Such files lose the 1-pixel guide border. The editor edits that chunk
directly, so it works on compiled resources found in APKs and theme packs.

| Class | Role |
| --- | --- |
| `NinePatchChunk` | Parse/encode the `npTc` payload (divs, padding colors) |
| `NinePatchPng` | Walk PNG chunks, read `npTc`, rewrite it with a fresh CRC |
| `NinePatchEditorDialog` | Bitmap preview, div overlay, tap to add/remove, atomic save |
| `ImageViewerActivity.showEditMenu` | Chooser when the opened PNG carries `npTc` |

### Format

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
  Reject an odd count on parse and save.
- Padding is the content box written from the right/bottom guide lines. The editor
  shows it as a dashed green box. It edits the box through four numeric fields in
  `[left, right, top, bottom]` order. Preserve `colors` verbatim.
- A legacy payload has nowhere to store padding. Keep the box at zero to stay
  byte-identical legacy; entering any non-zero value promotes the chunk to the
  modern layout.
- Detect the layout from the payload length. `4 + 4*(x+y+colors)` is legacy.
  `32 + 4*(x+y+colors)` is modern. Reject anything else.
- A real `aapt2` chunk from `abc_cab_background_top_mtrl_alpha.9.png` is pinned in
  the unit tests. It must re-encode byte-for-byte. It is 36x36 with divs 18/21 and
  30/32 and zero padding.

### PNG rewrite

`NinePatchPng` does not decode the image. It walks the chunk stream:

1. Check the 8-byte PNG signature.
2. Read each chunk length, bounds-check it against the file, read the 4-byte type.
3. On `npTc`, replace the payload and recompute only that chunk's CRC32.
4. Without `npTc`, insert a new chunk before `IEND`.
5. Fail with `IOException` on a truncated header, an out-of-bounds length, a
   non-PNG, or a file with no `IEND`.

Copy every other chunk byte-for-byte, so `IHDR`, `PLTE`, `IDAT`, `tRNS` and vendor
chunks survive unchanged. Never re-encode the image. Leave `npOl` alone.

### Editor

`NinePatchEditorDialog.show(activity, pngFile, onSaved)` decodes the bitmap for
preview only. It overlays x divs in red and y divs in blue with each stretch band
shaded. It draws the content box in dashed green. It offers **X stretch / Y stretch**
toggles. Tapping the image adds a div at that coordinate on the selected axis.
Tapping within ~12 dp of an existing div removes it. The **Content padding (px)**
fields edit left/right/top/bottom live on the canvas. **Save** refuses while either
axis has an unpaired div. It also refuses padding that would leave no content area
inside the bitmap. The write is atomic: bytes go to `<name>.tmp`, `fsync`, then
rename over the target (with a `Files.write` fallback).

A PNG without `npTc` shows a message instead of an empty grid. Loose `.9.png`
files with the 1-pixel guide border are not compiled nine-patches and are not
edited here. Scrollable vs stretchable markers are the same divs to Android; the
editor treats them as stretch bands.

### Entry point and tests

`ImageViewerActivity.showEditMenu`: JPEG goes straight to `ImageEditActivity`. For
PNG, the file is checked on the IO executor. A file carrying `npTc` opens a chooser
with **Edit stretch regions** and **Crop / adjust image**. Other PNGs keep the
single-tap image editor flow. The check uses the same strict chunk walk as the
editor. A corrupt file falls back to the normal image editor instead of failing.

`NinePatchChunkTest` (15) covers the legacy round trip and the modern `aapt2`
byte-for-byte re-encode. It also covers region pairing, length and odd-count
rejection, empty chunk acceptance, and sorted/unique `withXDivs`. It covers chunk
lookup among other chunks, in-place replacement with CRC verification, and
insertion before `IEND`. It covers truncated header and missing `IEND` rejection,
modern padding replacement, and legacy-to-modern padding promotion (including the
zero-value no-op). It covers negative padding rejection.

Limits: clamp div coordinates to `[1, size-2]`. A div on the first or last pixel
would be clipped by Android's own drawable bounds check. Allow at most 255 divs
per axis (unsigned count byte). Preserve color components verbatim (not editable in
this version).
