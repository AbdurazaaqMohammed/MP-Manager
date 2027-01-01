package io.github.abdurazaaqmohammed.ui.editor.core;

import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.domain.editor.EditorUiStateRules;

/**
 * Fast, streaming formatter and minifier for code documents (JSON, XML,
 * Smali, brace languages, and general text).
 * <p>
 * Structured formats use single-pass scanners without allocating object trees,
 * allowing multi-megabyte files (e.g. 4MB+ JSON/XML) to be formatted or
 * compressed in milliseconds with virtually zero heap allocation overhead.
 * Brace languages are re-indented line by line by {@link BraceFormatter}.
 */
public final class CodeFormatter {

    private CodeFormatter() {}

    /**
     * Formats code according to detected format (JSON, XML, Smali, or general text).
     */
    public static String format(CharSequence text, String fileName, String scope) throws Exception {
        return format(text, fileName, scope, "  ");
    }

    /**
     * Formats code according to detected format with custom indentation.
     */
    public static String format(CharSequence text, String fileName, String scope, String indent) throws Exception {
        if (text == null || text.length() == 0) return "";
        String input = text.toString();
        if (isSmali(fileName, scope)) {
            return SmaliIndentFormatter.format(input);
        }
        if (isJson(input, fileName, scope)) {
            return formatJson(input, indent);
        }
        if (isXml(input, fileName, scope)) {
            return formatXml(input, indent);
        }
        if (isBraceLanguage(fileName, scope)) {
            return BraceFormatter.format(input, indent);
        }
        return formatGeneral(input);
    }

