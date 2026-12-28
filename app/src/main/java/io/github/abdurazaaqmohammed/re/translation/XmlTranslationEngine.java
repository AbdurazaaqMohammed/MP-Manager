package io.github.abdurazaaqmohammed.re.translation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.re.api.TextTranslationDocument;

/**
 * Parses Android resource XML text ({@code <string>}, {@code <string-array>/<item>},
 * and {@code <plurals>/<item>}) to extract translatable values in appearance order
 * and writes translated text back in-place while preserving comments, indentation,
 * line endings, attributes, CDATA wrappers, inline markup, and untouched entries
 * byte-for-byte.
 */
public final class XmlTranslationEngine {

    private static final int VALUE_PLAIN = 0;
    private static final int VALUE_CDATA = 1;
    private static final int VALUE_RAW_MARKUP = 2;

    /** Immutable byte-exact slice [contentStart, contentEnd) for one XML text value. */
    public static final class StringSpan {
        public final int contentStart;
        public final int contentEnd;
        public final String value;
        final int valueKind;

        StringSpan(int contentStart, int contentEnd, String value, int valueKind) {
            this.contentStart = contentStart;
            this.contentEnd = contentEnd;
            this.value = value;
            this.valueKind = valueKind;
        }
    }

    /** Result of applying translations to a parsed XML {@link Document}. */
    public static final class ApplyResult {
        public final String xmlText;
        public final int replacedOccurrences;

        ApplyResult(String xmlText, int replacedOccurrences) {
            this.xmlText = xmlText;
            this.replacedOccurrences = replacedOccurrences;
        }
    }

    /** Parsed XML document retaining raw source, value spans, and ordered unique strings. */
    public static final class Document implements TextTranslationDocument {
        private final String rawXml;
        private final List<StringSpan> spans;
        private final List<String> uniqueStrings;

        Document(String rawXml, List<StringSpan> spans, List<String> uniqueStrings) {
            this.rawXml = rawXml;
            this.spans = Collections.unmodifiableList(spans);
            this.uniqueStrings = Collections.unmodifiableList(uniqueStrings);
        }

        @Override
        public List<String> getUniqueStrings() {
            return uniqueStrings;
        }

        public List<StringSpan> getSpans() {
            return spans;
        }

        @Override
        public ApplyTextResult applyTextTranslations(Map<String, String> translations) {
            ApplyResult r = applyTranslations(translations);
            return new ApplyTextResult(r.xmlText, r.replacedOccurrences);
        }

        public ApplyResult applyTranslations(Map<String, String> translations) {
            if (translations == null || translations.isEmpty() || spans.isEmpty()) {
                return new ApplyResult(rawXml, 0);
            }
            StringBuilder out = new StringBuilder(rawXml.length() + 128);
            int cursor = 0;
            int replaced = 0;
            for (StringSpan span : spans) {
                String replacement = translations.get(span.value);
                if (replacement != null && !replacement.equals(span.value)) {
                    out.append(rawXml, cursor, span.contentStart);
                    appendEncodedValue(out, replacement, span.valueKind);
                    cursor = span.contentEnd;
                    replaced++;
                }
            }
            if (replaced == 0) {
                return new ApplyResult(rawXml, 0);
            }
            out.append(rawXml, cursor, rawXml.length());
            return new ApplyResult(out.toString(), replaced);
        }
    }

    private static final class Frame {
        final String name;
        final boolean skipSubtree;
        final boolean capturesText;
        final int contentStart;
        boolean hasChildElements;
        boolean hasCdata;
        boolean hasNonCdataMarkup;

        Frame(String name, boolean skipSubtree, boolean capturesText, int contentStart) {
            this.name = name;
            this.skipSubtree = skipSubtree;
            this.capturesText = capturesText;
            this.contentStart = contentStart;
        }
    }

    private XmlTranslationEngine() {}

