package io.github.abdurazaaqmohammed.util.svg;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/**
 * Converts a subset of SVG into an Android {@code <vector>} drawable.
 *
 * <p>The viewer already rasterises SVG through AndroidSVG; this class builds
 * the other half of the pipeline: an editable vector resource. It walks the
 * document once and emits one {@code <path>} per drawable shape:
 *
 * <ul>
 *   <li>{@code path} — {@code d} is copied verbatim;</li>
 *   <li>{@code rect}, {@code circle}, {@code ellipse}, {@code line},
 *       {@code polyline}, {@code polygon} — converted to path data, including
 *       rounded rectangle corners;</li>
 *   <li>{@code g}, {@code a}, nested {@code svg} and transformed shapes —
 *       recursed/wrapped, with the transform emitted as a wrapping
 *       {@code <group>}.</li>
 * </ul>
 *
 * <p>Supported presentation: {@code fill}, {@code fill-opacity},
 * {@code fill-rule}, {@code stroke}, {@code stroke-width},
 * {@code stroke-opacity}, {@code stroke-linecap}, {@code stroke-linejoin},
 * {@code opacity}, {@code display}, {@code visibility}, both as attributes and
 * inside a {@code style} attribute. Transforms: {@code translate},
 * {@code scale}, {@code rotate} (with optional centre), {@code matrix} and
 * {@code skewX}/{@code skewY} — the last three only when the combined matrix
 * has no shear; a sheared matrix would need a per-point rebake of every path
 * command, so the transform is skipped with a warning and the affected
 * shapes are emitted untransformed instead of silently producing wrong
 * geometry.
 *
 * <p>Not converted, with a warning: text, images, patterns, filters, masks,
 * clip paths, markers and CSS class selectors. Gradient fills borrow the first
 * stop colour so an icon keeps its shape and a representative tint.
 *
 * <p>Output is deterministic (attribute order fixed, numbers trimmed) so tests
 * can compare whole documents.
 */
public final class SvgVectorConverter {

    /** Marker written when the source fell back to a default size. */
    public static final String WARNING_DEFAULT_SIZE = "svg has no width/height or viewBox; using 24dp";

    /** Refuses {@code .svgz} content larger than this after decompression. */
    public static final int MAX_SVG_BYTES = 32 * 1024 * 1024;

    private static final Map<String, String> NAMED_COLORS = namedColors();

    private SvgVectorConverter() {
    }

    /** Result of a conversion. */
    public static final class Result {
        private final String vectorXml;
        private final float widthDp;
        private final float heightDp;
        private final int pathCount;
        private final List<String> warnings;

        Result(String vectorXml, float widthDp, float heightDp, int pathCount, List<String> warnings) {
            this.vectorXml = vectorXml;
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.pathCount = pathCount;
            this.warnings = warnings;
        }

        /** Complete {@code <vector>} document, newline-terminated. */
        public String vectorXml() {
            return vectorXml;
        }

        public float widthDp() {
            return widthDp;
        }

        public float heightDp() {
            return heightDp;
        }

        public int pathCount() {
            return pathCount;
        }

        /** Non-fatal issues found while converting; empty when clean. */
        public List<String> warnings() {
            return warnings;
        }

        public boolean hasPaths() {
            return pathCount > 0;
        }
    }

    /** Converts an SVG document string. */
    public static Result convert(String svgXml) throws IOException {
        if (svgXml == null || svgXml.trim().isEmpty())
            throw new IOException("SVG document is empty");
        Document doc;
        try {
            doc = newBuilder().parse(new InputSource(new StringReader(svgXml)));
        } catch (SAXException e) {
            throw new IOException("SVG is not well-formed XML: " + e.getMessage(), e);
        }
        Element root = doc.getDocumentElement();
        if (root == null || !"svg".equals(localName(root)))
            throw new IOException("Root element is not <svg>");
        return new Walker().convert(root);
    }