    private static boolean isSmali(String fileName, String scope) {
        if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".smali")) return true;
        return EditorUiStateRules.defaultInstance.hasSmaliScope(scope);
    }

    /**
     * Compresses/minifies code according to detected format (JSON, XML, or general text).
     */
    public static String compress(CharSequence text, String fileName, String scope) throws Exception {
        if (text == null || text.length() == 0) return "";
        String input = text.toString();
        if (isJson(input, fileName, scope)) {
            return compressJson(input);
        }
        if (isXml(input, fileName, scope)) {
            return compressXml(input);
        }
        return compressGeneral(input);
    }

    public static boolean isJson(CharSequence text, String fileName, String scope) {
        if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".json")) return true;
        if (scope != null && scope.contains("json")) return true;
        if (text == null) return false;
        String trimmed = text.toString().trim();
        return (trimmed.startsWith("{") && trimmed.endsWith("}"))
                || (trimmed.startsWith("[") && trimmed.endsWith("]"));
    }

    public static boolean isXml(CharSequence text, String fileName, String scope) {
        if (fileName != null) {
            String n = fileName.toLowerCase(Locale.ROOT);
            if (n.endsWith(".xml") || n.endsWith(".axml") || n.endsWith(".html") || n.endsWith(".svg")) return true;
        }
        if (scope != null && (scope.contains("xml") || scope.contains("html"))) return true;
        if (text == null) return false;
        String trimmed = text.toString().trim();
        return trimmed.startsWith("<") && trimmed.endsWith(">");
    }

    /**
     * True for languages {@link BraceFormatter} can re-indent: the C family,
     * JavaScript/TypeScript, CSS preprocessors and Kotlin. Scope names must
     * match exactly because e.g. {@code source.json} contains the substring
     * {@code source.js}.
     */
    public static boolean isBraceLanguage(String fileName, String scope) {
        if (fileName != null) {
            String n = fileName.toLowerCase(Locale.ROOT);
            if (n.endsWith(".java") || n.endsWith(".kt") || n.endsWith(".kts")
                    || n.endsWith(".js") || n.endsWith(".jsx") || n.endsWith(".mjs") || n.endsWith(".cjs")
                    || n.endsWith(".ts") || n.endsWith(".tsx")
                    || n.endsWith(".css") || n.endsWith(".scss") || n.endsWith(".less")
                    || n.endsWith(".c") || n.endsWith(".h") || n.endsWith(".cc") || n.endsWith(".cpp")
                    || n.endsWith(".hpp") || n.endsWith(".cs") || n.endsWith(".go") || n.endsWith(".rs")
                    || n.endsWith(".swift")) {
                return true;
            }
        }
        return scope != null && BRACE_SCOPES.contains(scope);
    }

    private static final java.util.Set<String> BRACE_SCOPES = new java.util.HashSet<>(java.util.Arrays.asList(
            "source.java", "source.kotlin", "source.js", "source.jsx", "source.ts", "source.tsx",
            "source.css", "source.scss", "source.less", "source.c", "source.cpp", "source.cs",
            "source.go", "source.rust", "source.swift"));

    // ==========================================
    // JSON Fast Streaming Formatter & Compressor
    // ==========================================

    public static String formatJson(String json, String indent) {
        if (json == null || json.isEmpty()) return json;
        String ind = indent != null ? indent : "  ";
        int len = json.length();
        StringBuilder out = new StringBuilder(len + Math.min(len / 4, 4096));
        int depth = 0;
        boolean inString = false;
        boolean escape = false;
        boolean sawToken = false;

        for (int i = 0; i < len; i++) {
            char c = json.charAt(i);

            if (inString) {
                out.append(c);
                if (escape) {
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            if (Character.isWhitespace(c)) {
                continue;
            }
            sawToken = true;

            if (c == '"') {
                inString = true;
                out.append(c);
            } else if (c == '{' || c == '[') {
                char closing = (c == '{') ? '}' : ']';
                int next = nextNonWhitespace(json, i + 1, len);
                if (next < len && json.charAt(next) == closing) {
                    out.append(c).append(closing);
                    i = next;
                } else {
                    out.append(c).append('\n');
                    depth++;
                    appendIndent(out, ind, depth);
                }
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth < 0) {
                    return json;
                }
                out.append('\n');
                appendIndent(out, ind, depth);
                out.append(c);
            } else if (c == ',') {
                out.append(",\n");
                appendIndent(out, ind, depth);
            } else if (c == ':') {
                out.append(": ");
            } else {
                out.append(c);
            }
        }

        if (!sawToken || inString || depth != 0) {
            return json;
        }
        if (json.endsWith("\n")) {
            out.append('\n');
        }
        return out.toString();
    }

    public static String compressJson(String json) {
        if (json == null || json.isEmpty()) return json;
        int len = json.length();
        StringBuilder out = new StringBuilder(len);
        boolean inString = false;
        boolean escape = false;

        for (int i = 0; i < len; i++) {
            char c = json.charAt(i);

            if (inString) {
                out.append(c);
                if (escape) {
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            if (c == '"') {
                inString = true;
                out.append(c);
                continue;
            }

            if (Character.isWhitespace(c)) {
                continue;
            }

            out.append(c);
        }
        return out.toString().trim();
    }

    private static int nextNonWhitespace(String s, int start, int len) {
        for (int i = start; i < len; i++) {
            if (!Character.isWhitespace(s.charAt(i))) return i;
        }
        return len;
    }

    // ==========================================
    // XML Fast Streaming Formatter & Compressor
    // ==========================================

    private static int findXmlTagEnd(String xml, int start) {
        char quote = 0;
        int len = xml.length();
        for (int i = start + 1; i < len; i++) {
            char ch = xml.charAt(i);
            if (quote != 0) {
                if (ch == quote) quote = 0;
            } else if (ch == '"' || ch == '\'') {
                quote = ch;
            } else if (ch == '>') {
                return i;
            }
        }
        return -1;
    }

    public static String formatXml(String xml, String indent) {
        if (xml == null || xml.isEmpty()) return xml;
        String ind = indent != null ? indent : "  ";
        StringBuilder out = new StringBuilder(xml.length() + 1024);
        int depth = 0;
        int len = xml.length();
        int i = 0;
        while (i < len) {
            char c = xml.charAt(i);
            if (c == '<') {
                int tagEnd = findXmlTagEnd(xml, i);
                if (tagEnd < 0) {
                    out.append(xml.substring(i));
                    break;
                }
                String tag = xml.substring(i, tagEnd + 1);
                i = tagEnd + 1;
                if (tag.startsWith("<?") || tag.startsWith("<!DOCTYPE")) {
                    appendIndent(out, ind, depth);
                    out.append(tag).append('\n');
                } else if (tag.startsWith("<!--")) {
                    int commentEnd = xml.indexOf("-->", i - tag.length());
                    if (commentEnd >= 0) {
                        tag = xml.substring(i - tag.length(), commentEnd + 3);
                        i = commentEnd + 3;
                    }
                    appendIndent(out, ind, depth);
                    out.append(tag).append('\n');
                } else if (tag.startsWith("</")) {
                    depth = Math.max(0, depth - 1);
                    appendIndent(out, ind, depth);
                    out.append(tag).append('\n');
                } else if (tag.endsWith("/>")) {
                    appendIndent(out, ind, depth);
                    out.append(tag).append('\n');
                } else {
                    appendIndent(out, ind, depth);
                    out.append(tag);
                    depth++;
                    int nextOpen = xml.indexOf('<', i);
                    if (nextOpen > i) {
                        String textContent = xml.substring(i, nextOpen).trim();
                        if (!textContent.isEmpty()) {
                            if (xml.startsWith("</", nextOpen)) {
                                int closeEnd = findXmlTagEnd(xml, nextOpen);
                                if (closeEnd > 0) {
                                    out.append(textContent).append(xml, nextOpen, closeEnd + 1).append('\n');
                                    i = closeEnd + 1;
                                    depth = Math.max(0, depth - 1);
                                    continue;
                                }
                            }
                        }
                    }
                    out.append('\n');
                }
            } else if (!Character.isWhitespace(c)) {
                int nextTag = xml.indexOf('<', i);
                String text = nextTag >= 0 ? xml.substring(i, nextTag).trim() : xml.substring(i).trim();
                i = nextTag >= 0 ? nextTag : len;
                if (!text.isEmpty()) {
                    appendIndent(out, ind, depth);
                    out.append(text).append('\n');
                }
            } else {
                i++;
            }
        }
        return out.toString().trim();
    }

    public static String compressXml(String xml) {
        if (xml == null || xml.isEmpty()) return xml;
        StringBuilder out = new StringBuilder(xml.length());
        int len = xml.length();
        int i = 0;
        boolean inTag = false;
        char attrQuote = 0;
        while (i < len) {
            char c = xml.charAt(i);
            if (inTag) {
                if (attrQuote != 0) {
                    out.append(c);
                    if (c == attrQuote) attrQuote = 0;
                    i++;
                } else if (c == '"' || c == '\'') {
                    attrQuote = c;
                    out.append(c);
                    i++;
                } else if (c == '>') {
                    inTag = false;
                    out.append(c);
                    i++;
                } else if (Character.isWhitespace(c)) {
                    out.append(' ');
                    while (i + 1 < len && Character.isWhitespace(xml.charAt(i + 1))) i++;
                    i++;
                } else {
                    out.append(c);
                    i++;
                }
            } else if (c == '<') {
                inTag = true;
                out.append(c);
                i++;
            } else {
                if (Character.isWhitespace(c)) {
                    int nextNonWs = i;
                    while (nextNonWs < len && Character.isWhitespace(xml.charAt(nextNonWs))) nextNonWs++;
                    if (nextNonWs < len && xml.charAt(nextNonWs) == '<') {
                        i = nextNonWs;
                    } else {
                        out.append(' ');
                        i = nextNonWs;
                    }
                } else {
                    out.append(c);
                    i++;
                }
            }
        }
        return out.toString().trim();
    }

    // ==========================================
    // General Text Formatter & Compressor
    // ==========================================

    public static String formatGeneral(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < lines.length; i++) {
            sb.append(lines[i].stripTrailing());
            if (i < lines.length - 1) sb.append('\n');
        }
        return sb.toString();
    }

    public static String compressGeneral(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder sb = new StringBuilder(text.length());
        boolean first = true;
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                if (!first) sb.append('\n');
                sb.append(trimmed);
                first = false;
            }
        }
        return sb.toString();
    }
    private static void appendIndent(StringBuilder sb, String indent, int depth) {
        for (int d = 0; d < depth; d++) {
            sb.append(indent);
        }
    }
}
