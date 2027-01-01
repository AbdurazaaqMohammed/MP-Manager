package io.github.abdurazaaqmohammed.domain.reader.epub;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.editor.text.TextBookRules;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * FB2 document rules: charset detection, XML sanitizing, strict and lenient
 * parsing into chapter HTML.
 * Moved verbatim from feature/reader/TextBookEngine.java:208-273,345-733
 * (wrapper methods decodeFb2Xml/sanitizeFb2Xml/stripFb2BinaryBlocks call the
 * TextBookRules domain rules directly; shared zip/xml helpers delegate to
 * {@link BookZipXml}; tag stripping delegates to {@link BookTextRules}).
 */
public final class Fb2Document {

    private Fb2Document() {}

    // Moved verbatim from TextBookEngine.java:208-244 (FB2 regex constants).
    private static final int FB2_MAX_BYTES = 64 * 1024 * 1024;
    private static final int MAX_ENTITY_LEN = 16;
    private static final Pattern XML_ENCODING_PATTERN = Pattern.compile(
            "encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern LENIENT_BOOK_TITLE = Pattern.compile(
            "<(?:[\\w.-]+:)?book-title\\b[^>]*>(.*?)</(?:[\\w.-]+:)?book-title>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_SECTION = Pattern.compile(
            "<(?:[\\w.-]+:)?section\\b[^>]*>(.*?)</(?:[\\w.-]+:)?section>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_TITLE = Pattern.compile(
            "<(?:[\\w.-]+:)?title\\b[^>]*>(.*?)</(?:[\\w.-]+:)?title>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_PARA = Pattern.compile(
            "<(?:[\\w.-]+:)?(?:p|subtitle|v)\\b[^>]*>(.*?)</(?:[\\w.-]+:)?(?:p|subtitle|v)>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_AUTHOR = Pattern.compile(
            "<(?:[\\w.-]+:)?author\\b[^>]*>(.*?)</(?:[\\w.-]+:)?author>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_FIRST_NAME = Pattern.compile(
            "<(?:[\\w.-]+:)?first-name\\b[^>]*>(.*?)</(?:[\\w.-]+:)?first-name>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_LAST_NAME = Pattern.compile(
            "<(?:[\\w.-]+:)?last-name\\b[^>]*>(.*?)</(?:[\\w.-]+:)?last-name>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_NICKNAME = Pattern.compile(
            "<(?:[\\w.-]+:)?nickname\\b[^>]*>(.*?)</(?:[\\w.-]+:)?nickname>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_BINARY = Pattern.compile(
            "<(?:[\\w.-]+:)?binary\\b[^>]*>.*?(?:</(?:[\\w.-]+:)?binary\\s*>|$)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LENIENT_DESCRIPTION = Pattern.compile(
            "<(?:[\\w.-]+:)?description\\b[^>]*>.*?</(?:[\\w.-]+:)?description\\s*>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern NUMERIC_ENTITY = Pattern.compile(
            "&#(?:x([0-9a-fA-F]+)|(\\d+));");
    private static final Map<String, String> HTML_ENTITIES = htmlEntities();

    // Moved verbatim from TextBookEngine.java:246-273.
    private static Map<String, String> htmlEntities() {
        Map<String, String> m = new HashMap<>();
        m.put("&nbsp;", "\u00A0");
        m.put("&mdash;", "\u2014");
        m.put("&ndash;", "\u2013");
        m.put("&laquo;", "\u00AB");
        m.put("&raquo;", "\u00BB");
        m.put("&hellip;", "\u2026");
        m.put("&copy;", "\u00A9");
        m.put("&reg;", "\u00AE");
        m.put("&trade;", "\u2122");
        m.put("&shy;", "\u00AD");
        m.put("&lsquo;", "\u2018");
        m.put("&rsquo;", "\u2019");
        m.put("&ldquo;", "\u201C");
        m.put("&rdquo;", "\u201D");
        m.put("&bdquo;", "\u201E");
        m.put("&sbquo;", "\u201A");
        m.put("&bull;", "\u2022");
        m.put("&sect;", "\u00A7");
        m.put("&deg;", "\u00B0");
        m.put("&plusmn;", "\u00B1");
        m.put("&times;", "\u00D7");
        m.put("&permil;", "\u2030");
        m.put("&euro;", "\u20AC");
        m.put("&numero;", "\u2116");
        return m;
    }

