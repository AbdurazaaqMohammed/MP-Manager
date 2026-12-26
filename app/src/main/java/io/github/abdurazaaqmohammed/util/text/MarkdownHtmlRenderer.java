package io.github.abdurazaaqmohammed.util.text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java Markdown-to-HTML renderer for offline preview in WebView.
 * Supports GFM tables (with alignment), task lists, nested lists, fenced code blocks,
 * blockquotes, autolinks, emphasis/strikethrough, and a sanitized subset of inline HTML
 * (stripping active elements, event handlers, and unsafe URL schemes).
 */
public final class MarkdownHtmlRenderer {

    public static final String[] MARKDOWN_EXTS = {
            ".md", ".markdown", ".mdown", ".mkd", ".mkdn", ".mdwn"
    };

    private static final String ROOT_SUFFIX = " (root)";

    private static final Pattern ATX_HEADING = Pattern.compile("^(#{1,6})(?:[ \\t]+(.*?))?(?:[ \\t]+#+)?[ \\t]*$");
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^[ \\t]{0,3}(?:([-*_])(?:[ \\t]*\\1){2,})[ \\t]*$");
    private static final Pattern FENCE_OPEN = Pattern.compile("^[ \\t]{0,3}(`{3,}|~{3,})([^`\\n]*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^([ \\t]*)(?:([*+-])|(\\d{1,9})[.)])[ \\t]+(.*)$");
    private static final Pattern TASK_PREFIX = Pattern.compile("^\\[([ xX])][ \\t]+(.*)$");
    private static final Pattern TABLE_SEP_CELL = Pattern.compile("^:?-+:?$");
    private static final Pattern HTML_TAG_TOKEN = Pattern.compile("<!--.*?-->|<(/?)([a-zA-Z][a-zA-Z0-9]*)((?:[^<>\"']|\"[^\"]*\"|'[^']*')*?)(/?)>", Pattern.DOTALL);
    private static final Pattern HTML_ATTR = Pattern.compile("([a-zA-Z_:][a-zA-Z0-9_.:-]*)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+)))?");
    private static final Pattern SAFE_DIMENSION = Pattern.compile("^\\d{1,5}(?:px|%)?$");
    private static final Pattern SAFE_INT = Pattern.compile("^\\d{1,5}$");
    private static final Pattern URL_AUTOLINK = Pattern.compile("^https?://[^\\s<>\"]+");
    private static final Pattern BLOCK_HTML_START = Pattern.compile("^[ \\t]{0,3}<(/?)([a-zA-Z][a-zA-Z0-9]*)(?:[\\s>/]|$)");

    private static final Set<String> ALLOWED_TAGS = new HashSet<>(Arrays.asList(
            "table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption",
            "h1", "h2", "h3", "h4", "h5", "h6",
            "p", "div", "span", "center", "br", "hr",
            "i", "b", "em", "strong", "u", "s", "del", "ins",
            "sub", "sup", "small", "mark", "code", "pre", "kbd",
            "blockquote", "ul", "ol", "li", "dl", "dt", "dd",
            "details", "summary", "a", "img"
    ));

    private static final Set<String> VOID_TAGS = new HashSet<>(Arrays.asList("br", "hr", "img"));

    private static final Set<String> DROP_CONTENT_TAGS = new HashSet<>(Arrays.asList(
            "script", "style", "iframe", "object", "embed", "noscript", "template", "form"
    ));

    private static final Set<String> BLOCK_HTML_TAGS = new HashSet<>(Arrays.asList(
            "table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption",
            "h1", "h2", "h3", "h4", "h5", "h6",
            "p", "div", "center", "hr", "blockquote", "pre",
            "ul", "ol", "li", "dl", "dt", "dd", "details", "summary",
            "script", "style", "iframe", "object", "embed", "noscript", "template", "form"
    ));

    private static final Set<String> ALLOWED_ALIGN = new HashSet<>(Arrays.asList(
            "left", "center", "right", "justify"
    ));

    private MarkdownHtmlRenderer() {}