    /**
     * Scans {@code rawXml} and extracts all non-empty translatable values inside
     * {@code <string>}, {@code <string-array>/<item>}, and {@code <plurals>/<item>}
     * elements, skipping any element (or subtree) with {@code translatable="false"}.
     */
    public static Document parse(String rawXml) {
        if (rawXml == null) {
            throw new IllegalArgumentException("Empty XML input");
        }
        final int len = rawXml.length();
        int i = 0;
        if (len > 0 && rawXml.charAt(0) == '\uFEFF') i = 1;
        i = skipWhitespace(rawXml, i, len);
        if (i >= len) {
            throw new IllegalArgumentException("Empty XML input");
        }

        List<StringSpan> spans = new ArrayList<>();
        LinkedHashSet<String> orderedUnique = new LinkedHashSet<>();
        List<Frame> stack = new ArrayList<>();
        boolean rootSeen = false;

        while (i < len) {
            int lt = rawXml.indexOf('<', i);
            if (lt < 0) {
                String tail = rawXml.substring(i);
                if (stack.isEmpty() && !tail.trim().isEmpty()) {
                    throw new IllegalArgumentException("Unexpected trailing text at offset " + i);
                }
                break;
            }
            if (stack.isEmpty() && !isAllWhitespace(rawXml, i, lt)) {
                throw new IllegalArgumentException("Unexpected text outside root element at offset " + i);
            }

            if (startsWith(rawXml, lt, "<!--")) {
                int end = rawXml.indexOf("-->", lt + 4);
                if (end < 0) {
                    throw new IllegalArgumentException("Unterminated XML comment at offset " + lt);
                }
                if (!stack.isEmpty() && stack.get(stack.size() - 1).capturesText) {
                    stack.get(stack.size() - 1).hasNonCdataMarkup = true;
                }
                i = end + 3;
                continue;
            }
            if (startsWith(rawXml, lt, "<![CDATA[")) {
                int end = rawXml.indexOf("]]>", lt + 9);
                if (end < 0) {
                    throw new IllegalArgumentException("Unterminated CDATA section at offset " + lt);
                }
                if (stack.isEmpty()) {
                    throw new IllegalArgumentException("CDATA outside root element at offset " + lt);
                }
                Frame top = stack.get(stack.size() - 1);
                if (top.capturesText) {
                    if (top.hasCdata || top.hasChildElements || top.hasNonCdataMarkup) {
                        top.hasNonCdataMarkup = true;
                    } else {
                        top.hasCdata = true;
                    }
                }
                i = end + 3;
                continue;
            }
            if (startsWith(rawXml, lt, "<?")) {
                int end = rawXml.indexOf("?>", lt + 2);
                if (end < 0) {
                    throw new IllegalArgumentException("Unterminated processing instruction at offset " + lt);
                }
                if (!stack.isEmpty() && stack.get(stack.size() - 1).capturesText) {
                    stack.get(stack.size() - 1).hasNonCdataMarkup = true;
                }
                i = end + 2;
                continue;
            }
            if (startsWith(rawXml, lt, "<!")) {
                int end = findDeclarationEnd(rawXml, lt + 2, len);
                if (end < 0) {
                    throw new IllegalArgumentException("Unterminated XML declaration at offset " + lt);
                }
                i = end + 1;
                continue;
            }
            if (lt + 1 < len && rawXml.charAt(lt + 1) == '/') {
                int nameStart = lt + 2;
                int nameEnd = scanTagName(rawXml, nameStart, len);
                if (nameEnd == nameStart) {
                    throw new IllegalArgumentException("Empty closing tag at offset " + lt);
                }
                String closeName = rawXml.substring(nameStart, nameEnd);
                int gt = skipWhitespace(rawXml, nameEnd, len);
                if (gt >= len || rawXml.charAt(gt) != '>') {
                    throw new IllegalArgumentException("Expected '>' closing </" + closeName + "> at offset " + gt);
                }
                if (stack.isEmpty()) {
                    throw new IllegalArgumentException("Unexpected closing tag </" + closeName + "> at offset " + lt);
                }
                Frame top = stack.remove(stack.size() - 1);
                if (!top.name.equals(closeName)) {
                    throw new IllegalArgumentException(
                            "Mismatched closing tag </" + closeName + ">, expected </" + top.name + ">");
                }
                if (top.capturesText && !top.skipSubtree) {
                    recordSpan(rawXml, top, lt, spans, orderedUnique);
                }
                i = gt + 1;
                continue;
            }

            // Opening or self-closing tag.
            int nameStart = lt + 1;
            int nameEnd = scanTagName(rawXml, nameStart, len);
            if (nameEnd == nameStart) {
                throw new IllegalArgumentException("Invalid tag name at offset " + lt);
            }
            String tagName = rawXml.substring(nameStart, nameEnd);
            int tagEnd = findOpenTagEnd(rawXml, nameEnd, len);
            if (tagEnd < 0) {
                throw new IllegalArgumentException("Unterminated tag <" + tagName + "> at offset " + lt);
            }
            boolean selfClosing = tagEnd > nameEnd && rawXml.charAt(tagEnd - 1) == '/';
            int attrsEnd = selfClosing ? tagEnd - 1 : tagEnd;
            boolean parentSkip = !stack.isEmpty() && stack.get(stack.size() - 1).skipSubtree;
            boolean nonTranslatable = hasTranslatableFalse(rawXml, nameEnd, attrsEnd);
            boolean skipSubtree = parentSkip || nonTranslatable;

            if (stack.isEmpty()) {
                if (rootSeen) {
                    throw new IllegalArgumentException("Multiple root elements near offset " + lt);
                }
                rootSeen = true;
            } else {
                Frame parent = stack.get(stack.size() - 1);
                if (parent.capturesText) {
                    parent.hasChildElements = true;
                }
            }

            boolean insideValueHolder = !stack.isEmpty() && stack.get(stack.size() - 1).capturesText;
            boolean parentIsArrayOrPlurals = !stack.isEmpty()
                    && isArrayOrPluralsTag(stack.get(stack.size() - 1).name)
                    && !insideValueHolder;
            boolean capturesText = !insideValueHolder
                    && ("string".equals(tagName) || ("item".equals(tagName) && parentIsArrayOrPlurals));

            if (!selfClosing) {
                stack.add(new Frame(tagName, skipSubtree, capturesText, tagEnd + 1));
            }
            i = tagEnd + 1;
        }

        if (!stack.isEmpty()) {
            throw new IllegalArgumentException("Unclosed tag <" + stack.get(stack.size() - 1).name + ">");
        }
        if (!rootSeen) {
            throw new IllegalArgumentException("No root XML element found");
        }
        return new Document(rawXml, spans, new ArrayList<>(orderedUnique));
    }

