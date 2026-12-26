# Smali flowchart export (PNG)

Per-method control-flow graphs already exist in Dex Editor Plus. Long-press a
method and choose **View flowchart**. Then `DrawFlowDiagram` emits Graphviz DOT
that Viz.js renders inside a WebView. This adds a PNG export button to the flowchart
screen.

## How it works

Open a class in Dex Editor Plus, long-press a method, and choose **View
flowchart**. The graph tab shows a share icon in the header, next to the line
counter. Tapping it:

1. Pulls the serialized `<svg>` element out of the rendered page with
   `WebView.evaluateJavascript`.
2. Unescapes the JSON string literal returned by the WebView.
3. Rasterizes the SVG with AndroidSVG (`com.caverock:androidsvg-aar:1.4`).
4. Writes `cache/flowcharts/<class>_<method>.png`.
5. Opens the system share sheet with the image through the app FileProvider.

The page is only read, never modified. Reuse the rendered SVG rather than the DOT
source. Layout is Graphviz's job. Viz.js already produced the final geometry.
AndroidSVG is already a dependency; `ui/viewer/SvgRenderer` uses it for SVG
thumbnails.

## Image bounds

`GraphImageExporter.MAX_LONG_EDGE` is 2400 px. Scale the long edge to that cap.
Follow the aspect ratio on the short edge. Clamp each edge to at least 1 px. Give
the bitmap an opaque white background before drawing. Graph labels are dark text.
A transparent PNG would be unreadable in dark galleries and on black composites.

## Components and threading

- `GraphImageExporter` — `renderToBitmap(svgText, maxLongEdge)` parses the document,
  resolves document size (falling back to the viewBox), and computes target size.
  It renders into a `Picture` and rasterizes onto a white bitmap.
  `computeTargetSize` scales aspect-preserving to the long-edge cap.
  `unescapeJsonString` reverses the JSON escaping applied by `evaluateJavascript`.
  `safeFileName` lowercases and reduces the class name plus method title to
  `[a-z0-9._-]`, collapsing runs and capping the length.
- `fragment/GraphFragment` — wires the button and runs the render on
  `AppExecutors.io()`. It shares the result on the UI thread through
  `AppExecutors.runOnUiIfAlive`. Failures surface as a toast; a missing `<svg>`
  shows a "try again" hint.
- The cache file is exposed through the existing FileProvider
  (`${applicationId}.provider`) whose `cache-path` covers the whole cache directory.
  Send `ACTION_SEND` with `image/png`, a read-permission flag, and
  `Intent.createChooser`.

`evaluateJavascript` must run on the UI thread and calls back on the UI thread.
Move the SVG parse and rasterization to the IO executor because AndroidSVG walks
the whole document per render. Recycle the bitmap after the PNG is written.

## Tests and limits

`GraphImageExporterTest` (JVM) covers target-size math for landscape, portrait and
missing dimensions, JSON literal unescaping, and filename sanitizing. Rendering
needs a real Android graphics stack and is verified on the emulator. An exported
fixture PNG came out 2400×1860. Limits: the export is a snapshot at the default
zoom (SVG geometry is the document layout, not the viewport). The 2400 px cap
bounds memory at the cost of small labels on huge graphs. AndroidSVG does not
support every Graphviz output feature (some advanced font features).