    /** Converts an {@code .svg} or gzipped {@code .svgz} file. */
    public static Result convertFile(java.io.File file) throws IOException {
        if (file == null || !file.isFile())
            throw new IOException("SVG file not found: " + file);
        byte[] data;
        try (java.io.InputStream raw = new java.io.FileInputStream(file)) {
            java.io.BufferedInputStream buffered = new java.io.BufferedInputStream(raw, 8192);
            buffered.mark(2);
            int b0 = buffered.read();
            int b1 = buffered.read();
            buffered.reset();
            java.io.InputStream in = (b0 == 0x1F && b1 == 0x8B)
                    ? new java.util.zip.GZIPInputStream(buffered) : buffered;
            try (java.io.InputStream content = in) {
                data = readAll(content, MAX_SVG_BYTES);
            }
        }
        return convert(new String(data, java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * Writes the converted drawable next to {@code source}, named
     * {@code <base>.vector.xml}, without overwriting an existing file.
     */
    public static java.io.File writeVectorBeside(java.io.File source, Result result) throws IOException {
        java.io.File target = uniqueSibling(source, ".vector.xml");
        java.nio.file.Files.write(target.toPath(),
                result.vectorXml().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return target;
    }

    /** Returns {@code <base><suffix>}, appending {@code -2}, {@code -3}… when taken. */
    public static java.io.File uniqueSibling(java.io.File source, String suffix) {
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        java.io.File dir = source.getParentFile();
        java.io.File candidate = new java.io.File(dir, base + suffix);
        int counter = 2;
        while (candidate.exists()) {
            candidate = new java.io.File(dir, base + "-" + counter + suffix);
            counter++;
        }
        return candidate;
    }

    private static byte[] readAll(java.io.InputStream in, int maxBytes) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(8192);
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("SVG exceeds " + maxBytes + " bytes after decompression");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static DocumentBuilder newBuilder() throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setExpandEntityReferences(false);
            trySetFeature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
            trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            // JAXP accessExternal* properties (XMLConstants.ACCESS_EXTERNAL_*
            // are absent from Android's stub, hence the literal names).
            trySetAttribute(factory, "http://www.oracle.com/xml/jaxp/properties/accessExternalDTD", "");
            trySetAttribute(factory, "http://www.oracle.com/xml/jaxp/properties/accessExternalSchema", "");
            return factory.newDocumentBuilder();
        } catch (ParserConfigurationException e) {
            throw new IOException("XML parser unavailable: " + e.getMessage(), e);
        }
    }

    private static void trySetAttribute(DocumentBuilderFactory factory, String name, Object value) {
        try {
            factory.setAttribute(name, value);
        } catch (IllegalArgumentException ignored) {
            // Optional JAXP hardening; feature flags above still apply.
        }
    }

    private static void trySetFeature(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (ParserConfigurationException ignored) {
            // Older parsers may not know every feature; secure processing stays on
            // whenever the platform supports it.
        }
    }

    // ---------------------------------------------------------------------
    // walk
    // ---------------------------------------------------------------------

    private static final class Walker {
        private final StringBuilder body = new StringBuilder(1024);
        private final List<String> warnings = new ArrayList<>();
        private final Map<String, String> gradientColors = new HashMap<>();
        private int pathCount;
        private int indent;
        private int svgWarned;

        Result convert(Element root) {
            indexIds(root);
            float[] viewBox = parseViewBox(attr(root, "viewBox"));
            float width = length(attr(root, "width"), -1f);
            float height = length(attr(root, "height"), -1f);
            if ((width <= 0f || height <= 0f) && viewBox != null) {
                width = viewBox[2];
                height = viewBox[3];
            }
            if (width <= 0f || height <= 0f) {
                width = 24f;
                height = 24f;
                warn("", WARNING_DEFAULT_SIZE);
            }
            float viewportW = viewBox != null ? viewBox[2] : width;
            float viewportH = viewBox != null ? viewBox[3] : height;
            if (viewportW <= 0f || viewportH <= 0f) {
                viewportW = width;
                viewportH = height;
            }

            boolean rootGroup = viewBox != null && (viewBox[0] != 0f || viewBox[1] != 0f);
            Style rootStyle = Style.INHERITED.derive(root, gradientColors);
            if (rootStyle.hidden) {
                // A hidden root renders nothing; produce an empty drawable anyway
                // so callers still get a valid size.
                rootStyle = Style.INHERITED;
            }
            if (rootGroup) {
                openGroup("translate(" + num(-viewBox[0]) + " " + num(-viewBox[1]) + ")", null);
                indent++;
            }
            walkChildren(root, rootStyle);
            if (rootGroup) {
                indent--;
                closeGroup();
            }

            StringBuilder out = new StringBuilder(body.length() + 320);
            out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
            out.append("<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
            out.append("    android:width=\"").append(num(width)).append("dp\"\n");
            out.append("    android:height=\"").append(num(height)).append("dp\"\n");
            out.append("    android:viewportWidth=\"").append(num(viewportW)).append("\"\n");
            out.append("    android:viewportHeight=\"").append(num(viewportH)).append("\">\n");
            out.append(body);
            out.append("</vector>\n");
            return new Result(out.toString(), width, height, pathCount, warnings);
        }

        private void indexIds(Element element) {
            String id = attr(element, "id");
            String name = localName(element);
            if (("linearGradient".equals(name) || "radialGradient".equals(name)) && !id.isEmpty()) {
                rememberGradient(id, element);
            }
            NodeList children = element.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node instanceof Element child) indexIds(child);
            }
        }

        private void rememberGradient(String id, Element gradient) {
            if (gradientColors.containsKey(id)) return;
            Element stop = firstChild(gradient, "stop");
            if (stop == null) return;
            String color = attr(stop, "stop-color");
            if (color.isEmpty()) color = styleValue(attr(stop, "style"), "stop-color");
            if (color.isEmpty()) color = "#000000";
            String resolved = color(color, true, gradientColors);
            if (resolved != null) gradientColors.put(id, resolved);
        }

        private Style style(Element element, Style inherited) {
            return inherited.derive(element, gradientColors);
        }

        private void walkChildren(Element parent, Style inherited) {
            NodeList children = parent.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (!(node instanceof Element child)) continue;
                walk(child, inherited);
            }
        }

        private void walk(Element element, Style inherited) {
            String name = localName(element);
            if (!attr(element, "class").isEmpty()) {
                warnOnce("svg", "CSS class selectors are not applied");
            }
            switch (name) {
                case "title":
                case "desc":
                case "metadata":
                case "defs":
                case "linearGradient":
                case "radialGradient":
                case "script":
                    return;
                case "style":
                    warnOnce("svg", "embedded <style>/CSS is not applied; presentation attributes only");
                    return;
                case "clipPath":
                    warnOnce("svg", "clipPath clipping is not applied");
                    return;
                case "mask":
                    warnOnce("svg", "mask effects are not applied");
                    return;
                case "pattern":
                    warnOnce("svg", "pattern fills are approximated with a flat colour");
                    return;
                case "filter":
                    warnOnce("svg", "filter effects are not applied");
                    return;
                case "marker":
                    warnOnce("svg", "markers are not converted");
                    return;
                case "symbol":
                    warnOnce("svg", "symbol definitions are not converted (no <use> instantiation)");
                    return;
                case "g":
                case "a":
                case "svg":
                    walkGroup(element, inherited);
                    return;
                default:
                    break;
            }
            Style style = style(element, inherited);
            if (style.hidden) return;
            String pathData = pathData(element);
            if (pathData == null) {
                if ("text".equals(name) || "tspan".equals(name)) {
                    warnOnce("svg", "text elements are not converted");
                } else if ("image".equals(name)) {
                    warnOnce("svg", "image elements are not converted");
                } else if ("use".equals(name)) {
                    warnOnce("svg", "use references are not converted");
                } else {
                    warnOnce("svg", "unsupported element <" + name + "> skipped");
                }
                return;
            }
            // Shape-level transforms wrap the emitted path in a group, like
            // group transforms; identity/shear fall back to untransformed.
            String transform = attr(element, "transform");
            boolean grouped = !transform.isEmpty() && openGroup(transform, element);
            if (grouped) indent++;
            emitPath(element, style, pathData);
            if (grouped) {
                indent--;
                closeGroup();
            }
        }

        private void walkGroup(Element element, Style inherited) {
            Style style = style(element, inherited);
            if (style.hidden) return;
            String transform = attr(element, "transform");
            // Identity/shear/unparseable transforms emit no group, but the
            // children are still walked (untransformed) rather than dropped.
            boolean grouped = !transform.isEmpty() && openGroup(transform, element);
            if (grouped) indent++;
            walkChildren(element, style);
            if (grouped) {
                indent--;
                closeGroup();
            }
        }

        private boolean openGroup(String transform, Element source) {
            float[] m = parseTransform(transform);
            if (m == null) {
                warn(source, "unparseable transform \"" + transform + "\"; children emitted untransformed");
                return false;
            }
            if (isIdentity(m)) return false;
            float[] trs = decompose(m);
            if (trs == null) {
                warn(source, "transform with shear cannot be expressed as a vector group; children emitted untransformed");
                return false;
            }
            pad();
            String continuation = padString() + "       ";
            body.append("<group android:translateX=\"")
                    .append(num(trs[2])).append("\"\n")
                    .append(continuation).append("android:translateY=\"").append(num(trs[3])).append("\"");
            if (trs[4] != 0f) body.append("\n").append(continuation).append("android:rotation=\"").append(num(trs[4])).append("\"");
            if (trs[0] != 1f) body.append("\n").append(continuation).append("android:scaleX=\"").append(num(trs[0])).append("\"");
            if (trs[1] != 1f) body.append("\n").append(continuation).append("android:scaleY=\"").append(num(trs[1])).append("\"");
            body.append(">\n");
            return true;
        }

        private void closeGroup() {
            pad();
            body.append("</group>\n");
        }

        private void emitPath(Element element, Style style, String pathData) {
            if (style.fill == null && style.stroke == null) return;
            pathCount++;
            pad();
            body.append("<path\n");
            String continuation = padString() + "    ";
            body.append(continuation).append("android:pathData=\"").append(escape(pathData)).append("\"");
            if ("evenodd".equals(style.fillRule)) body.append("\n").append(continuation).append("android:fillType=\"evenOdd\"");
            if (style.fill != null) body.append("\n").append(continuation).append("android:fillColor=\"").append(style.fill).append("\"");
            if (style.fillAlpha != 1f)
                body.append("\n").append(continuation).append("android:fillAlpha=\"").append(num(style.fillAlpha)).append("\"");
            if (style.stroke != null) {
                body.append("\n").append(continuation).append("android:strokeColor=\"").append(style.stroke).append("\"");
                body.append("\n").append(continuation).append("android:strokeWidth=\"").append(num(style.strokeWidth)).append("\"");
                if (style.strokeAlpha != 1f)
                    body.append("\n").append(continuation).append("android:strokeAlpha=\"").append(num(style.strokeAlpha)).append("\"");
                if (!style.lineCap.isEmpty())
                    body.append("\n").append(continuation).append("android:strokeLineCap=\"").append(style.lineCap).append("\"");
                if (!style.lineJoin.isEmpty())
                    body.append("\n").append(continuation).append("android:strokeLineJoin=\"").append(style.lineJoin).append("\"");
            }
            body.append(" />\n");
        }

        private void pad() {
            for (int i = 0; i < indent; i++) body.append("    ");
        }

        private String padString() {
            StringBuilder s = new StringBuilder(indent * 4);
            for (int i = 0; i < indent; i++) s.append("    ");
            return s.toString();
        }

        private void warn(Element element, String message) {
            String id = element == null ? "" : attr(element, "id");
            warn(id, message);
        }

        private void warn(String key, String message) {
            if (warnings.size() >= 20) return;
            String entry = key.isEmpty() ? message : "#" + key + ": " + message;
            if (!warnings.contains(entry)) warnings.add(entry);
        }

        private void warnOnce(String key, String message) {
            if (svgWarned >= 20) return;
            if (!warnings.contains(message)) {
                warnings.add(message);
                svgWarned++;
            }
        }
    }