    private static void recordSpan(String rawXml,
                                   Frame top,
                                   int closeStart,
                                   List<StringSpan> spans,
                                   LinkedHashSet<String> orderedUnique) {
        int start = top.contentStart;
        int end = closeStart;
        if (end <= start || isAllWhitespace(rawXml, start, end)) {
            return;
        }
        if (!top.hasChildElements && top.hasCdata && !top.hasNonCdataMarkup) {
            int cdataOpen = rawXml.indexOf("<![CDATA[", start);
            int cdataClose = rawXml.indexOf("]]>", cdataOpen + 9);
            if (cdataOpen >= start && cdataClose >= cdataOpen + 9 && cdataClose + 3 <= end
                    && isAllWhitespace(rawXml, start, cdataOpen)
                    && isAllWhitespace(rawXml, cdataClose + 3, end)) {
                int innerStart = cdataOpen + 9;
                int innerEnd = cdataClose;
                String inner = rawXml.substring(innerStart, innerEnd);
                if (!inner.trim().isEmpty()) {
                    spans.add(new StringSpan(innerStart, innerEnd, inner, VALUE_CDATA));
                    orderedUnique.add(inner);
                }
                return;
            }
        }
        if (top.hasChildElements || top.hasCdata || top.hasNonCdataMarkup) {
            String raw = rawXml.substring(start, end);
            spans.add(new StringSpan(start, end, raw, VALUE_RAW_MARKUP));
            orderedUnique.add(raw);
            return;
        }
        String decoded = unescapeXmlText(rawXml, start, end);
        if (!decoded.trim().isEmpty()) {
            spans.add(new StringSpan(start, end, decoded, VALUE_PLAIN));
            orderedUnique.add(decoded);
        }
    }

    private static boolean isArrayOrPluralsTag(String name) {
        return "string-array".equals(name) || "plurals".equals(name);
    }

