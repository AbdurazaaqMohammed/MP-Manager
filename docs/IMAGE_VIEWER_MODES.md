# Image viewer reading modes

The image viewer has two reading modes for a folder of images:

| Mode | Layout | Use case |
| --- | --- | --- |
| Page by page | Horizontal pager with snapping | Screenshots, photos, slides |
| Continuous scroll | Vertical list, fit width or fit height | Webtoons, long strips, comics |

Switch with the button in the viewer header (the three stacked bars). The
choice is remembered per app session (`image_viewer` / `comic_mode`) and
survives restarts. The current page is kept across a switch, so toggling never
loses your place.

## Comic options

In continuous mode a second header button (the tune icon) opens **Comic mode
options**:

- **Fit width** (default) fills the viewport width and lets tall pages flow;
- **Fit height** makes every row exactly one viewport tall and letterboxes the
  page with fit-center, so a full composition is visible at once. Reference
  pages then read like slides instead of forcing a scroll;
- **Page spacing** adds a 0–32 dp gap between rows. The gap is only applied in
  continuous mode.

Both values persist in `image_viewer` prefs (`comic_fit_height`,
`comic_spacing_dp`) and are reapplied on the next open. Toggling fit re-pins
the page that was on screen so the reader does not jump. The options button is
hidden in page-by-page mode.

## Row sizing

`ComicLayoutPlanner.rowHeight` decides each row's height:

- full viewport width is used, and the row keeps the source aspect ratio, so
  pages of different heights flow into each other without letterboxing;
- in fit-height mode the row is always one viewport tall regardless of source
  dimensions;
- the height is capped at `64 × viewport height`, so a corrupt or absurd
  aspect ratio cannot create an endless row while real webtoon strips keep
  their full-width ratio;
- unknown dimensions fall back to one viewport height;
- the result is never smaller than one pixel, so integer division cannot
  collapse a wide row to nothing.

`ComicRow` (a `FrameLayout`) applies this at measure time using the width it is
actually given, not a bind-time snapshot. The viewer handles orientation
changes itself (`configChanges`), so a bind-time height would go stale on
rotation; measuring per pass keeps portrait and landscape correct. A RecylerView
can therefore show a 100-image folder without holding more than a handful of
decoded bitmaps at once.

On a configuration change the page under the viewport centre is captured before
the layout changes and pinned again afterwards, so rotating keeps your place
instead of jumping back to the first page.

## Page tracking

In continuous mode the page under the viewport centre is reported. The footer
counter and the title/subtitle follow as you scroll. In paged mode the
snap position is used, as before. The zoom guard still disables horizontal
paging while an image is zoomed in, so panning a zoomed image does not flip
the page.

## Tests

`ComicLayoutPlannerTest` (14) covers fit-width aspect sizing, the 64× cap,
unknown dimensions and the one-pixel floor, plus fit-height rows for tall,
wide and undecoded pages, the sub-pixel floor in fit-height mode, and the
four-argument overload staying equivalent to fit-width.