    // ---------------------------------------------------------------------
    // shapes
    // ---------------------------------------------------------------------

    private static String pathData(Element element) {
        switch (localName(element)) {
            case "path": {
                String d = attr(element, "d").trim();
                return d.isEmpty() ? null : d;
            }
            case "rect": {
                float x = length(attr(element, "x"), 0f);
                float y = length(attr(element, "y"), 0f);
                float w = length(attr(element, "width"), -1f);
                float h = length(attr(element, "height"), -1f);
                if (w <= 0f || h <= 0f) return null;
                float rx = length(attr(element, "rx"), -1f);
                float ry = length(attr(element, "ry"), -1f);
                if (rx < 0f && ry >= 0f) rx = ry;
                if (ry < 0f && rx >= 0f) ry = rx;
                rx = Math.min(Math.max(rx, 0f), w / 2f);
                ry = Math.min(Math.max(ry, 0f), h / 2f);
                if (rx == 0f || ry == 0f)
                    return "M " + num(x) + "," + num(y) + " h " + num(w) + " v " + num(h)
                            + " h " + num(-w) + " Z";
                return "M " + num(x + rx) + "," + num(y)
                        + " h " + num(w - 2 * rx)
                        + " a " + num(rx) + "," + num(ry) + " 0 0 1 " + num(rx) + "," + num(ry)
                        + " v " + num(h - 2 * ry)
                        + " a " + num(rx) + "," + num(ry) + " 0 0 1 " + num(-rx) + "," + num(ry)
                        + " h " + num(-(w - 2 * rx))
                        + " a " + num(rx) + "," + num(ry) + " 0 0 1 " + num(-rx) + "," + num(-ry)
                        + " v " + num(-(h - 2 * ry))
                        + " a " + num(rx) + "," + num(ry) + " 0 0 1 " + num(rx) + "," + num(-ry)
                        + " Z";
            }
            case "circle": {
                float cx = length(attr(element, "cx"), 0f);
                float cy = length(attr(element, "cy"), 0f);
                float r = length(attr(element, "r"), -1f);
                return r <= 0f ? null : ellipsePath(cx, cy, r, r);
            }
            case "ellipse": {
                float cx = length(attr(element, "cx"), 0f);
                float cy = length(attr(element, "cy"), 0f);
                float rx = length(attr(element, "rx"), -1f);
                float ry = length(attr(element, "ry"), -1f);
                return (rx <= 0f || ry <= 0f) ? null : ellipsePath(cx, cy, rx, ry);
            }
            case "line": {
                return "M " + num(length(attr(element, "x1"), 0f)) + ","
                        + num(length(attr(element, "y1"), 0f)) + " L "
                        + num(length(attr(element, "x2"), 0f)) + ","
                        + num(length(attr(element, "y2"), 0f));
            }
            case "polyline":
            case "polygon": {
                float[] points = points(attr(element, "points"));
                if (points == null || points.length < 4) return null;
                StringBuilder d = new StringBuilder("M ");
                d.append(num(points[0])).append(',').append(num(points[1]));
                for (int i = 2; i + 1 < points.length; i += 2) {
                    d.append(" L ").append(num(points[i])).append(',').append(num(points[i + 1]));
                }
                if ("polygon".equals(localName(element))) d.append(" Z");
                return d.toString();
            }
            default:
                return null;
        }
    }

