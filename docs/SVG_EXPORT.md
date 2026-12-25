# SVG export

The image viewer could display SVG but not turn it into anything usable in a
project. Editing an `.svg`/`.svgz` now offers **Export SVG**:

| Option | Output |
| --- | --- |
| PNG · 512 px | `<base>.png`, long edge 512, transparent background |
| PNG · 1024 px | same at 1024 |
| PNG · 2048 px | same at 2048 |
| Vector drawable XML | `<base>.vector.xml`, an Android `<vector>` resource |

Outputs are written next to the source and never overwrite an existing file. The
name becomes `icon-2.png`, `icon-3.png`, and so on. PNG rendering goes through the
same AndroidSVG path as the viewer, with the checkerboard switched off.

## SVG → vector drawable

`SvgVectorConverter` parses the document with a secured `DocumentBuilder`
(external entities and DTD loading off). It emits one `<path>` per drawable shape.
Supported elements:

- `path` — the `d` attribute is copied verbatim;
- `rect`, including `rx`/`ry` rounded corners (arcs are emitted);
- `circle`, `ellipse` (two arcs);
- `line`, `polyline`, `polygon`;
- `g`, `a`, nested `svg` — recursed, with the cumulative transform emitted as a
  wrapping `<group>`.

Supported presentation, as attributes or inside `style`: `fill`, `fill-opacity`,
`fill-rule`, `stroke`, `stroke-width`, `stroke-opacity`, `stroke-linecap`,
`stroke-linejoin`, `opacity`, `display`, `visibility`. Colors accept `#rgb`,
`#rrggbb`, `#rrggbbaa`, `rgb(...)`, `none` and the common CSS names. A gradient
fill (`url(#id)`) borrows the first `<stop>` color so the shape keeps a
representative tint.

Transforms: `translate`, `scale`, `rotate` (with optional centre), `matrix`,
`skewX`, `skewY` — on groups and shapes alike. Decompose a combined matrix into
the vector-group attributes `translateX/Y`, `rotation`, `scaleX/Y`. A matrix with
shear cannot be expressed that way. Skip the transform with a warning and emit the
affected shapes untransformed. Do not vanish or silently produce wrong geometry.

Not converted, reported in the result's warnings: `text`, `image`, `use`,
`clipPath`, `mask`, `pattern`, `filter`, `marker`, `symbol`, and CSS class
selectors.

The viewport comes from `viewBox`; a non-zero `viewBox` origin becomes a root
translate group. Width/height without `viewBox` become the viewport. A document
with neither falls back to 24 × 24 dp with a warning.

## Tests and limits

`SvgVectorConverterTest` (29) covers the deterministic document, dimensions,
viewBox fallback, 24 dp default, and shape-to-path data. It also covers transforms
and rotation-matrix decomposition, sheared-group children kept untransformed with
a warning, and the `<style>`/clipPath/CSS-class warnings. Further cases: opacity
multiplication, short/alpha hex and named/rgb colors, gradient first stop,
`display:none`, `fill-rule=evenodd`. The last cases are the text warning, malformed
XML, non-SVG root, unique output naming, and vector write-back. `SvgRendererTest`
(3) covers SVG/SVGZ detection and size scaling.

The vector XML conversion has limits. Text, images, clip paths, masks, filters,
patterns and CSS classes are not converted. Gradient fills become their first stop
color. A sheared transform is dropped with a warning. Vector XML uses standard
`android:` namespace attributes only. Fill types beyond `evenOdd` are unsupported.
