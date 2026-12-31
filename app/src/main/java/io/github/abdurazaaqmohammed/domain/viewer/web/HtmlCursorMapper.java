package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.editor.text.CodePreviewMapperRules;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.HtmlElementTarget;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.MappingResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.SourceKind;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.SourceLocation;

import static io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.escapeCssIdent;
import static io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.offsetToLine1Based;
import static io.github.abdurazaaqmohammed.domain.viewer.web.CssCursorMapper.mapCssCursor;
import static io.github.abdurazaaqmohammed.domain.viewer.web.JsCursorMapper.mapJsCursor;

/**
 * HTML cursor mapping and reverse element-to-source lookup for the live preview.
 *
 * <p>Origin: feature/webpreview/livecoding/CodePreviewMapper.java:86-100,118-495 (constants, inline
 * style extraction, HtmlNode parse tree, mapHtmlCursor, findHtmlSourceLocation, selector helpers).
 */
public final class HtmlCursorMapper {

    /** Origin: CodePreviewMapper.java:86-88. */
    private static final Set<String> VOID_TAGS = new HashSet<>(Arrays.asList(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr", "!doctype"
    ));

    /** Origin: CodePreviewMapper.java:90-92. */
    private static final Set<String> NON_VISUAL_HTML_TAGS = new HashSet<>(Arrays.asList(
            "html", "head", "title", "meta", "link", "script", "style", "base", "!doctype"
    ));