    private static String ellipsePath(float cx, float cy, float rx, float ry) {
        return "M " + num(cx - rx) + "," + num(cy)
                + " a " + num(rx) + "," + num(ry) + " 0 1 0 " + num(2 * rx) + ",0"
                + " a " + num(rx) + "," + num(ry) + " 0 1 0 " + num(-2 * rx) + ",0"
                + " Z";
    }

    private static float[] points(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        float[] values = numbers(raw);
        if (values.length < 4) return null;
        return (values.length & 1) != 0 ? Arrays.copyOf(values, values.length - 1) : values;
    }

    // ---------------------------------------------------------------------
    // style
    // ---------------------------------------------------------------------

    private static final class Style {
        static final Style INHERITED = new Style();

        String fill = "#000000";
        String stroke;
        float strokeWidth = 1f;
        float fillAlpha = 1f;
        float strokeAlpha = 1f;
        String fillRule;
        String lineCap = "";
        String lineJoin = "";
        boolean hidden;

        Style derive(Element element, Map<String, String> gradients) {
            Style s = new Style();
            s.fill = fill;
            s.stroke = stroke;
            s.strokeWidth = strokeWidth;
            s.fillAlpha = fillAlpha;
            s.strokeAlpha = strokeAlpha;
            s.fillRule = fillRule;
            s.lineCap = lineCap;
            s.lineJoin = lineJoin;
            s.hidden = hidden;

            Map<String, String> props = new HashMap<>();
            for (String name : new String[]{"fill", "fill-opacity", "fill-rule", "stroke",
                    "stroke-width", "stroke-opacity", "stroke-linecap", "stroke-linejoin",
                    "opacity", "display", "visibility", "style"}) {
                String value = attr(element, name);
                if (!value.isEmpty()) props.put(name, value);
            }
            String inlineStyle = props.remove("style");
            if (inlineStyle != null) {
                for (String decl : inlineStyle.split(";")) {
                    int colon = decl.indexOf(':');
                    if (colon <= 0) continue;
                    props.put(decl.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                            decl.substring(colon + 1).trim());
                }
            }

            String display = props.get("display");
            if ("none".equals(display)) s.hidden = true;
            if ("hidden".equals(props.get("visibility")) || "collapse".equals(props.get("visibility")))
                s.hidden = true;
            if (s.hidden) return s;

            float opacity = parseAlpha(props.get("opacity"), 1f);
            if (props.containsKey("fill")) {
                String color = color(props.get("fill"), true, gradients);
                s.fill = color;
            }
            if (props.containsKey("stroke")) {
                s.stroke = color(props.get("stroke"), false, gradients);
            }
            if (props.containsKey("stroke-width")) {
                s.strokeWidth = length(props.get("stroke-width"), s.strokeWidth);
                if (s.strokeWidth < 0f) s.strokeWidth = 0f;
            }
            if (props.containsKey("fill-opacity"))
                s.fillAlpha = parseAlpha(props.get("fill-opacity"), s.fillAlpha);
            if (props.containsKey("stroke-opacity"))
                s.strokeAlpha = parseAlpha(props.get("stroke-opacity"), s.strokeAlpha);
            float inherited = s.fillAlpha;
            s.fillAlpha = clamp(inherited * opacity);
            s.strokeAlpha = clamp(s.strokeAlpha * opacity);
            if (props.containsKey("fill-rule")) s.fillRule = props.get("fill-rule");
            String cap = props.get("stroke-linecap");
            if (cap != null && (cap.equals("round") || cap.equals("square") || cap.equals("butt")))
                s.lineCap = cap;
            String join = props.get("stroke-linejoin");
            if (join != null && (join.equals("round") || join.equals("bevel") || join.equals("miter")))
                s.lineJoin = join;
            return s;
        }
    }