    /** Returns true when {@code fileName} uses a recognized Markdown extension (case-insensitive). */
    public static boolean isMarkdownName(String fileName) {
        if (fileName == null) return false;
        String clean = fileName.trim();
        if (clean.endsWith(ROOT_SUFFIX)) {
            clean = clean.substring(0, clean.length() - ROOT_SUFFIX.length()).trim();
        }
        if (clean.isEmpty()) return false;
        String lower = clean.toLowerCase(Locale.ROOT);
        for (String ext : MARKDOWN_EXTS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    /** Renders a complete standalone HTML5 document suitable for WebView display. */
    public static String renderDocument(String markdown, String title, boolean darkTheme) {
        String bg = darkTheme ? "#0D1117" : "#FFFFFF";
        String fg = darkTheme ? "#E6EDF3" : "#1F2328";
        String muted = darkTheme ? "#8B949E" : "#656D76";
        String border = darkTheme ? "#30363D" : "#D0D7DE";
        String surface = darkTheme ? "#161B22" : "#F6F8FA";
        String surfaceAlt = darkTheme ? "#1C2128" : "#F0F3F6";
        String link = darkTheme ? "#58A6FF" : "#0969DA";
        String safeTitle = escapeHtml(title == null ? "Markdown" : title);
        String body = renderBody(markdown == null ? "" : markdown);
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + safeTitle + "</title>"
                + "<style>"
                + "html,body{margin:0;padding:0;background:" + bg + ";color:" + fg
                + ";font-family:sans-serif;font-size:15px;line-height:1.6;word-wrap:break-word;overflow-wrap:anywhere;}"
                + "body{padding:16px 16px 36px;}"
                + "h1,h2,h3,h4,h5,h6{margin:1.15em 0 .5em;line-height:1.25;font-weight:700;}"
                + "h1{font-size:1.7em;padding-bottom:.3em;border-bottom:1px solid " + border + ";}"
                + "h2{font-size:1.38em;padding-bottom:.25em;border-bottom:1px solid " + border + ";}"
                + "h3{font-size:1.16em;}h4{font-size:1.04em;}h5{font-size:.95em;}h6{font-size:.88em;color:" + muted + ";}"
                + "p,blockquote,ul,ol,table,pre,details{margin:0 0 12px;}"
                + "a{color:" + link + ";text-decoration:none;}a:hover,a:active{text-decoration:underline;}"
                + "hr{border:0;height:1px;background:" + border + ";margin:18px 0;}"
                + "blockquote{padding:2px 14px;color:" + muted + ";border-left:4px solid " + border + ";}"
                + "code{font-family:monospace;font-size:.9em;background:" + surface
                + ";padding:2px 5px;border-radius:4px;border:1px solid " + border + ";}"
                + "pre{background:" + surface + ";border:1px solid " + border
                + ";border-radius:8px;padding:12px;overflow-x:auto;}"
                + "pre code{background:transparent;border:0;padding:0;font-size:.88em;white-space:pre;}"
                + "table{border-collapse:collapse;border-spacing:0;width:100%;display:block;overflow-x:auto;}"
                + "th,td{border:1px solid " + border + ";padding:7px 11px;vertical-align:middle;}"
                + "th{background:" + surfaceAlt + ";font-weight:700;}"
                + "tr:nth-child(2n) td{background:" + surface + ";}"
                + "ul,ol{padding-left:24px;}li{margin:3px 0;}li.task-item{list-style:none;margin-left:-18px;}"
                + "input.task-cb{margin-right:6px;vertical-align:middle;}"
                + "img{max-width:100%;height:auto;border-radius:4px;}"
                + "sub,sup{font-size:.78em;}"
                + "summary{cursor:pointer;font-weight:600;}"
                + "</style></head><body>" + body + "</body></html>";
    }

    /** Converts Markdown source into sanitized HTML body markup. */
    public static String renderBody(String markdown) {
        String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        StringBuilder out = new StringBuilder(normalized.length() + 256);
        renderBlocks(lines, 0, lines.length, out);
        return out.toString();
    }

    private static void renderBlocks(String[] lines, int start, int end, StringBuilder out) {
        int i = start;
        while (i < end) {
            String line = lines[i];
            if (isBlank(line)) {
                i++;
                continue;
            }

            // 1. Fenced code block (``` or ~~~)
            Matcher fence = FENCE_OPEN.matcher(line);
            if (fence.matches()) {
                String marker = fence.group(1);
                char fenceChar = marker.charAt(0);
                int fenceLen = marker.length();
                String lang = fence.group(2).trim();
                int space = lang.indexOf(' ');
                if (space > 0) lang = lang.substring(0, space);
                StringBuilder code = new StringBuilder();
                i++;
                while (i < end) {
                    if (isClosingFence(lines[i], fenceChar, fenceLen)) {
                        i++;
                        break;
                    }
                    code.append(lines[i]).append('\n');
                    i++;
                }
                out.append("<pre><code");
                if (!lang.isEmpty()) {
                    out.append(" class=\"language-").append(escapeAttr(lang)).append('"');
                }
                out.append('>').append(escapeHtml(code.toString())).append("</code></pre>\n");
                continue;
            }

            // 2. ATX heading (# .. ######)
            Matcher heading = ATX_HEADING.matcher(line);
            if (heading.matches()) {
                int level = heading.group(1).length();
                String text = heading.group(2) == null ? "" : heading.group(2).trim();
                out.append("<h").append(level).append('>')
                        .append(renderInline(text))
                        .append("</h").append(level).append(">\n");
                i++;
                continue;
            }

            // 3. Horizontal rule
            if (HORIZONTAL_RULE.matcher(line).matches()) {
                out.append("<hr>\n");
                i++;
                continue;
            }

            // 4. GFM table
            if (i + 1 < end && looksLikeTableRow(line)) {
                String[] alignments = parseTableDelimiter(lines[i + 1], countTableCells(line));
                if (alignments != null) {
                    i = renderTable(lines, i, end, alignments, out);
                    continue;
                }
            }

            // 5. Blockquote
            if (isBlockquoteLine(line)) {
                List<String> quoted = new ArrayList<>();
                while (i < end && isBlockquoteLine(lines[i])) {
                    quoted.add(stripBlockquotePrefix(lines[i]));
                    i++;
                }
                out.append("<blockquote>\n");
                String[] qLines = quoted.toArray(new String[0]);
                renderBlocks(qLines, 0, qLines.length, out);
                out.append("</blockquote>\n");
                continue;
            }

            // 6. Unordered / ordered list (with nesting + task items)
            Matcher list = LIST_ITEM.matcher(line);
            if (list.matches()) {
                i = renderList(lines, i, end, out);
                continue;
            }

            // 7. Raw HTML block
            if (startsBlockHtml(line)) {
                StringBuilder raw = new StringBuilder();
                while (i < end && !isBlank(lines[i])) {
                    raw.append(lines[i]).append('\n');
                    i++;
                }
                out.append(sanitizeHtml(raw.toString())).append('\n');
                continue;
            }

            // 8. Paragraph (also handles Setext H1/H2 underline)
            if (i + 1 < end && isSetextUnderline(lines[i + 1])) {
                int level = lines[i + 1].trim().charAt(0) == '=' ? 1 : 2;
                out.append("<h").append(level).append('>')
                        .append(renderInline(line.trim()))
                        .append("</h").append(level).append(">\n");
                i += 2;
                continue;
            }

            StringBuilder para = new StringBuilder();
            while (i < end && !isBlank(lines[i])
                    && !FENCE_OPEN.matcher(lines[i]).matches()
                    && !ATX_HEADING.matcher(lines[i]).matches()
                    && !HORIZONTAL_RULE.matcher(lines[i]).matches()
                    && !isBlockquoteLine(lines[i])
                    && !LIST_ITEM.matcher(lines[i]).matches()
                    && !startsBlockHtml(lines[i])) {
                if (i + 1 < end && looksLikeTableRow(lines[i])
                        && parseTableDelimiter(lines[i + 1], countTableCells(lines[i])) != null) {
                    break;
                }
                if (para.length() > 0) {
                    String cur = para.toString();
                    if (cur.endsWith("  ") || cur.endsWith("\\")) {
                        if (cur.endsWith("\\")) para.setLength(para.length() - 1);
                        para.append("<br>");
                    } else {
                        para.append(' ');
                    }
                }
                para.append(lines[i].trim());
                i++;
            }
            out.append("<p>").append(renderInlineParagraph(para.toString())).append("</p>\n");
        }
    }

    private static int renderTable(String[] lines, int start, int end, String[] alignments, StringBuilder out) {
        String[] headerCells = splitTableRow(lines[start]);
        int colCount = alignments.length;
        out.append("<table><thead><tr>");
        for (int c = 0; c < colCount; c++) {
            String cell = c < headerCells.length ? headerCells[c].trim() : "";
            out.append("<th").append(alignAttr(alignments[c])).append('>')
                    .append(renderInline(cell)).append("</th>");
        }
        out.append("</tr></thead>");

        int i = start + 2;
        if (i < end && looksLikeTableRow(lines[i])) {
            out.append("<tbody>");
            while (i < end && !isBlank(lines[i]) && looksLikeTableRow(lines[i])) {
                String[] cells = splitTableRow(lines[i]);
                out.append("<tr>");
                for (int c = 0; c < colCount; c++) {
                    String cell = c < cells.length ? cells[c].trim() : "";
                    out.append("<td").append(alignAttr(alignments[c])).append('>')
                            .append(renderInline(cell)).append("</td>");
                }
                out.append("</tr>");
                i++;
            }
            out.append("</tbody>");
        }
        out.append("</table>\n");
        return i;
    }

    private static String alignAttr(String align) {
        if (align == null || align.isEmpty()) return "";
        return " style=\"text-align:" + align + "\"";
    }

    private static int renderList(String[] lines, int start, int end, StringBuilder out) {
        Deque<Boolean> orderedStack = new ArrayDeque<>();
        Deque<Integer> indentStack = new ArrayDeque<>();
        Deque<Boolean> liOpenStack = new ArrayDeque<>();

        int i = start;
        while (i < end) {
            String line = lines[i];
            if (isBlank(line)) {
                int peek = i + 1;
                while (peek < end && isBlank(lines[peek])) peek++;
                if (peek < end && LIST_ITEM.matcher(lines[peek]).matches()) {
                    i = peek;
                    continue;
                }
                break;
            }
            Matcher m = LIST_ITEM.matcher(line);
            if (!m.matches()) break;

            int indent = leadingWidth(m.group(1));
            boolean ordered = m.group(3) != null;
            String content = m.group(4);

            while (!indentStack.isEmpty() && indent < indentStack.peek()) {
                if (liOpenStack.pop()) out.append("</li>\n");
                out.append(orderedStack.pop() ? "</ol>\n" : "</ul>\n");
                indentStack.pop();
            }

            if (indentStack.isEmpty() || indent > indentStack.peek()) {
                indentStack.push(indent);
                orderedStack.push(ordered);
                liOpenStack.push(false);
                out.append(ordered ? "<ol>\n" : "<ul>\n");
            } else if (ordered != orderedStack.peek()) {
                if (liOpenStack.pop()) out.append("</li>\n");
                out.append(orderedStack.pop() ? "</ol>\n" : "</ul>\n");
                orderedStack.push(ordered);
                liOpenStack.push(false);
                out.append(ordered ? "<ol>\n" : "<ul>\n");
            } else if (liOpenStack.peek()) {
                out.append("</li>\n");
                liOpenStack.pop();
                liOpenStack.push(false);
            }

            Matcher task = TASK_PREFIX.matcher(content);
            if (!ordered && task.matches()) {
                boolean checked = !" ".equals(task.group(1));
                out.append("<li class=\"task-item\"><input class=\"task-cb\" type=\"checkbox\" disabled")
                        .append(checked ? " checked" : "")
                        .append('>')
                        .append(renderInline(task.group(2)));
            } else {
                out.append("<li>").append(renderInline(content));
            }
            liOpenStack.pop();
            liOpenStack.push(true);
            i++;
        }

        while (!indentStack.isEmpty()) {
            if (liOpenStack.pop()) out.append("</li>\n");
            out.append(orderedStack.pop() ? "</ol>\n" : "</ul>\n");
            indentStack.pop();
        }
        return i;
    }

    private static String renderInlineParagraph(String text) {
        // Preserve hard line breaks injected by renderBlocks before running inline escaping.
        String[] parts = text.split("<br>", -1);
        if (parts.length == 1) return renderInline(text);
        StringBuilder sb = new StringBuilder();
        for (int p = 0; p < parts.length; p++) {
            if (p > 0) sb.append("<br>");
            sb.append(renderInline(parts[p]));
        }
        return sb.toString();
    }

    static String renderInline(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder out = new StringBuilder(text.length() + 16);
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);

            // Backslash escape for ASCII punctuation
            if (c == '\\' && i + 1 < n && isAsciiPunctuation(text.charAt(i + 1))) {
                out.append(escapeHtmlChar(text.charAt(i + 1)));
                i += 2;
                continue;
            }

            // Inline code span
            if (c == '`') {
                int ticks = countRun(text, i, '`');
                int close = findClosingTicks(text, i + ticks, ticks);
                if (close >= 0) {
                    String inner = text.substring(i + ticks, close);
                    if (inner.length() >= 2 && inner.startsWith(" ") && inner.endsWith(" ") && !isBlank(inner)) {
                        inner = inner.substring(1, inner.length() - 1);
                    }
                    out.append("<code>").append(escapeHtml(inner)).append("</code>");
                    i = close + ticks;
                    continue;
                }
                for (int k = 0; k < ticks; k++) out.append('`');
                i += ticks;
                continue;
            }

            // Inline HTML tag (allowlisted + sanitized)
            if (c == '<') {
                // Autolink <https://...>
                int gt = text.indexOf('>', i + 1);
                if (gt > i + 1) {
                    String inside = text.substring(i + 1, gt);
                    if (isSafeUrl(inside) && (inside.startsWith("http://") || inside.startsWith("https://") || inside.startsWith("mailto:"))) {
                        String safeUrl = escapeAttr(inside);
                        out.append("<a href=\"").append(safeUrl).append("\">")
                                .append(escapeHtml(inside)).append("</a>");
                        i = gt + 1;
                        continue;
                    }
                    String tagText = text.substring(i, gt + 1);
                    Matcher tm = HTML_TAG_TOKEN.matcher(tagText);
                    if (tm.matches()) {
                        out.append(sanitizeSingleTag(tm));
                        i = gt + 1;
                        continue;
                    }
                }
                out.append("&lt;");
                i++;
                continue;
            }

            // Markdown image ![alt](url)
            if (c == '!' && i + 1 < n && text.charAt(i + 1) == '[') {
                int closeBracket = findMatchingBracket(text, i + 1);
                if (closeBracket > 0 && closeBracket + 1 < n && text.charAt(closeBracket + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 1) {
                        String alt = text.substring(i + 2, closeBracket);
                        String rawUrl = stripLinkTitle(text.substring(closeBracket + 2, closeParen).trim());
                        if (isSafeImageUrl(rawUrl)) {
                            out.append("<img src=\"").append(escapeAttr(rawUrl))
                                    .append("\" alt=\"").append(escapeAttr(alt)).append("\">");
                        } else {
                            out.append(escapeHtml(alt));
                        }
                        i = closeParen + 1;
                        continue;
                    }
                }
            }

            // Markdown link [label](url)
            if (c == '[') {
                int closeBracket = findMatchingBracket(text, i);
                if (closeBracket > 0 && closeBracket + 1 < n && text.charAt(closeBracket + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 1) {
                        String label = text.substring(i + 1, closeBracket);
                        String rawUrl = stripLinkTitle(text.substring(closeBracket + 2, closeParen).trim());
                        if (isSafeUrl(rawUrl)) {
                            out.append("<a href=\"").append(escapeAttr(rawUrl)).append("\">")
                                    .append(renderInline(label)).append("</a>");
                        } else {
                            out.append(renderInline(label));
                        }
                        i = closeParen + 1;
                        continue;
                    }
                }
            }

            // Bare http:// or https:// autolink
            if ((c == 'h' || c == 'H') && (text.regionMatches(true, i, "https://", 0, 8)
                    || text.regionMatches(true, i, "http://", 0, 7))) {
                Matcher urlM = URL_AUTOLINK.matcher(text.substring(i));
                if (urlM.find()) {
                    String rawUrl = trimTrailingUrlPunct(urlM.group());
                    if (!rawUrl.isEmpty() && isSafeUrl(rawUrl)) {
                        out.append("<a href=\"").append(escapeAttr(rawUrl)).append("\">")
                                .append(escapeHtml(rawUrl)).append("</a>");
                        i += rawUrl.length();
                        continue;
                    }
                }
            }

            // Strikethrough ~~text~~
            if (c == '~' && i + 1 < n && text.charAt(i + 1) == '~') {
                int close = text.indexOf("~~", i + 2);
                if (close > i + 2) {
                    out.append("<del>").append(renderInline(text.substring(i + 2, close))).append("</del>");
                    i = close + 2;
                    continue;
                }
            }

            // Emphasis / strong: ***, **, *, ___, __, _
            if (c == '*' || c == '_') {
                boolean wordBoundedBefore = c != '_' || i == 0 || !isWordChar(text.charAt(i - 1));
                int run = countRun(text, i, c);
                if (wordBoundedBefore && run >= 1 && i + run < n && !Character.isWhitespace(text.charAt(i + run))) {
                    int step = Math.min(run, 3);
                    String delim = step == 3 ? (c == '*' ? "***" : "___")
                            : (step == 2 ? (c == '*' ? "**" : "__") : String.valueOf(c));
                    int close = findClosingDelim(text, i + step, delim, c == '_');
                    if (close > i + step) {
                        String inner = text.substring(i + step, close);
                        if (step == 3) {
                            out.append("<strong><em>").append(renderInline(inner)).append("</em></strong>");
                        } else if (step == 2) {
                            out.append("<strong>").append(renderInline(inner)).append("</strong>");
                        } else {
                            out.append("<em>").append(renderInline(inner)).append("</em>");
                        }
                        i = close + step;
                        continue;
                    }
                }
                for (int k = 0; k < run; k++) out.append(c);
                i += run;
                continue;
            }

            out.append(escapeHtmlChar(c));
            i++;
        }
        return out.toString();
    }

