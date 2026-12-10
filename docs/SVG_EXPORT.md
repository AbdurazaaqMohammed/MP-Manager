# SVG export

The image viewer could display SVG but not turn it into anything usable in a
project. Editing an `.svg`/`.svgz` now offers **Export SVG**:

| Option | Output |
| --- | --- |
| PNG · 512 px | `<base>.png`, long edge 512, transparent background |
| PNG · 1024 px | same at 1024 |
| PNG · 2048 px | same at 2048 |
| Vector drawable XML | `<base>.vector.xml`, an Android `<vector>` resource |

Outputs are written next to the source and never overwrite an existing file:
the name becomes `icon-2.png`, `icon-3.png`, and so on.

PNG rendering goes through the same AndroidSVG path as the viewer, with the
checkerboard switched off so transparent regions stay transparent.

## SVG → vector drawable

`SvgVectorConverter` parses the document with a secured `DocumentBuilder`
(external entities and DTD loading off) and emits one `<path>` per drawable
shape.

Supported elements:

- `path` — the `d` attribute is copied verbatim;
- `rect`, including `rx`/`ry` rounded corners (arcs are emitted);
- `circle`, `ellipse` (two arcs);
- `line`, `polyline`, `polygon`;
- `g`, `a`, nested `svg` — recursed, with the cumulative transform emitted as
  a wrapping `<group>`.

Supported presentation, as attributes or inside `style`: `fill`,
`fill-opacity`, `fill-rule`, `stroke`, `stroke-width`, `stroke-opacity`,
`stroke-linecap`, `stroke-linejoin`, `opacity`, `display`, `visibility`.
Colors accept `#rgb`, `#rrggbb`, `#rrggbbaa`, `rgb(...)`, `none` and the common
CSS names. A gradient fill (`url(#id)`) borrows the first `<stop>` color so the
shape keeps a representative tint.

Transforms: `translate`, `scale`, `rotate` (with optional centre), `matrix`,
`skewX` and `skewY`. A combined matrix is decomposed into the vector-group
attributes `translateX/Y`, `rotation`, `scaleX/Y`. A matrix with shear cannot
be expressed that way, so it is skipped with a warning instead of producing
wrong geometry.

Not converted, and reported in the result's warnings: `text`, `image`, `use`,
`clipPath`, `mask`, `pattern`, `filter`, `marker`, `symbol`, and CSS class
selectors.

The viewport comes from `viewBox`; a non-zero `viewBox` origin becomes a root
translate group. Width/height without `viewBox` become the viewport. A document
with neither falls back to 24 × 24 dp with a warning.

## Tests

`SvgVectorConverterTest` (23) — minimal deterministic document, px dimensions,
viewBox fallback, 24 dp default, circle/ellipse/sharp-rect/rounded-rect to path
data, line and polygon, translate group, rotation-matrix decomposition, sheared
transform warning, `style` fill/alpha, opacity multiplication, short hex/named/
rgb colors, gradient first stop, `display:none`, `fill-rule=evenodd`, viewBox
origin group, text warning, malformed XML, non-SVG root, unique output naming,
and vector write-back.

`SvgRendererTest` (3) continues to cover SVG/SVGZ detection and size scaling.

## Known limits

- Text, images, clip paths, masks, filters, patterns and CSS classes are not
  converted.
- Gradient fills become their first stop color, not a gradient.
- A sheared transform is skipped rather than rebaked per path command.
- Vector drawable XML uses HRD (hardware-accelerated) attributes only through
  standard `android:` namespace attributes; no `fillType` beyond `evenOdd`.