    private static String color(String raw, boolean fill, Map<String, String> gradients) {
        if (raw == null) return fill ? "#000000" : null;
        String value = raw.trim();
        if (value.isEmpty()) return fill ? "#000000" : null;
        if (value.startsWith("url(")) {
            // Gradient or pattern reference: the first stop is a reasonable
            // stand-in for a single flat tint.
            String id = gradientId(value);
            String stop = id == null ? null : gradients.get(id);
            return stop != null ? stop : (fill ? "#000000" : null);
        }
        if ("none".equals(value) || "transparent".equals(value)) return null;
        if (value.startsWith("#")) {
            String hex = value.substring(1);
            if (hex.length() == 3) {
                StringBuilder expanded = new StringBuilder(6);
                for (int i = 0; i < 3; i++) {
                    char c = hex.charAt(i);
                    expanded.append(c).append(c);
                }
                return "#" + expanded.toString().toUpperCase(Locale.ROOT);
            }
            if (hex.length() == 4) {
                // CSS #RGBA -> Android #AARRGGBB (alpha nibble first, doubled).
                StringBuilder expanded = new StringBuilder(8);
                expanded.append(hex.charAt(3)).append(hex.charAt(3));
                for (int i = 0; i < 3; i++) {
                    char c = hex.charAt(i);
                    expanded.append(c).append(c);
                }
                return "#" + expanded.toString().toUpperCase(Locale.ROOT);
            }
            if (hex.length() == 6) return "#" + hex.toUpperCase(Locale.ROOT);
            if (hex.length() == 8) {
                // SVG #RRGGBBAA -> Android #AARRGGBB (alpha moves to the front).
                return "#" + (hex.substring(6) + hex.substring(0, 6)).toUpperCase(Locale.ROOT);
            }
            return fill ? "#000000" : null;
        }
        String named = NAMED_COLORS.get(value.toLowerCase(Locale.ROOT));
        if (named != null) return named;
        if (value.startsWith("rgb")) {
            String camel = value.replace(" ", "");
            int open = camel.indexOf('(');
            int close = camel.lastIndexOf(')');
            if (open > 0 && close > open) {
                String[] parts = camel.substring(open + 1, close).split(",");
                if (parts.length >= 3) {
                    try {
                        int r = channel(parts[0]);
                        int g = channel(parts[1]);
                        int b = channel(parts[2]);
                        return String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b);
                    } catch (NumberFormatException ignored) {
                        // fall through to the default
                    }
                }
            }
        }
        return fill ? "#000000" : null;
    }

    private static int channel(String raw) {
        String value = raw.trim();
        if (value.endsWith("%"))
            return Math.round(Float.parseFloat(value.substring(0, value.length() - 1)) * 2.55f);
        return Math.min(255, Math.max(0, Math.round(Float.parseFloat(value))));
    }

    private static String gradientId(String url) {
        int open = url.indexOf('#');
        int close = url.indexOf(')', open + 1);
        if (open < 0) return null;
        return close > open ? url.substring(open + 1, close) : url.substring(open + 1);
    }

    private static Element firstChild(Element element, String name) {
        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node instanceof Element child && name.equals(localName(child))) return child;
        }
        return null;
    }

    private static String styleValue(String style, String key) {
        if (style == null || style.isEmpty()) return "";
        for (String decl : style.split(";")) {
            int colon = decl.indexOf(':');
            if (colon <= 0) continue;
            if (decl.substring(0, colon).trim().equalsIgnoreCase(key))
                return decl.substring(colon + 1).trim();
        }
        return "";
    }

    private static float parseAlpha(String raw, float fallback) {
        if (raw == null || raw.trim().isEmpty()) return fallback;
        String value = raw.trim();
        try {
            if (value.endsWith("%"))
                return clamp(Float.parseFloat(value.substring(0, value.length() - 1)) / 100f);
            return clamp(Float.parseFloat(value));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    // ---------------------------------------------------------------------
    // transforms
    // ---------------------------------------------------------------------

    /** Parses a transform list into an affine matrix {@code [a b c d e f]}. */
    static float[] parseTransform(String raw) {
        if (raw == null || raw.trim().isEmpty()) return new float[]{1, 0, 0, 1, 0, 0};
        float[] m = {1, 0, 0, 1, 0, 0};
        int i = 0;
        int len = raw.length();
        while (i < len) {
            while (i < len && !Character.isLetter(raw.charAt(i))) i++;
            int nameStart = i;
            while (i < len && (Character.isLetter(raw.charAt(i)) || raw.charAt(i) == '-')) i++;
            if (i == nameStart) break;
            String name = raw.substring(nameStart, i);
            while (i < len && raw.charAt(i) != '(') i++;
            if (i >= len) break;
            int open = i;
            while (i < len && raw.charAt(i) != ')') i++;
            if (i >= len) break;
            float[] args = numbers(raw.substring(open + 1, i));
            i++;
            float[] step = step(name, args);
            if (step == null) return null;
            m = multiply(m, step);
        }
        return m;
    }

    private static float[] step(String name, float[] args) {
        switch (name) {
            case "translate": {
                if (args.length < 1) return null;
                float tx = args[0];
                float ty = args.length > 1 ? args[1] : 0f;
                return new float[]{1, 0, 0, 1, tx, ty};
            }
            case "scale": {
                if (args.length < 1) return null;
                float sx = args[0];
                float sy = args.length > 1 ? args[1] : sx;
                return new float[]{sx, 0, 0, sy, 0, 0};
            }
            case "rotate": {
                if (args.length < 1) return null;
                double rad = Math.toRadians(args[0]);
                float cos = (float) Math.cos(rad);
                float sin = (float) Math.sin(rad);
                float[] rotate = {cos, sin, -sin, cos, 0, 0};
                if (args.length >= 3) {
                    float cx = args[1];
                    float cy = args[2];
                    float[] back = {1, 0, 0, 1, -cx, -cy};
                    float[] forward = {1, 0, 0, 1, cx, cy};
                    return multiply(multiply(forward, rotate), back);
                }
                return rotate;
            }
            case "matrix": {
                if (args.length < 6) return null;
                return new float[]{args[0], args[1], args[2], args[3], args[4], args[5]};
            }
            case "skewX": {
                if (args.length < 1) return null;
                return new float[]{1, 0, (float) Math.tan(Math.toRadians(args[0])), 1, 0, 0};
            }
            case "skewY": {
                if (args.length < 1) return null;
                return new float[]{1, (float) Math.tan(Math.toRadians(args[0])), 0, 1, 0, 0};
            }
            default:
                return null;
        }
    }

    private static float[] multiply(float[] a, float[] b) {
        return new float[]{
                a[0] * b[0] + a[2] * b[1],
                a[1] * b[0] + a[3] * b[1],
                a[0] * b[2] + a[2] * b[3],
                a[1] * b[2] + a[3] * b[3],
                a[0] * b[4] + a[2] * b[5] + a[4],
                a[1] * b[4] + a[3] * b[5] + a[5]
        };
    }

    /** Decomposes into {@code [scaleX, scaleY, translateX, translateY, rotationDeg]}, or null on shear. */
    static float[] decompose(float[] m) {
        float a = m[0], b = m[1], c = m[2], d = m[3];
        float sx = (float) Math.hypot(a, b);
        if (sx < 1e-6f) {
            sx = 0f;
            float sy = (float) Math.hypot(c, d);
            if (sy < 1e-6f) return new float[]{0f, 0f, m[4], m[5], 0f};
            float rotation = (float) Math.toDegrees(Math.atan2(-c, d));
            return new float[]{0f, sy, m[4], m[5], rotation};
        }
        float rotation = (float) Math.toDegrees(Math.atan2(b, a));
        float sy = (a * d - b * c) / sx;
        float cos = (float) Math.cos(Math.toRadians(rotation));
        float sin = (float) Math.sin(Math.toRadians(rotation));
        float ra = cos * sx;
        float rb = sin * sx;
        float rc = -sin * sy;
        float rd = cos * sy;
        float tolerance = 1e-3f * Math.max(1f, Math.max(Math.abs(a), Math.abs(d)));
        if (Math.abs(ra - a) > tolerance || Math.abs(rb - b) > tolerance
                || Math.abs(rc - c) > tolerance || Math.abs(rd - d) > tolerance) {
            return null;
        }
        return new float[]{sx, sy, m[4], m[5], rotation};
    }

    private static boolean isIdentity(float[] m) {
        return m[0] == 1f && m[1] == 0f && m[2] == 0f && m[3] == 1f && m[4] == 0f && m[5] == 0f;
    }

    /**
     * Tokenizes an SVG number list. Separators are whitespace/commas, but a
     * sign or a second decimal point also starts a new number, so compact
     * forms like {@code "10-5"} and {@code ".5.5"} parse correctly instead of
     * failing the whole list. Any other character invalidates the list.
     */
    private static float[] numbers(String raw) {
        List<Float> values = new ArrayList<>();
        int i = 0;
        int len = raw.length();
        while (i < len) {
            char c = raw.charAt(i);
            if (c == ',' || Character.isWhitespace(c)) {
                i++;
                continue;
            }
            int start = i;
            if (c == '+' || c == '-') i++;
            boolean anyDigit = false;
            boolean anyDot = false;
            while (i < len) {
                char ch = raw.charAt(i);
                if (Character.isDigit(ch)) {
                    anyDigit = true;
                    i++;
                } else if (ch == '.' && !anyDot) {
                    anyDot = true;
                    i++;
                } else {
                    break;
                }
            }
            if (!anyDigit) return new float[0];
            if (i < len && (raw.charAt(i) == 'e' || raw.charAt(i) == 'E')) {
                int j = i + 1;
                if (j < len && (raw.charAt(j) == '+' || raw.charAt(j) == '-')) j++;
                int expStart = j;
                while (j < len && Character.isDigit(raw.charAt(j))) j++;
                if (j == expStart) return new float[0];
                i = j;
            }
            try {
                values.add(Float.parseFloat(raw.substring(start, i)));
            } catch (NumberFormatException e) {
                return new float[0];
            }
        }
        float[] out = new float[values.size()];
        for (int k = 0; k < out.length; k++) out[k] = values.get(k);
        return out;
    }

    private static float[] parseViewBox(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        float[] values = numbers(raw);
        if (values.length != 4) return null;
        if (values[2] <= 0f || values[3] <= 0f) return null;
        return values;
    }

    private static float length(String raw, float fallback) {
        if (raw == null) return fallback;
        String value = raw.trim();
        if (value.isEmpty()) return fallback;
        // Only plain numbers and px are user units. Other units (cm, %, …)
        // must not be silently reinterpreted as dp; use the fallback instead.
        if (value.endsWith("px")) {
            value = value.substring(0, value.length() - 2).trim();
            if (value.isEmpty()) return fallback;
        } else {
            char last = value.charAt(value.length() - 1);
            if (Character.isLetter(last) || last == '%') return fallback;
        }
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String num(float value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e7f) {
            return String.valueOf((long) value);
        }
        String text = String.format(Locale.ROOT, "%.3f", value);
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '0') end--;
        if (end > 0 && text.charAt(end - 1) == '.') end--;
        return text.substring(0, end);
    }

    // ---------------------------------------------------------------------
    // DOM helpers
    // ---------------------------------------------------------------------

    private static String localName(Element element) {
        String name = element.getLocalName();
        if (name == null) name = element.getNodeName();
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static String attr(Element element, String name) {
        String value = element.getAttribute(name);
        return value == null ? "" : value;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static Map<String, String> namedColors() {
        Map<String, String> map = new HashMap<>();
        for (String[] pair : new String[][]{
                {"black", "#000000"}, {"silver", "#C0C0C0"}, {"gray", "#808080"},
                {"grey", "#808080"}, {"white", "#FFFFFF"}, {"maroon", "#800000"},
                {"red", "#FF0000"}, {"purple", "#800080"}, {"fuchsia", "#FF00FF"},
                {"magenta", "#FF00FF"}, {"green", "#008000"}, {"lime", "#00FF00"},
                {"olive", "#808000"}, {"yellow", "#FFFF00"}, {"navy", "#000080"},
                {"blue", "#0000FF"}, {"teal", "#008080"}, {"aqua", "#00FFFF"},
                {"cyan", "#00FFFF"}, {"orange", "#FFA500"}, {"brown", "#A52A2A"},
                {"pink", "#FFC0CB"}, {"gold", "#FFD700"}, {"indigo", "#4B0082"},
                {"violet", "#EE82EE"}, {"darkgray", "#A9A9A9"}, {"darkgrey", "#A9A9A9"},
                {"lightgray", "#D3D3D3"}, {"lightgrey", "#D3D3D3"}
        }) {
            map.put(pair[0], pair[1]);
        }
        return map;
    }
}