    /** Sanitizes an HTML block using a strict allowlist of tags and safe attributes. */
    static String sanitizeHtml(String rawHtml) {
        if (rawHtml == null || rawHtml.isEmpty()) return "";
        StringBuilder out = new StringBuilder(rawHtml.length());
        Matcher m = HTML_TAG_TOKEN.matcher(rawHtml);
        int pos = 0;
        Deque<String> dropStack = new ArrayDeque<>();
        while (m.find()) {
            if (dropStack.isEmpty()) {
                String textChunk = rawHtml.substring(pos, m.start());
                out.append(escapeHtmlPreservingEntities(textChunk));
            }
            pos = m.end();
            String token = m.group(0);
            if (token.startsWith("<!--")) continue;
            boolean closing = "/".equals(m.group(1));
            String tag = m.group(2).toLowerCase(Locale.ROOT);
            boolean selfClosing = "/".equals(m.group(4)) || VOID_TAGS.contains(tag);

            if (DROP_CONTENT_TAGS.contains(tag)) {
                if (closing) {
                    if (!dropStack.isEmpty() && dropStack.peek().equals(tag)) dropStack.pop();
                } else if (!selfClosing) {
                    dropStack.push(tag);
                }
                continue;
            }
            if (!dropStack.isEmpty()) continue;
            out.append(sanitizeSingleTag(m));
        }
        if (dropStack.isEmpty() && pos < rawHtml.length()) {
            out.append(escapeHtmlPreservingEntities(rawHtml.substring(pos)));
        }
        return out.toString();
    }

