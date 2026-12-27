package io.github.abdurazaaqmohammed.feature.reader;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipFile;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * pptx deck loader for {@link OfficeDocEngine}. Zero-dependency: ZIP + XML
 * pull parsing only. One preview unit per slide; each slide renders as a
 * fixed 16:9 canvas of absolutely positioned child divs for text shapes.
 * Pictures, graphic frames and group shapes are skipped in this slice.
 */
final class PptxLoader {

    /** Slide cap for one deck. Do not parse past this count. */
    private static final int MAX_SLIDES = 256;

    private PptxLoader() {}

    /** Parse {@code book} and append one unit per slide via {@code engine.addUnit}. */
    static void load(File book, OfficeDocEngine engine) throws Exception {
        try (ZipFile zip = new ZipFile(book)) {
            byte[] presBytes = TextBookEngine.readEntry(zip, "ppt/presentation.xml");
            if (presBytes == null) throw new IOException("PPTX presentation part missing");
            long cx = 12192000L;
            List<String> slideRids = new ArrayList<>();
            XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(presBytes));
            boolean inList = false;
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
                String name = TextBookEngine.local(parser);
                if (event == XmlPullParser.START_TAG) {
                    if (name.equals("sldSz")) {
                        long v = attrLong(parser, "cx", 0);
                        if (v > 0) cx = v;
                    } else if (name.equals("sldIdLst")) {
                        inList = true;
                    } else if (inList && name.equals("sldId")) {
                        String rid = attrRid(parser);
                        if (rid != null && !rid.isEmpty()) slideRids.add(rid);
                    }
                } else if (event == XmlPullParser.END_TAG && name.equals("sldIdLst")) {
                    inList = false;
                }
            }
            Map<String, String> rels = readRels(zip, "ppt/_rels/presentation.xml.rels");
            OfficeDiagnosticLog.log(null, "pptx slides=%d rels=%d cx=%d",
                    slideRids.size(), rels.size(), cx);
            double pxPerEmu = 960.0 / cx;
            int position = 0;
            for (String rid : slideRids) {
                // Stop at the slide cap. Do not parse unbounded decks.
                if (position >= MAX_SLIDES) break;
                position++;
                String target = rels.get(rid);
                if (target == null) continue;
                String part = resolvePath("ppt", target);
                if (part == null) continue;
                byte[] slideBytes = TextBookEngine.readEntry(zip, part);
                if (slideBytes == null) continue;
                SlideOut out = parseSlide(slideBytes, pxPerEmu, position);
                engine.addUnit(out.title, out.html, out.text, new OfficeDocEngine.PageSpec(960, 540));
            }
        }
    }

    /** One parsed slide: title, HTML body and plain text. */
    private static final class SlideOut {
        final String title;
        final String html;
        final String text;

        SlideOut(String title, String html, String text) {
            this.title = title;
            this.html = html;
            this.text = text;
        }
    }

    /** Parses one slide XML into text-shape divs on a fixed 960x540 canvas. */
    private static SlideOut parseSlide(byte[] xml, double pxPerEmu, int position) throws Exception {
        StringBuilder html = new StringBuilder();
        StringBuilder text = new StringBuilder();
        String firstLine = null;
        html.append("<div style=\"position:relative;width:960px;height:540px;background:#FFFFFF\">");
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event != XmlPullParser.START_TAG) continue;
            if (name.equals("sp")) {
                ShapeOut shape = parseTextShape(parser, pxPerEmu);
                if (shape != null) {
                    html.append(shape.html);
                    if (firstLine == null && !shape.text.isEmpty()) firstLine = shape.text;
                    if (shape.text.length() > 0) {
                        if (text.length() > 0) text.append('\n');
                        text.append(shape.text);
                    }
                }
            } else if (name.equals("pic") || name.equals("graphicFrame") || name.equals("grpSp")) {
                skipElement(parser);
            }
        }
        html.append("</div>");
        String title;
        if (firstLine != null && firstLine.length() <= 80) {
            title = firstLine;
        } else {
            title = "Slide " + position;
        }
        return new SlideOut(title, html.toString(), text.toString());
    }

    /** Text shape output: positioned div HTML plus its plain text line. */
    private static final class ShapeOut {
        final String html;
        final String text;

        ShapeOut(String html, String text) {
            this.html = html;
            this.text = text;
        }
    }

    /**
     * Parses one {@code <p:sp>} text shape. Emits a positioned div with
     * inline styles for size, fill, font and alignment.
     */
    private static ShapeOut parseTextShape(XmlPullParser parser, double pxPerEmu) throws Exception {
        long offX = 0, offY = 0, extCx = 0, extCy = 0;
        boolean haveGeom = false;
        String fill = null;
        boolean inSpPr = false;
        boolean inXfrm = false;
        boolean inTxBody = false;
        boolean inPara = false;
        boolean inRun = false;
        boolean inRunProps = false;
        int runHtmlStart = 0;
        String align = null;
        RunStyle cur = new RunStyle();
        StringBuilder paraHtml = new StringBuilder();
        StringBuilder paraText = new StringBuilder();
        StringBuilder allHtml = new StringBuilder();
        StringBuilder allText = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("spPr")) {
                    inSpPr = true;
                } else if (inSpPr && name.equals("xfrm")) {
                    inXfrm = true;
                } else if (inXfrm && name.equals("off")) {
                    offX = attrLong(parser, "x", 0);
                    offY = attrLong(parser, "y", 0);
                    haveGeom = true;
                } else if (inXfrm && name.equals("ext")) {
                    extCx = attrLong(parser, "cx", 0);
                    extCy = attrLong(parser, "cy", 0);
                } else if (inSpPr && name.equals("solidFill")) {
                    fill = readColor(parser);
                } else if (name.equals("txBody")) {
                    inTxBody = true;
                } else if (inTxBody && name.equals("p")) {
                    inPara = true;
                    align = null;
                    paraHtml.setLength(0);
                    paraText.setLength(0);
                } else if (inPara && name.equals("pPr")) {
                    String a = attr(parser, "algn");
                    if ("ctr".equals(a)) align = "center";
                    else if ("r".equals(a)) align = "right";
                } else if (inPara && name.equals("rPr")) {
                    inRunProps = true;
                    cur = runStyle(parser, cur);
                } else if (inRunProps && name.equals("solidFill")) {
                    cur.color = readColor(parser);
                } else if (inPara && name.equals("r")) {
                    inRun = true;
                    runHtmlStart = paraHtml.length();
                    cur = new RunStyle();
                }
            } else if (event == XmlPullParser.TEXT) {
                if (inRun && parser.getText() != null) {
                    paraHtml.append(ReaderEngine.escapeHtml(parser.getText()));
                    paraText.append(parser.getText());
                }
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("spPr")) {
                    inSpPr = false;
                    inXfrm = false;
                } else if (name.equals("xfrm")) {
                    inXfrm = false;
                } else if (name.equals("rPr")) {
                    inRunProps = false;
                } else if (name.equals("r") && inRun) {
                    inRun = false;
                    appendRun(paraHtml, cur, align, runHtmlStart);
                } else if (name.equals("p") && inPara) {
                    inPara = false;
                    if (paraText.toString().trim().length() > 0) {
                        allHtml.append(paraHtml.toString());
                        allText.append(paraText.toString().trim());
                    }
                } else if (name.equals("sp")) {
                    if (haveGeom && allText.length() > 0) {
                        long left = Math.round(offX * pxPerEmu);
                        long top = Math.round(offY * pxPerEmu);
                        long w = Math.round(extCx * pxPerEmu);
                        long h = Math.round(extCy * pxPerEmu);
                        StringBuilder div = new StringBuilder();
                        div.append("<div style=\"position:absolute;left:").append(left)
                                .append("px;top:").append(top)
                                .append("px;width:").append(w)
                                .append("px;height:").append(h)
                                .append("px;");
                        if (fill != null) div.append("background:").append(fill).append(";");
                        div.append("\">");
                        div.append(allHtml);
                        div.append("</div>");
                        return new ShapeOut(div.toString(), allText.toString());
                    }
                    return null;
                }
            }
        }
        return null;
    }

    /** Accumulated inline style for one run: color, bold, size, alignment. */
    private static final class RunStyle {
        String color;
        boolean bold;
        long sz = -1;
        String align;
    }

    /** Merges run properties into the current style. */
    private static RunStyle runStyle(XmlPullParser parser, RunStyle cur) throws Exception {
        long sz = attrLong(parser, "sz", -1);
        if (sz > 0) cur.sz = sz;
        String b = attr(parser, "b");
        if ("1".equals(b) || "true".equals(b)) cur.bold = true;
        return cur;
    }

    /** Emits one run as a styled span; empty text is dropped. */
    private static void appendRun(StringBuilder paraHtml,
            RunStyle cur, String align, int runStart) {
        // Skip a run that added no HTML text.
        if (paraHtml.length() == runStart) return;
        StringBuilder style = new StringBuilder();
        if (cur.sz > 0) {
            long px = Math.round(cur.sz / 100.0 * 96.0 / 72.0);
            style.append("font-size:").append(px).append("px;");
        }
        if (cur.bold) style.append("font-weight:bold;");
        if (cur.color != null) style.append("color:").append(cur.color).append(";");
        if (align != null) style.append("text-align:").append(align).append(";");
        // Open the span at the run start. Do not open it at offset zero.
        paraHtml.insert(runStart, "<span style=\"" + style + "\">");
        paraHtml.append("</span>");
    }

    /** Reads a solidFill color (srgbClr only; other color choices yield null). */
    private static String readColor(XmlPullParser parser) throws Exception {
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("srgbClr")) {
                    String v = attr(parser, "val");
                    if (v != null && v.matches("(?i)[0-9a-f]{6}")) return "#" + v.toUpperCase(Locale.ROOT);
                }
            } else if (event == XmlPullParser.END_TAG && name.equals("solidFill")) {
                return null;
            }
        }
        return null;
    }

    /** Attribute by local name (namespaced or not). */
    private static String attr(XmlPullParser parser, String name) {
        String direct = parser.getAttributeValue(null, name);
        if (direct != null) return direct;
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if (TextBookEngine.local(parser, i).equals(name)) return parser.getAttributeValue(i);
        }
        return null;
    }

    /** Long attribute with fallback. */
    private static long attrLong(XmlPullParser parser, String name, long fallback) {
        String raw = attr(parser, name);
        if (raw == null) return fallback;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Skips one balanced element subtree (for pic/graphicFrame/grpSp). */
    private static void skipElement(XmlPullParser parser) throws Exception {
        int depth = 0;
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                depth++;
            } else if (event == XmlPullParser.END_TAG) {
                if (depth == 0) return;
                depth--;
            }
        }
    }

    /** r:id -> Target map from a rels sidecar; missing sidecar yields an empty map. */
    private static Map<String, String> readRels(ZipFile zip, String relsPart) throws Exception {
        Map<String, String> map = new HashMap<>();
        byte[] bytes = TextBookEngine.readEntry(zip, relsPart);
        if (bytes == null) return map;
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(bytes));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event != XmlPullParser.START_TAG) continue;
            if (!TextBookEngine.local(parser).equals("Relationship")) continue;
            String id = attr(parser, "Id");
            String target = attr(parser, "Target");
            if (id != null && target != null) map.put(id, target);
        }
        return map;
    }

    /** The r:id (namespaced) attribute of the current sldId tag. */
    private static String attrRid(XmlPullParser parser) {
        String relNs = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
        String direct = parser.getAttributeValue(relNs, "id");
        if (direct != null) return direct;
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            String ns = parser.getAttributeNamespace(i);
            String n = parser.getAttributeName(i);
            if (n != null && n.endsWith("id") && ns != null && ns.contains("relationships")) {
                return parser.getAttributeValue(i);
            }
        }
        return null;
    }

    /** Resolves a rel Target against the source part directory; external → null. */
    private static String resolvePath(String sourceDir, String target) {
        if (target == null) return null;
        String t = target.trim();
        if (t.isEmpty() || t.startsWith("/")) return t.startsWith("/") ? t.substring(1) : null;
        if (t.toLowerCase(Locale.ROOT).matches("^[a-z][a-z0-9+.-]*:.*")) return null;
        java.util.ArrayDeque<String> stack = new java.util.ArrayDeque<>();
        for (String seg : sourceDir.split("/")) if (!seg.isEmpty()) stack.addLast(seg);
        for (String seg : t.split("/")) {
            if (seg.isEmpty() || seg.equals(".")) continue;
            if (seg.equals("..")) {
                if (stack.isEmpty()) return null;
                stack.removeLast();
            } else {
                stack.addLast(seg);
            }
        }
        StringBuilder out = new StringBuilder();
        for (String seg : stack) {
            if (out.length() > 0) out.append('/');
            out.append(seg);
        }
        return out.toString();
    }
}