    /** Origin: CodePreviewMapper.java:94. */
    private static final Pattern ATTR_ID_PATTERN = Pattern.compile("(?i)(?:^|\\s)id\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    /** Origin: CodePreviewMapper.java:95. */
    private static final Pattern ATTR_CLASS_PATTERN = Pattern.compile("(?i)(?:^|\\s)class\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");

    private HtmlCursorMapper() {}

    /**
     * Checks whether the only change between two versions of an HTML document lies inside inline &lt;style&gt; blocks.
     * If so, returns the updated CSS bodies in order so the preview can hot-swap styles without reloading.
     *
     * <p>Origin: CodePreviewMapper.java:118-150.
     */
    public static List<String> extractInlineStylesIfOnlyStyleContentChanged(String oldHtml, String newHtml) {
        if (oldHtml == null || newHtml == null) return null;
        List<int[]> oldRanges = findInlineStyleBodyRanges(oldHtml);
        List<int[]> newRanges = findInlineStyleBodyRanges(newHtml);
        if (oldRanges.isEmpty() || oldRanges.size() != newRanges.size()) return null;

        StringBuilder oldSkeleton = new StringBuilder(oldHtml.length());
        int last = 0;
        for (int[] r : oldRanges) {
            oldSkeleton.append(oldHtml, last, r[0]);
            last = r[1];
        }
        oldSkeleton.append(oldHtml, last, oldHtml.length());

        StringBuilder newSkeleton = new StringBuilder(newHtml.length());
        List<String> newStyles = new ArrayList<>(newRanges.size());
        last = 0;
        for (int[] r : newRanges) {
            newSkeleton.append(newHtml, last, r[0]);
            newStyles.add(newHtml.substring(r[0], r[1]));
            last = r[1];
        }
        newSkeleton.append(newHtml, last, newHtml.length());

        if (!oldSkeleton.toString().contentEquals(newSkeleton)) {
            return null;
        }
        return newStyles;
    }

    /** Origin: CodePreviewMapper.java:152-166. */
    private static List<int[]> findInlineStyleBodyRanges(String html) {
        List<int[]> ranges = new ArrayList<>();
        Matcher openMatcher = Pattern.compile("(?i)<style\\b[^>]*>").matcher(html);
        Pattern closePattern = Pattern.compile("(?i)</style\\s*>");
        int searchFrom = 0;
        while (openMatcher.find(searchFrom)) {
            int bodyStart = openMatcher.end();
            Matcher closeMatcher = closePattern.matcher(html);
            if (!closeMatcher.find(bodyStart)) break;
            int bodyEnd = closeMatcher.start();
            ranges.add(new int[]{bodyStart, bodyEnd});
            searchFrom = closeMatcher.end();
        }
        return ranges;
    }

    // --- HTML & embedded CSS/JS mapping ---

    /** Origin: CodePreviewMapper.java:170-192. */
    private static final class HtmlNode {
        final String tag;
        final String id;
        final String classes;
        final int startOffset;
        final int line1Based;
        final int column0Based;
        final int nthOfType;
        final HtmlNode parent;
        int endOffset = -1;
        final Map<String, Integer> childTagCounts = new HashMap<>();

        HtmlNode(String tag, String id, String classes, int startOffset, int line1Based, int column0Based, int nthOfType, HtmlNode parent) {
            this.tag = tag;
            this.id = id;
            this.classes = classes;
            this.startOffset = startOffset;
            this.line1Based = line1Based;
            this.column0Based = column0Based;
            this.nthOfType = nthOfType;
            this.parent = parent;
        }
    }

    /** Origin: CodePreviewMapper.java:194-234. */
    static MappingResult mapHtmlCursor(String html, int offset, int line1Based) {
        List<HtmlNode> allNodes = parseHtmlNodes(html);
        HtmlNode deepest = null;
        for (HtmlNode n : allNodes) {
            if (offset >= n.startOffset && (n.endOffset < 0 || offset <= n.endOffset)) {
                deepest = n;
            }
        }
        if (deepest == null) {
            return new MappingResult(false, false, "", "", SourceKind.HTML, line1Based);
        }

        if ("style".equals(deepest.tag)) {
            int bodyStart = html.indexOf('>', deepest.startOffset);
            if (bodyStart >= 0 && offset > bodyStart) {
                String cssChunk = html.substring(bodyStart + 1, deepest.endOffset > bodyStart ? Math.min(html.length(), deepest.endOffset) : html.length());
                MappingResult cssRes = mapCssCursor(cssChunk, offset - (bodyStart + 1), line1Based);
                if (cssRes.visualMappable) return cssRes;
            }
            return new MappingResult(false, false, "", "<style>", SourceKind.CSS, line1Based);
        }

        if ("script".equals(deepest.tag)) {
            int bodyStart = html.indexOf('>', deepest.startOffset);
            if (bodyStart >= 0 && offset > bodyStart) {
                String jsChunk = html.substring(bodyStart + 1,
                        deepest.endOffset > bodyStart ? Math.min(html.length(), deepest.endOffset) : html.length());
                int baseLineOffset = offsetToLine1Based(html, bodyStart + 1) - 1;
                return mapJsCursor(jsChunk, offset - (bodyStart + 1), Math.max(1, line1Based - baseLineOffset), baseLineOffset);
            }
            return new MappingResult(false, false, "", "<script>", SourceKind.JS, line1Based);
        }

        if (NON_VISUAL_HTML_TAGS.contains(deepest.tag)) {
            return new MappingResult(false, false, "", "<" + deepest.tag + ">", SourceKind.HTML, deepest.line1Based);
        }

        String selector = buildSelectorForNode(deepest);
        String label = formatNodeLabel(deepest);
        return new MappingResult(!selector.isEmpty(), false, selector, label, SourceKind.HTML, deepest.line1Based);
    }

    /** Origin: CodePreviewMapper.java:236-279. */
    public static SourceLocation findHtmlSourceLocation(String html, HtmlElementTarget target) {
        if (html == null || html.isEmpty() || target == null) return null;
        List<HtmlNode> nodes = parseHtmlNodes(html);
        HtmlNode best = null;
        int bestScore = Integer.MIN_VALUE;

        Set<String> targetClasses = splitClasses(target.className);
        for (HtmlNode n : nodes) {
            if (!target.tagName.isEmpty() && !n.tag.equals(target.tagName)) continue;
            if (NON_VISUAL_HTML_TAGS.contains(n.tag)) continue;

            int score = 10;
            if (!target.id.isEmpty()) {
                if (target.id.equals(n.id)) score += 500;
                else if (!n.id.isEmpty()) score -= 200;
            }
            if (!targetClasses.isEmpty()) {
                Set<String> nodeClasses = splitClasses(n.classes);
                int shared = 0;
                for (String c : targetClasses) {
                    if (nodeClasses.contains(c)) shared++;
                }
                score += shared * 40;
            }
            if (!target.structuralPath.isEmpty()) {
                List<String> nodePath = buildStructuralPath(n);
                score += compareStructuralPath(nodePath, target.structuralPath);
            }
            if (!target.textSnippet.isEmpty() && n.endOffset > n.startOffset) {
                int bodyStart = html.indexOf('>', n.startOffset);
                if (bodyStart >= 0 && bodyStart < n.endOffset && n.endOffset <= html.length()) {
                    String inner = html.substring(bodyStart + 1, n.endOffset).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
                    if (inner.equals(target.textSnippet)) score += 120;
                    else if (inner.contains(target.textSnippet)) score += 60;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = n;
            }
        }
        if (best == null) return null;
        return new SourceLocation(best.line1Based, best.column0Based, best.tag);
    }

    /** Origin: CodePreviewMapper.java:281-413. */
    private static List<HtmlNode> parseHtmlNodes(String html) {
        List<HtmlNode> nodes = new ArrayList<>();
        Deque<HtmlNode> stack = new ArrayDeque<>();
        int n = html.length();
        int line = 1;
        int lineStart = 0;
        int i = 0;

        while (i < n) {
            char ch = html.charAt(i);
            if (ch == '\n') {
                line++;
                lineStart = i + 1;
                i++;
                continue;
            }
            if (ch != '<') {
                i++;
                continue;
            }
            // HTML comment
            if (html.startsWith("<!--", i)) {
                int end = html.indexOf("-->", i + 4);
                int nextPos = end < 0 ? n : end + 3;
                for (int k = i; k < nextPos; k++) {
                    if (html.charAt(k) == '\n') {
                        line++;
                        lineStart = k + 1;
                    }
                }
                i = nextPos;
                continue;
            }
            // Closing tag </tag>
            if (i + 1 < n && html.charAt(i + 1) == '/') {
                int gt = html.indexOf('>', i + 2);
                if (gt < 0) break;
                String closeName = html.substring(i + 2, gt).trim().toLowerCase(Locale.ROOT);
                while (!stack.isEmpty()) {
                    HtmlNode top = stack.pop();
                    top.endOffset = gt;
                    if (top.tag.equals(closeName)) break;
                }
                for (int k = i; k <= gt; k++) {
                    if (html.charAt(k) == '\n') {
                        line++;
                        lineStart = k + 1;
                    }
                }
                i = gt + 1;
                continue;
            }
            // Processing instruction or <!DOCTYPE>
            if (i + 1 < n && (html.charAt(i + 1) == '!' || html.charAt(i + 1) == '?')) {
                int gt = html.indexOf('>', i + 2);
                if (gt < 0) break;
                for (int k = i; k <= gt; k++) {
                    if (html.charAt(k) == '\n') {
                        line++;
                        lineStart = k + 1;
                    }
                }
                i = gt + 1;
                continue;
            }
            // Opening tag
            int gt = findTagEnd(html, i);
            if (gt < 0) break;

            String inside = html.substring(i + 1, gt);
            boolean selfClosing = inside.endsWith("/");
            if (selfClosing) inside = inside.substring(0, inside.length() - 1);
            String trimmed = inside.trim();
            if (trimmed.isEmpty()) {
                i = gt + 1;
                continue;
            }
            int sp = 0;
            while (sp < trimmed.length() && !Character.isWhitespace(trimmed.charAt(sp))) sp++;
            String tagName = trimmed.substring(0, sp).toLowerCase(Locale.ROOT);
            String attrs = sp < trimmed.length() ? trimmed.substring(sp) : "";
            String id = extractAttr(ATTR_ID_PATTERN, attrs);
            String classes = extractAttr(ATTR_CLASS_PATTERN, attrs);

            HtmlNode parent = stack.peek();
            int nth = 1;
            if (parent != null) {
                Integer prevCount = parent.childTagCounts.get(tagName);
                nth = (prevCount == null ? 0 : prevCount) + 1;
                parent.childTagCounts.put(tagName, nth);
            }
            HtmlNode node = new HtmlNode(tagName, id, classes, i, line, i - lineStart, nth, parent);
            nodes.add(node);

            if (selfClosing || VOID_TAGS.contains(tagName)) {
                node.endOffset = gt;
            } else {
                stack.push(node);
            }

            for (int k = i; k <= gt; k++) {
                if (html.charAt(k) == '\n') {
                    line++;
                    lineStart = k + 1;
                }
            }
            i = gt + 1;

            // Raw-text elements (<script>, <style>): jump directly to closing tag so JS/CSS '<' chars aren't parsed as HTML
            if (("script".equals(tagName) || "style".equals(tagName)) && !selfClosing) {
                Matcher closeMatcher = Pattern.compile("(?i)</" + tagName + "\\s*>").matcher(html);
                if (closeMatcher.find(i)) {
                    int cStart = closeMatcher.start();
                    int cEnd = closeMatcher.end() - 1;
                    for (int k = i; k <= cEnd; k++) {
                        if (html.charAt(k) == '\n') {
                            line++;
                            lineStart = k + 1;
                        }
                    }
                    if (!stack.isEmpty() && stack.peek() == node) {
                        stack.pop();
                    }
                    node.endOffset = cStart;
                    i = cEnd + 1;
                }
            }
        }
        while (!stack.isEmpty()) {
            stack.pop().endOffset = n - 1;
        }
        return nodes;
    }

    /** Origin: CodePreviewMapper.java:415-417. */
    private static int findTagEnd(String html, int openPos) {
        return CodePreviewMapperRules.defaultInstance.findTagEnd(html, openPos);
    }

    /** Origin: CodePreviewMapper.java:419-427. */
    private static String extractAttr(Pattern p, String attrs) {
        if (attrs == null || attrs.isEmpty()) return "";
        Matcher m = p.matcher(attrs);
        if (!m.find()) return "";
        for (int g = 1; g <= 3; g++) {
            if (m.group(g) != null) return m.group(g).trim();
        }
        return "";
    }

    /** Origin: CodePreviewMapper.java:429-453. */
    private static String buildSelectorForNode(HtmlNode node) {
        if (node == null) return "";
        if (!node.id.isEmpty()) {
            return "#" + escapeCssIdent(node.id);
        }
        List<String> parts = new ArrayList<>();
        HtmlNode cur = node;
        while (cur != null) {
            if (!cur.id.isEmpty()) {
                parts.add(0, "#" + escapeCssIdent(cur.id));
                break;
            }
            if ("html".equals(cur.tag)) {
                cur = cur.parent;
                continue;
            }
            if ("body".equals(cur.tag)) {
                parts.add(0, "body");
            } else {
                parts.add(0, cur.tag + ":nth-of-type(" + cur.nthOfType + ")");
            }
            cur = cur.parent;
        }
        return String.join(" > ", parts);
    }

    /** Origin: CodePreviewMapper.java:455-461. */
    private static String formatNodeLabel(HtmlNode node) {
        if (node == null) return "";
        if (!node.id.isEmpty()) {
            return "<" + node.tag + "#" + node.id + ">";
        }
        return "<" + node.tag + ">";
    }

    /** Origin: CodePreviewMapper.java:463-473. */
    private static List<String> buildStructuralPath(HtmlNode node) {
        List<String> path = new ArrayList<>();
        HtmlNode cur = node;
        while (cur != null) {
            if (!"html".equals(cur.tag)) {
                path.add(0, cur.tag + ":" + cur.nthOfType);
            }
            cur = cur.parent;
        }
        return path;
    }

    /** Origin: CodePreviewMapper.java:475-486. */
    private static int compareStructuralPath(List<String> nodePath, List<String> targetPath) {
        int score = 0;
        int min = Math.min(nodePath.size(), targetPath.size());
        for (int i = 1; i <= min; i++) {
            String a = nodePath.get(nodePath.size() - i);
            String b = targetPath.get(targetPath.size() - i);
            if (a.equals(b)) score += 35;
            else break;
        }
        if (nodePath.size() == targetPath.size() && score > 0) score += 20;
        return score;
    }

    /** Origin: CodePreviewMapper.java:488-495. */
    private static Set<String> splitClasses(String raw) {
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String tok : raw.trim().split("\\s+")) {
            if (!tok.isEmpty()) out.add(tok);
        }
        return out;
    }
}