    private static String sanitizeSingleTag(Matcher m) {
        String token = m.group(0);
        if (token.startsWith("<!--")) return "";
        boolean closing = "/".equals(m.group(1));
        String tag = m.group(2).toLowerCase(Locale.ROOT);
        if (!ALLOWED_TAGS.contains(tag)) return "";
        if (closing) return VOID_TAGS.contains(tag) ? "" : "</" + tag + ">";

        String rawAttrs = m.group(3) == null ? "" : m.group(3);
        StringBuilder sb = new StringBuilder("<").append(tag);
        Matcher attrM = HTML_ATTR.matcher(rawAttrs);
        while (attrM.find()) {
            String attr = attrM.group(1).toLowerCase(Locale.ROOT);
            String val = attrM.group(2) != null ? attrM.group(2)
                    : (attrM.group(3) != null ? attrM.group(3)
                    : (attrM.group(4) != null ? attrM.group(4) : ""));
            if (attr.startsWith("on") || attr.equals("style")) continue;
            switch (attr) {
                case "align" -> {
                    String a = val.trim().toLowerCase(Locale.ROOT);
                    if (ALLOWED_ALIGN.contains(a)) {
                        sb.append(" align=\"").append(a).append('"');
                    }
                }
                case "href" -> {
                    if ("a".equals(tag) && isSafeUrl(val.trim())) {
                        sb.append(" href=\"").append(escapeAttr(val.trim())).append('"');
                    }
                }
                case "src" -> {
                    if ("img".equals(tag) && isSafeImageUrl(val.trim())) {
                        sb.append(" src=\"").append(escapeAttr(val.trim())).append('"');
                    }
                }
                case "alt", "title" -> sb.append(' ').append(attr).append("=\"").append(escapeAttr(val)).append('"');
                case "width", "height" -> {
                    if (SAFE_DIMENSION.matcher(val.trim()).matches()) {
                        sb.append(' ').append(attr).append("=\"").append(val.trim()).append('"');
                    }
                }
                case "colspan", "rowspan", "start" -> {
                    if (SAFE_INT.matcher(val.trim()).matches()) {
                        sb.append(' ').append(attr).append("=\"").append(val.trim()).append('"');
                    }
                }
                case "open" -> {
                    if ("details".equals(tag)) sb.append(" open");
                }
                default -> {}
            }
        }
        sb.append('>');
        return sb.toString();
    }

