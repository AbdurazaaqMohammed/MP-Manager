# Smali Flowchart Export

Per-method control-flow graphs already existed in Dex Editor Plus: long-press a
method, choose **View flowchart**, and `DrawFlowDiagram` emits Graphviz DOT that
Viz.js renders inside a WebView. What was missing was a way to get the graph out
of the app. This adds a PNG export button to the flowchart screen.

## Entry point

Open a class in Dex Editor Plus, open the method list, long-press a method, and
choose **View flowchart**. The graph tab shows a new share icon in the header,
next to the line counter.

Tapping it:

1. Pulls the serialized `<svg>` element out of the rendered page with
   `WebView.evaluateJavascript`.
2. Unescapes the JSON string literal returned by the WebView.
3. Rasterizes the SVG with AndroidSVG (`com.caverock:androidsvg-aar:1.4`).
4. Writes `cache/flowcharts/<class>_<method>.png`.
5. Opens the system share sheet with the image through the app FileProvider.

The graph itself is untouched: the page is only read, never modified, so the
existing pan/zoom WebView keeps working exactly as before.

## Why the rendered SVG, not the DOT source

Layout is Graphviz's job. Re-implementing dot layout on-device would be a large
project and would drift from what the user sees. Viz.js already produced the
final geometry; re-rendering that SVG at a larger size is lossless and cheap.
AndroidSVG is already a dependency (`ui/viewer/SvgRenderer` uses it for SVG
thumbnails), so no new library is introduced.

## Image bounds

`GraphImageExporter.MAX_LONG_EDGE` is 2400 px. The long edge is scaled to that
cap, the short edge follows the aspect ratio, and each edge is clamped to at
least 1 px. A typical 15-block method lands around 1200–2400 px wide, which
stays crisp when shared and stays well under a few tens of MB of ARGB heap.

The bitmap gets an opaque white background before the picture is drawn. Graph
labels are dark text, so a transparent PNG would be unreadable in dark galleries
and in apps that composite the image on black.

## Components

- `GraphDot/GraphImageExporter` — pure helpers plus rendering:
  - `renderToBitmap(svgText, maxLongEdge)` parses the document, resolves
    document size (falling back to the viewBox), computes target size, renders
    into a `Picture`, and rasterizes onto a white bitmap.
  - `computeTargetSize` — aspect-preserving scale to the long-edge cap.
  - `unescapeJsonString` — reverses the JSON escaping applied by
    `evaluateJavascript` (quotes, backslashes, `\n`, `\uXXXX`).
  - `safeFileName` — lowercases and reduces the class name plus method title to
    `[a-z0-9._-]`, collapsing runs of underscores and capping the length.
- `fragment/GraphFragment` — wires the button, runs the render on
  `AppExecutors.io()`, and shares the result on the UI thread. Failures surface
  as a toast; a missing `<svg>` (page still loading) shows a "try again" hint.
- `fragment_graph_view.xml` — adds the 24 dp export icon to the header row.

## Threading

`evaluateJavascript` must run on the UI thread and calls back on the UI thread.
The SVG parse and rasterization move to the IO executor because AndroidSVG walks
the whole document per render. The bitmap is recycled after the PNG is written.
Activity liveness is checked through `AppExecutors.runOnUiIfAlive`, so rotating
or leaving the screen mid-export cannot crash the app.

## Share target

The cache file is exposed through the existing FileProvider
(`${applicationId}.provider`) whose `cache-path` covers the whole cache
directory. The intent is `ACTION_SEND` with `image/png`, a read-permission flag,
and `Intent.createChooser` with the app's own share string.

## Tests

`GraphImageExporterTest` (JVM, no Robolectric):

- target-size math for landscape, portrait, and missing dimensions;
- JSON literal unescaping for newlines, quotes, backslashes, slashes and
  `\uXXXX`;
- filename sanitizing: punctuation replaced, case folded, length capped,
  null-safe defaults.

Rendering itself needs a real Android graphics stack, so it is verified on the
emulator: the exported PNG for an injected-logging fixture method came out
2400×1860, and the share sheet listed the usual targets.

## Limits

- The export is a snapshot at the default zoom. The SVG geometry is the
  document layout, not the current viewport, so panning/zooming the WebView does
  not change the output.
- Very large methods produce wide images; the 2400 px cap keeps memory bounded
  at the cost of small labels on huge graphs.
- AndroidSVG does not support every Graphviz output feature (for example, some
  advanced font features); ordinary DOT graphs render correctly.