    /**
     * Moved verbatim from TextBookEngine.java:345-379 (wrapper
     * normalizeCharsetName at :381-383 inlined per SA.md row 7:
     * Fb2Document calls TextBookRules.defaultInstance directly).
     */
    public static String decodeFb2Xml(byte[] raw) {
        if (raw == null || raw.length == 0) return "";
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0xEF && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF) {
            return new String(raw, 3, raw.length - 3, StandardCharsets.UTF_8);
        }
        if (raw.length >= 2 && (raw[0] & 0xFF) == 0xFF && (raw[1] & 0xFF) == 0xFE) {
            return new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16LE);
        }
        if (raw.length >= 2 && (raw[0] & 0xFF) == 0xFE && (raw[1] & 0xFF) == 0xFF) {
            return new String(raw, 2, raw.length - 2, StandardCharsets.UTF_16BE);
        }
        int headLen = Math.min(raw.length, 512);
        String header = new String(raw, 0, headLen, StandardCharsets.ISO_8859_1);
        Matcher m = XML_ENCODING_PATTERN.matcher(header);
        if (m.find()) {
            try {
                Charset cs = Charset.forName(TextBookRules.defaultInstance.normalizeCharsetName(m.group(1)));
                return new String(raw, cs);
            } catch (Exception ignored) {
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(raw))
                    .toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(raw, Charset.forName("windows-1251"));
            } catch (Exception ignored) {
                return new String(raw, StandardCharsets.ISO_8859_1);
            }
        }
    }

    /** Moved verbatim from TextBookEngine.java:385-420. */
    public static String sanitizeFb2Xml(String xml) {
        if (xml == null || xml.isEmpty()) return "";
        int len = xml.length();
        int start = xml.charAt(0) == '\uFEFF' ? 1 : 0;
        StringBuilder out = new StringBuilder(len - start);
        for (int i = start; i < len; i++) {
            char c = xml.charAt(i);
            if (c == '&') {
                int semi = findEntityEnd(xml, i, len);
                if (semi > i) {
                    String entity = xml.substring(i, semi + 1);
                    int numeric = TextBookRules.defaultInstance.classifyNumericEntity(entity);
                    if (numeric > 0 || isBuiltinXmlEntity(entity)) {
                        out.append(entity);
                        i = semi;
                        continue;
                    }
                    if (numeric < 0) {
                        // Drop illegal XML 1.0 numeric control-char refs (e.g. &#0;, &#x0B;).
                        i = semi;
                        continue;
                    }
                    String mapped = HTML_ENTITIES.get(entity);
                    if (mapped != null) {
                        out.append(mapped);
                        i = semi;
                        continue;
                    }
                }
                out.append("&amp;");
            } else if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') {
                out.append(c);
            }
        }
        return out.toString();
    }

    // Moved verbatim from TextBookEngine.java:422-430.
    private static int findEntityEnd(String s, int ampIndex, int len) {
        int max = Math.min(len, ampIndex + MAX_ENTITY_LEN);
        for (int j = ampIndex + 1; j < max; j++) {
            char ch = s.charAt(j);
            if (ch == ';') return j;
            if (ch == '&' || ch == '<' || Character.isWhitespace(ch)) return -1;
        }
        return -1;
    }

    // Moved verbatim from TextBookEngine.java:432-435.
    private static boolean isBuiltinXmlEntity(String entity) {
        return entity.equals("&lt;") || entity.equals("&gt;") || entity.equals("&amp;")
                || entity.equals("&quot;") || entity.equals("&apos;");
    }

    /**
     * Moved verbatim from TextBookEngine.java:442-480 (wrapper methods
     * matchBinaryOpenTagEnd/findBinaryCloseTagEnd at :482-488 inlined per
     * SA.md row 8: Fb2Document calls TextBookRules.defaultInstance directly).
     * Removes embedded {@code <binary>...</binary>} base64 image payloads in a
     * single linear pass before sanitizing/parsing so multi-megabyte covers do
     * not bloat XML memory or CPU time.
     */
    static String stripFb2BinaryBlocks(String xml) {
        if (xml == null || xml.isEmpty()) return "";
        int len = xml.length();
        StringBuilder out = null;
        int copyFrom = 0;
        int i = 0;
        while (i < len) {
            int lt = xml.indexOf('<', i);
            if (lt < 0) break;
            int openEnd = TextBookRules.defaultInstance.matchBinaryOpenTagEnd(xml, lt, len);
            if (openEnd < 0) {
                i = lt + 1;
                continue;
            }
            if (out == null) out = new StringBuilder(Math.min(len, lt + 4096));
            out.append(xml, copyFrom, lt);
            boolean selfClosing = openEnd > lt + 1 && xml.charAt(openEnd - 1) == '/';
            if (selfClosing) {
                copyFrom = openEnd + 1;
                i = copyFrom;
                continue;
            }
            int closeEnd = TextBookRules.defaultInstance.findBinaryCloseTagEnd(xml, openEnd + 1, len);
            if (closeEnd < 0) {
                copyFrom = len;
                break;
            }
            copyFrom = closeEnd + 1;
            i = copyFrom;
        }
        if (out == null) return xml;
        if (copyFrom < len) out.append(xml, copyFrom, len);
        return out.toString();
    }

    /** Returns [bookTitle, chapterTitle1, chapterHtml1, chapterTitle2, chapterHtml2, ...]. */
    // Moved verbatim from TextBookEngine.java:490-500 (readUpToBytes -> BookZipXml.readUpToBytes).
    public static String[] parseFb2(InputStream in) throws Exception {
        byte[] raw = BookZipXml.readUpToBytes(in, FB2_MAX_BYTES);
        String xml = sanitizeFb2Xml(stripFb2BinaryBlocks(decodeFb2Xml(raw)));
        try {
            String[] parsed = parseFb2Strict(xml);
            if (parsed.length > 1) return parsed;
        } catch (XmlPullParserException ignored) {
        }
        return parseFb2Lenient(xml);
    }

    // Moved verbatim from TextBookEngine.java:502-617
    // (local -> BookZipXml.local, stripTags -> BookTextRules.stripTags).
    private static String[] parseFb2Strict(String xml) throws Exception {
        XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XmlPullParser parser = factory.newPullParser();
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        } catch (Exception ignored) {
        }
        parser.setInput(new StringReader(xml));
        List<String> result = new ArrayList<>();
        result.add("");
        boolean inTitleInfo = false;
        boolean inBody = false;
        int sectionDepth = 0;
        StringBuilder body = new StringBuilder();
        StringBuilder outerTitle = new StringBuilder();
        StringBuilder sectionTitle = new StringBuilder();
        boolean capturingTitle = false;
        boolean inSectionTitle = false;
        StringBuilder text = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = BookZipXml.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("title-info")) inTitleInfo = true;
                else if (name.equals("book-title") && inTitleInfo) capturingTitle = true;
                else if (name.equals("body")) { inBody = true; }
                else if (inBody && name.equals("section")) {
                    if (sectionDepth == 0) {
                        if (!BookTextRules.stripTags(body.toString()).isEmpty()) {
                            result.add(outerTitle.toString().trim());
                            result.add(body.toString());
                        }
                        body.setLength(0);
                        outerTitle.setLength(0);
                    }
                    sectionDepth++;
                } else if (inBody) {
                    if (name.equals("title")) {
                        inSectionTitle = true;
                        sectionTitle.setLength(0);
                    } else if (!inSectionTitle) {
                        if (name.equals("p") || name.equals("subtitle") || name.equals("v")) {
                            body.append("\n<p>");
                        } else if (name.equals("empty-line")) {
                            body.append("\n<br/>\n");
                        } else if (name.equals("emphasis")) {
                            body.append("<em>");
                        } else if (name.equals("strikethrough")) {
                            body.append("<s>");
                        } else if (name.equals("strong")) {
                            body.append("<strong>");
                        }
                    }
                }
            } else if (event == XmlPullParser.TEXT) {
                String t = parser.getText();
                if (t == null) continue;
                if (capturingTitle) text.append(t);
                else if (inSectionTitle) {
                    if (sectionTitle.length() > 0 && !Character.isWhitespace(sectionTitle.charAt(sectionTitle.length() - 1))
                            && !t.isEmpty() && !Character.isWhitespace(t.charAt(0))) {
                        sectionTitle.append(' ');
                    }
                    sectionTitle.append(t);
                } else if (inBody) body.append(ReaderEngine.escapeHtml(t));
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("title-info")) inTitleInfo = false;
                else if (name.equals("book-title") && capturingTitle) {
                    result.set(0, text.toString().trim());
                    text.setLength(0);
                    capturingTitle = false;
                } else if (inBody) {
                    if (name.equals("section")) {
                        if (sectionDepth == 1) {
                            if (!BookTextRules.stripTags(body.toString()).isEmpty()) {
                                String title = outerTitle.toString().trim();
                                result.add(title);
                                result.add(body.toString());
                            }
                            body.setLength(0);
                            outerTitle.setLength(0);
                        }
                        sectionDepth = Math.max(0, sectionDepth - 1);
                    } else if (name.equals("title")) {
                        inSectionTitle = false;
                        String t = sectionTitle.toString().trim();
                        if (!t.isEmpty()) {
                            if (sectionDepth <= 1 && outerTitle.length() == 0) outerTitle.append(t);
                            String tag = sectionDepth <= 1 ? "h2" : "h3";
                            body.append("<").append(tag).append(">")
                                    .append(ReaderEngine.escapeHtml(t))
                                    .append("</").append(tag).append(">");
                        }
                    } else if (!inSectionTitle && (name.equals("p") || name.equals("subtitle") || name.equals("v"))) {
                        body.append("</p>\n");
                    } else if (!inSectionTitle && name.equals("emphasis")) {
                        body.append("</em>");
                    } else if (!inSectionTitle && name.equals("strikethrough")) {
                        body.append("</s>");
                    } else if (!inSectionTitle && name.equals("strong")) {
                        body.append("</strong>");
                    } else if (name.equals("body")) {
                        inBody = false;
                        if (!BookTextRules.stripTags(body.toString()).isEmpty()) {
                            result.add(outerTitle.toString().trim());
                            result.add(body.toString());
                        }
                        body.setLength(0);
                        outerTitle.setLength(0);
                    }
                }
            }
        }
        return result.toArray(new String[0]);
    }

    // Moved verbatim from TextBookEngine.java:619-635.
    public static String[] extractFb2MetaLenient(String xml) {
        String title = "";
        String author = "";
        if (xml != null && !xml.isEmpty()) {
            Matcher bt = LENIENT_BOOK_TITLE.matcher(xml);
            if (bt.find()) title = cleanFb2Snippet(bt.group(1));
            Matcher am = LENIENT_AUTHOR.matcher(xml);
            if (am.find()) {
                String block = am.group(1);
                String first = firstMatch(LENIENT_FIRST_NAME, block);
                String last = firstMatch(LENIENT_LAST_NAME, block);
                String combined = (first + " " + last).trim();
                author = !combined.isEmpty() ? combined : firstMatch(LENIENT_NICKNAME, block);
            }
        }
        return new String[]{title, author};
    }

    // Moved verbatim from TextBookEngine.java:637-640.
    private static String firstMatch(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() ? cleanFb2Snippet(m.group(1)) : "";
    }

    // Moved verbatim from TextBookEngine.java:642-678
    // (stripTags -> BookTextRules.stripTags).
    static String[] parseFb2Lenient(String xml) {
        List<String> result = new ArrayList<>();
        result.add("");
        if (xml == null || xml.isEmpty()) return result.toArray(new String[0]);

        Matcher bt = LENIENT_BOOK_TITLE.matcher(xml);
        if (bt.find()) {
            result.set(0, cleanFb2Snippet(bt.group(1)));
        }

        String bodyXml = LENIENT_BINARY.matcher(xml).replaceAll("");
        bodyXml = LENIENT_DESCRIPTION.matcher(bodyXml).replaceAll("");

        Matcher sec = LENIENT_SECTION.matcher(bodyXml);
        while (sec.find()) {
            String block = sec.group(1);
            String chapTitle = "";
            Matcher tm = LENIENT_TITLE.matcher(block);
            if (tm.find()) {
                chapTitle = cleanFb2Snippet(tm.group(1));
                block = tm.replaceFirst("");
            }
            String html = buildLenientHtml(chapTitle, block);
            if (!BookTextRules.stripTags(html).isEmpty()) {
                result.add(chapTitle);
                result.add(html);
            }
        }
        if (result.size() == 1) {
            String html = buildLenientHtml("", bodyXml);
            if (!BookTextRules.stripTags(html).isEmpty()) {
                result.add("");
                result.add(html);
            }
        }
        return result.toArray(new String[0]);
    }

    // Moved verbatim from TextBookEngine.java:680-701.
    private static String buildLenientHtml(String chapTitle, String block) {
        StringBuilder html = new StringBuilder();
        if (!chapTitle.isEmpty()) {
            html.append("<h2>").append(ReaderEngine.escapeHtml(chapTitle)).append("</h2>");
        }
        Matcher pm = LENIENT_PARA.matcher(block);
        boolean any = false;
        while (pm.find()) {
            String line = cleanFb2Snippet(pm.group(1));
            if (!line.isEmpty()) {
                any = true;
                html.append("\n<p>").append(ReaderEngine.escapeHtml(line)).append("</p>\n");
            }
        }
        if (!any) {
            String plain = cleanFb2Snippet(block);
            if (!plain.isEmpty()) {
                html.append("\n<p>").append(ReaderEngine.escapeHtml(plain)).append("</p>\n");
            }
        }
        return html.toString();
    }

    // Moved verbatim from TextBookEngine.java:703-710.
    private static String cleanFb2Snippet(String raw) {
        if (raw == null) return "";
        String noTags = raw.replaceAll("<[^>]+>", " ");
        String decoded = decodeNumericEntities(noTags);
        return decoded.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    // Moved verbatim from TextBookEngine.java:712-733.
    private static String decodeNumericEntities(String input) {
        if (input.indexOf("&#") < 0) return input;
        Matcher m = NUMERIC_ENTITY.matcher(input);
        StringBuffer sb = new StringBuffer(input.length());
        while (m.find()) {
            String hex = m.group(1);
            String replacement = m.group(0);
            try {
                int cp = hex != null ? Integer.parseInt(hex, 16) : Integer.parseInt(m.group(2), 10);
                if (cp == 0x9 || cp == 0xA || cp == 0xD
                        || (cp >= 0x20 && cp <= 0xD7FF)
                        || (cp >= 0xE000 && cp <= 0xFFFD)
                        || (cp >= 0x10000 && cp <= 0x10FFFF)) {
                    replacement = new String(Character.toChars(cp));
                }
            } catch (NumberFormatException ignored) {
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