    private static boolean startsBlockHtml(String line) {
        Matcher m = BLOCK_HTML_START.matcher(line);
        if (!m.find()) return false;
        String tag = m.group(2).toLowerCase(Locale.ROOT);
        return BLOCK_HTML_TAGS.contains(tag);
    }

    private static boolean isBlank(String s) {
        if (s == null) return true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\t' && c != '\r' && c != '\n') return false;
        }
        return true;
    }

    private static boolean isClosingFence(String line, char ch, int minLen) {
        int i = 0;
        while (i < line.length() && i < 3 && line.charAt(i) == ' ') i++;
        int count = 0;
        while (i < line.length() && line.charAt(i) == ch) {
            count++;
            i++;
        }
        return count >= minLen && isBlank(line.substring(i));
    }

    private static boolean isBlockquoteLine(String line) {
        int i = 0;
        while (i < line.length() && i < 3 && line.charAt(i) == ' ') i++;
        return i < line.length() && line.charAt(i) == '>';
    }

    private static String stripBlockquotePrefix(String line) {
        int i = 0;
        while (i < line.length() && i < 3 && line.charAt(i) == ' ') i++;
        if (i < line.length() && line.charAt(i) == '>') {
            i++;
            if (i < line.length() && line.charAt(i) == ' ') i++;
        }
        return line.substring(i);
    }

    private static boolean isSetextUnderline(String line) {
        String t = line.trim();
        if (t.length() < 2) return false;
        char ch = t.charAt(0);
        if (ch != '=' && ch != '-') return false;
        for (int i = 1; i < t.length(); i++) {
            if (t.charAt(i) != ch) return false;
        }
        return true;
    }

    private static boolean looksLikeTableRow(String line) {
        return line != null && line.indexOf('|') >= 0;
    }

    private static int countTableCells(String line) {
        return splitTableRow(line).length;
    }

    private static String[] splitTableRow(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("|") && !trimmed.endsWith("\\|")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '\\' && i + 1 < trimmed.length() && trimmed.charAt(i + 1) == '|') {
                cur.append('|');
                i++;
            } else if (c == '|') {
                cells.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        cells.add(cur.toString());
        return cells.toArray(new String[0]);
    }

    private static String[] parseTableDelimiter(String line, int headerCols) {
        if (!looksLikeTableRow(line)) return null;
        String[] parts = splitTableRow(line);
        if (parts.length == 0 || parts.length != headerCols) return null;
        String[] alignments = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String cell = parts[i].trim();
            if (cell.isEmpty() || !TABLE_SEP_CELL.matcher(cell).matches()) return null;
            boolean left = cell.startsWith(":");
            boolean right = cell.endsWith(":");
            if (left && right) alignments[i] = "center";
            else if (right) alignments[i] = "right";
            else if (left) alignments[i] = "left";
            else alignments[i] = "";
        }
        return alignments;
    }

    private static int leadingWidth(String ws) {
        int w = 0;
        for (int i = 0; i < ws.length(); i++) {
            w += ws.charAt(i) == '\t' ? 4 : 1;
        }
        return w;
    }

    private static int countRun(String s, int start, char ch) {
        int i = start;
        while (i < s.length() && s.charAt(i) == ch) i++;
        return i - start;
    }

    private static int findClosingTicks(String s, int from, int len) {
        int i = from;
        while (i < s.length()) {
            if (s.charAt(i) == '`') {
                int run = countRun(s, i, '`');
                if (run == len) return i;
                i += run;
            } else {
                i++;
            }
        }
        return -1;
    }

    private static int findMatchingBracket(String s, int openIdx) {
        int depth = 0;
        for (int i = openIdx; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private static int findClosingDelim(String s, int from, String delim, boolean underscore) {
        int idx = from;
        int len = delim.length();
        while ((idx = s.indexOf(delim, idx)) >= 0) {
            if (idx > 0 && s.charAt(idx - 1) == '\\') {
                idx++;
                continue;
            }
            if (Character.isWhitespace(s.charAt(idx - 1))) {
                idx++;
                continue;
            }
            int after = idx + len;
            if (underscore && after < s.length() && isWordChar(s.charAt(after))) {
                idx++;
                continue;
            }
            return idx;
        }
        return -1;
    }

    private static String stripLinkTitle(String raw) {
        if (raw.startsWith("<") && raw.endsWith(">") && raw.length() > 2) {
            return raw.substring(1, raw.length() - 1).trim();
        }
        int sp = raw.indexOf(' ');
        if (sp > 0) {
            String rest = raw.substring(sp + 1).trim();
            if ((rest.startsWith("\"") && rest.endsWith("\""))
                    || (rest.startsWith("'") && rest.endsWith("'"))) {
                return raw.substring(0, sp).trim();
            }
        }
        return raw;
    }

    private static String trimTrailingUrlPunct(String url) {
        int end = url.length();
        while (end > 0) {
            char c = url.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                    || c == '\'' || c == '"') {
                end--;
            } else if (c == ')' && countChar(url, ')', end) > countChar(url, '(', end)) {
                end--;
            } else {
                break;
            }
        }
        return url.substring(0, end);
    }

    private static int countChar(String s, char target, int limit) {
        int count = 0;
        for (int i = 0; i < limit; i++) {
            if (s.charAt(i) == target) count++;
        }
        return count;
    }

    private static boolean isSafeUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        String lower = stripControlChars(url).toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:")
                || lower.startsWith("data:") || lower.startsWith("intent:")
                || lower.startsWith("file:")) {
            return false;
        }
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("mailto:") || lower.startsWith("#")
                || !hasScheme(lower);
    }

    private static boolean isSafeImageUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        String lower = stripControlChars(url).toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:")
                || lower.startsWith("intent:")) {
            return false;
        }
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("file://") || lower.startsWith("data:image/")
                || !hasScheme(lower);
    }

    private static boolean hasScheme(String lower) {
        int colon = lower.indexOf(':');
        if (colon <= 0) return false;
        int slash = lower.indexOf('/');
        if (slash >= 0 && slash < colon) return false;
        int q = lower.indexOf('?');
        if (q >= 0 && q < colon) return false;
        return true;
    }

    private static String stripControlChars(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c > 0x20) sb.append(c);
        }
        return sb.toString();
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean isAsciiPunctuation(char c) {
        return (c >= '!' && c <= '/') || (c >= ':' && c <= '@')
                || (c >= '[' && c <= '`') || (c >= '{' && c <= '~');
    }

    private static String escapeHtml(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) sb.append(escapeHtmlChar(s.charAt(i)));
        return sb.toString();
    }

    private static String escapeHtmlPreservingEntities(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') sb.append("&lt;");
            else if (c == '>') sb.append("&gt;");
            else sb.append(c);
        }
        return sb.toString();
    }

    private static String escapeHtmlChar(char c) {
        return switch (c) {
            case '&' -> "&amp;";
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            case '"' -> "&quot;";
            default -> String.valueOf(c);
        };
    }

    private static String escapeAttr(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