    private static int scanTagName(String s, int start, int len) {
        int i = start;
        while (i < len) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == ':' || c == '.') {
                i++;
            } else {
                break;
            }
        }
        return i;
    }

    private static int findOpenTagEnd(String s, int start, int len) {
        char quote = 0;
        for (int i = start; i < len; i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i;
            }
        }
        return -1;
    }

    private static int findDeclarationEnd(String s, int start, int len) {
        int bracketDepth = 0;
        char quote = 0;
        for (int i = start; i < len; i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '[') {
                bracketDepth++;
            } else if (c == ']' && bracketDepth > 0) {
                bracketDepth--;
            } else if (c == '>' && bracketDepth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static boolean hasTranslatableFalse(String s, int start, int end) {
        int i = start;
        while (i < end) {
            i = skipWhitespace(s, i, end);
            if (i >= end) break;
            int attrStart = i;
            while (i < end) {
                char c = s.charAt(i);
                if (c == '=' || isXmlWhitespace(c)) break;
                i++;
            }
            String attrName = s.substring(attrStart, i);
            i = skipWhitespace(s, i, end);
            if (i >= end || s.charAt(i) != '=') continue;
            i = skipWhitespace(s, i + 1, end);
            if (i >= end) break;
            char q = s.charAt(i);
            String value;
            if (q == '"' || q == '\'') {
                int valStart = i + 1;
                int valEnd = s.indexOf(q, valStart);
                if (valEnd < 0 || valEnd > end) break;
                value = s.substring(valStart, valEnd);
                i = valEnd + 1;
            } else {
                int valStart = i;
                while (i < end && !isXmlWhitespace(s.charAt(i))) i++;
                value = s.substring(valStart, i);
            }
            if ("translatable".equals(attrName)
                    && "false".equals(value.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static boolean startsWith(String s, int offset, String prefix) {
        return s.regionMatches(offset, prefix, 0, prefix.length());
    }

    private static boolean isXmlWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }

    private static int skipWhitespace(String s, int i, int len) {
        while (i < len && isXmlWhitespace(s.charAt(i))) i++;
        return i;
    }

    private static boolean isAllWhitespace(String s, int start, int end) {
        for (int i = start; i < end; i++) {
            if (!isXmlWhitespace(s.charAt(i))) return false;
        }
        return true;
    }

    static String unescapeXmlText(String s, int start, int end) {
        int firstAmp = s.indexOf('&', start);
        if (firstAmp < 0 || firstAmp >= end) {
            return s.substring(start, end);
        }
        StringBuilder sb = new StringBuilder(end - start);
        int i = start;
        while (i < end) {
            int amp = s.indexOf('&', i);
            if (amp < 0 || amp >= end) {
                sb.append(s, i, end);
                break;
            }
            sb.append(s, i, amp);
            int semi = s.indexOf(';', amp + 1);
            if (semi < 0 || semi >= end || semi - amp > 12) {
                sb.append('&');
                i = amp + 1;
                continue;
            }
            String entity = s.substring(amp + 1, semi);
            String decoded = decodeEntity(entity);
            if (decoded != null) {
                sb.append(decoded);
                i = semi + 1;
            } else {
                sb.append('&');
                i = amp + 1;
            }
        }
        return sb.toString();
    }

    private static String decodeEntity(String entity) {
        return switch (entity) {
            case "amp" -> "&";
            case "lt" -> "<";
            case "gt" -> ">";
            case "quot" -> "\"";
            case "apos" -> "'";
            default -> {
                if (entity.startsWith("#x") || entity.startsWith("#X")) {
                    yield decodeNumericEntity(entity.substring(2), 16);
                }
                if (entity.startsWith("#")) {
                    yield decodeNumericEntity(entity.substring(1), 10);
                }
                yield null;
            }
        };
    }

    private static String decodeNumericEntity(String digits, int radix) {
        if (digits.isEmpty()) return null;
        try {
            int cp = Integer.parseInt(digits, radix);
            if (cp >= 0 && cp <= Character.MAX_CODE_POINT) {
                return new String(Character.toChars(cp));
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    static void appendEncodedValue(StringBuilder out, String value, int valueKind) {
        if (valueKind == VALUE_RAW_MARKUP) {
            out.append(value);
            return;
        }
        if (valueKind == VALUE_CDATA) {
            int pos = 0;
            while (true) {
                int split = value.indexOf("]]>", pos);
                if (split < 0) {
                    out.append(value, pos, value.length());
                    break;
                }
                out.append(value, pos, split);
                out.append("]]]]><![CDATA[>");
                pos = split + 3;
            }
            return;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                default -> out.append(c);
            }
        }
    }
}
