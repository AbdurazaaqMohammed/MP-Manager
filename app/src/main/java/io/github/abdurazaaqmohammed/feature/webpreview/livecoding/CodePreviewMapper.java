package io.github.abdurazaaqmohammed.feature.webpreview.livecoding;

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

/**
 * Pure, dependency-free mapper between source code positions (HTML, CSS, inline styles, JS DOM queries)
 * and DOM elements in the live WebView preview, plus reverse element-to-source line lookup.
 */
public final class CodePreviewMapper {

    public enum SourceKind {
        HTML,
        CSS,
        JS,
        OTHER
    }

    public static final class MappingResult {
        public final boolean visualMappable;
        public final boolean matchMultiple;
        public final String cssSelector;
        public final String displayLabel;
        public final SourceKind sourceKind;
        public final int sourceLine1Based;

        public MappingResult(boolean visualMappable,
                             boolean matchMultiple,
                             String cssSelector,
                             String displayLabel,
                             SourceKind sourceKind,
                             int sourceLine1Based) {
            this.visualMappable = visualMappable;
            this.matchMultiple = matchMultiple;
            this.cssSelector = cssSelector == null ? "" : cssSelector;
            this.displayLabel = displayLabel == null ? "" : displayLabel;
            this.sourceKind = sourceKind;
            this.sourceLine1Based = sourceLine1Based;
        }
    }

    public static final class HtmlElementTarget {
        public final String tagName;
        public final String id;
        public final String className;
        public final String textSnippet;
        public final List<String> structuralPath; // e.g. ["body:1", "div:2", "button:1"]

        public HtmlElementTarget(String tagName,
                                 String id,
                                 String className,
                                 String textSnippet,
                                 List<String> structuralPath) {
            this.tagName = tagName == null ? "" : tagName.toLowerCase(Locale.ROOT);
            this.id = id == null ? "" : id;
            this.className = className == null ? "" : className;
            this.textSnippet = textSnippet == null ? "" : textSnippet.trim();
            this.structuralPath = structuralPath != null ? structuralPath : new ArrayList<>();
        }
    }

    public static final class SourceLocation {
        public final int line1Based;
        public final int column0Based;
        public final String tagName;

        public SourceLocation(int line1Based, int column0Based, String tagName) {
            this.line1Based = Math.max(1, line1Based);
            this.column0Based = Math.max(0, column0Based);
            this.tagName = tagName;
        }
    }

    private static final Set<String> VOID_TAGS = new HashSet<>(Arrays.asList(
            "area", "base", "br", "col", "embed", "hr", "img", "input",
            "link", "meta", "param", "source", "track", "wbr", "!doctype"
    ));

    private static final Set<String> NON_VISUAL_HTML_TAGS = new HashSet<>(Arrays.asList(
            "html", "head", "title", "meta", "link", "script", "style", "base", "!doctype"
    ));

    private static final Pattern ATTR_ID_PATTERN = Pattern.compile("(?i)(?:^|\\s)id\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern ATTR_CLASS_PATTERN = Pattern.compile("(?i)(?:^|\\s)class\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern JS_GET_BY_ID = Pattern.compile("getElementById\\s*\\(\\s*['\"]([A-Za-z0-9_:\\-]+)['\"]\\s*\\)");
    private static final Pattern JS_QUERY_SELECTOR = Pattern.compile("querySelector(?:All)?\\s*\\(\\s*(['\"])((?:\\\\.|(?!\\1).)+)\\1\\s*\\)");
    private static final Pattern JS_GET_BY_CLASS = Pattern.compile("getElementsByClassName\\s*\\(\\s*['\"]([^'\"]+)['\"]\\s*\\)");
    private static final Pattern JS_FUNC_HEADER = Pattern.compile("(?:function\\s+([A-Za-z0-9_$]+)|(?:const|let|var)\\s+([A-Za-z0-9_$]+)\\s*=\\s*(?:async\\s*)?(?:\\([^)]*\\)|[A-Za-z0-9_$]+)\\s*=>|([A-Za-z0-9_$]+)\\s*\\([^)]*\\)\\s*\\{)");
    private static final Pattern PSEUDO_DYNAMIC_STRIP = Pattern.compile("::(?:before|after|placeholder|selection|first-line|first-letter|marker|backdrop)|:(?:hover|focus|focus-visible|focus-within|active|visited|link|target)(?![A-Za-z0-9_-])", Pattern.CASE_INSENSITIVE);

    private CodePreviewMapper() {}

    public static MappingResult mapCursorToPreview(String filePath, String content, int line1Based, int column0Based) {
        if (content == null || content.isEmpty()) {
            return new MappingResult(false, false, "", "", SourceKind.OTHER, Math.max(1, line1Based));
        }
        int offset = lineColumnToOffset(content, line1Based, column0Based);
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(filePath);
        return switch (lang) {
            case HTML, SVG -> mapHtmlCursor(content, offset, line1Based);
            case CSS -> mapCssCursor(content, offset, line1Based);
            case JS -> mapJsCursor(content, offset, line1Based);
            default -> new MappingResult(false, false, "", "", SourceKind.OTHER, line1Based);
        };
    }

    /**
     * Checks whether the only change between two versions of an HTML document lies inside inline &lt;style&gt; blocks.
     * If so, returns the updated CSS bodies in order so the preview can hot-swap styles without reloading.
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

    private static MappingResult mapHtmlCursor(String html, int offset, int line1Based) {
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
                String cssChunk = html.substring(bodyStart + 1,
                        deepest.endOffset > bodyStart ? Math.min(html.length(), deepest.endOffset) : html.length());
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

    private static int findTagEnd(String html, int openPos) {
        char quote = 0;
        for (int i = openPos + 1; i < html.length(); i++) {
            char c = html.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else {
                if (c == '"' || c == '\'') quote = c;
                else if (c == '>') return i;
            }
        }
        return -1;
    }

    private static String extractAttr(Pattern p, String attrs) {
        if (attrs == null || attrs.isEmpty()) return "";
        Matcher m = p.matcher(attrs);
        if (!m.find()) return "";
        for (int g = 1; g <= 3; g++) {
            if (m.group(g) != null) return m.group(g).trim();
        }
        return "";
    }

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

    private static String formatNodeLabel(HtmlNode node) {
        if (node == null) return "";
        if (!node.id.isEmpty()) {
            return "<" + node.tag + "#" + node.id + ">";
        }
        return "<" + node.tag + ">";
    }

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

    private static Set<String> splitClasses(String raw) {
        Set<String> out = new HashSet<>();
        if (raw == null) return out;
        for (String tok : raw.trim().split("\\s+")) {
            if (!tok.isEmpty()) out.add(tok);
        }
        return out;
    }

    private static String escapeCssIdent(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                sb.append(c);
            } else {
                sb.append('\\').append(c);
            }
        }
        return sb.toString();
    }

    // --- CSS mapping ---

    private static final class CssRule {
        final String rawSelector;
        final int headerStart;
        final int bodyEnd;

        CssRule(String rawSelector, int headerStart, int bodyEnd) {
            this.rawSelector = rawSelector;
            this.headerStart = headerStart;
            this.bodyEnd = bodyEnd;
        }
    }

    private static MappingResult mapCssCursor(String css, int offset, int line1Based) {
        List<CssRule> rules = parseCssRules(css);
        CssRule matched = null;
        for (CssRule r : rules) {
            if (offset >= r.headerStart && offset <= r.bodyEnd) {
                matched = r;
            }
        }
        if (matched == null) {
            return new MappingResult(false, true, "", "", SourceKind.CSS, line1Based);
        }
        String cleaned = cleanCssSelectorList(matched.rawSelector);
        if (cleaned.isEmpty()) {
            return new MappingResult(false, true, "", matched.rawSelector.trim(), SourceKind.CSS, line1Based);
        }
        return new MappingResult(true, true, cleaned, cleaned, SourceKind.CSS, offsetToLine1Based(css, matched.headerStart));
    }

    private static List<CssRule> parseCssRules(String css) {
        List<CssRule> out = new ArrayList<>();
        int n = css.length();
        int i = 0;
        int segmentStart = 0;
        int braceDepth = 0;
        int atRuleDepth = -1;
        Deque<Integer> ruleStartStack = new ArrayDeque<>();
        Deque<String> ruleHeaderStack = new ArrayDeque<>();
        Deque<Boolean> isAtWrapperStack = new ArrayDeque<>();

        while (i < n) {
            char c = css.charAt(i);
            // Skip comments
            if (c == '/' && i + 1 < n && css.charAt(i + 1) == '*') {
                int end = css.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                continue;
            }
            // Skip quoted strings
            if (c == '"' || c == '\'') {
                i = skipQuoted(css, i);
                continue;
            }
            if (c == '{') {
                String header = stripCssComments(css.substring(segmentStart, i)).trim();
                boolean atWrapper = header.startsWith("@")
                        && (header.toLowerCase(Locale.ROOT).startsWith("@media")
                        || header.toLowerCase(Locale.ROOT).startsWith("@supports")
                        || header.toLowerCase(Locale.ROOT).startsWith("@layer")
                        || header.toLowerCase(Locale.ROOT).startsWith("@container"));
                boolean ignoredAtBlock = header.startsWith("@") && !atWrapper;
                if (braceDepth == 0 || (atRuleDepth >= 0 && braceDepth == atRuleDepth)) {
                    ruleStartStack.push(segmentStart);
                    ruleHeaderStack.push(ignoredAtBlock ? "" : header);
                    isAtWrapperStack.push(atWrapper);
                    if (atWrapper) {
                        atRuleDepth = braceDepth + 1;
                    }
                } else {
                    ruleStartStack.push(-1);
                    ruleHeaderStack.push("");
                    isAtWrapperStack.push(false);
                }
                braceDepth++;
                segmentStart = i + 1;
            } else if (c == '}') {
                if (!ruleStartStack.isEmpty()) {
                    int hStart = ruleStartStack.pop();
                    String header = ruleHeaderStack.pop();
                    boolean wasAtWrapper = isAtWrapperStack.pop();
                    braceDepth = Math.max(0, braceDepth - 1);
                    if (wasAtWrapper) {
                        atRuleDepth = braceDepth;
                    } else if (hStart >= 0 && !header.isEmpty() && !header.startsWith("@")) {
                        out.add(new CssRule(header, hStart, i));
                    }
                }
                segmentStart = i + 1;
            } else if (c == ';' && (braceDepth == 0 || (atRuleDepth >= 0 && braceDepth == atRuleDepth))) {
                segmentStart = i + 1;
            }
            i++;
        }
        return out;
    }

    public static String cleanCssSelectorList(String rawSelector) {
        if (rawSelector == null) return "";
        String[] parts = splitTopLevelCommas(rawSelector);
        List<String> valid = new ArrayList<>();
        for (String part : parts) {
            String trimmed = PSEUDO_DYNAMIC_STRIP.matcher(part.trim()).replaceAll("").trim();
            if (!trimmed.isEmpty()
                    && !trimmed.equalsIgnoreCase("from")
                    && !trimmed.equalsIgnoreCase("to")
                    && !trimmed.matches("^\\d+%$")) {
                valid.add(trimmed);
            }
        }
        return String.join(", ", valid);
    }

    private static String[] splitTopLevelCommas(String input) {
        List<String> out = new ArrayList<>();
        int paren = 0;
        int bracket = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
            } else {
                if (c == '"' || c == '\'') quote = c;
                else if (c == '(') paren++;
                else if (c == ')') paren = Math.max(0, paren - 1);
                else if (c == '[') bracket++;
                else if (c == ']') bracket = Math.max(0, bracket - 1);
                else if (c == ',' && paren == 0 && bracket == 0) {
                    out.add(input.substring(start, i));
                    start = i + 1;
                }
            }
        }
        out.add(input.substring(start));
        return out.toArray(new String[0]);
    }

    private static String stripCssComments(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*/", i + 2);
                if (end < 0) break;
                i = end + 1;
            } else {
                sb.append(text.charAt(i));
            }
        }
        return sb.toString();
    }

    private static int skipQuoted(String s, int quoteStart) {
        char q = s.charAt(quoteStart);
        int i = quoteStart + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == q) return i + 1;
            i++;
        }
        return s.length();
    }

    // --- JS mapping ---

    private static MappingResult mapJsCursor(String js, int offset, int line1Based) {
        return mapJsCursor(js, offset, line1Based, 0);
    }

    private static MappingResult mapJsCursor(String js, int offset, int localLine1Based, int baseLineOffset) {
        int absLine = baseLineOffset + localLine1Based;
        String currentLine = extractLineAtOffset(js, offset);

        Matcher mId = JS_GET_BY_ID.matcher(currentLine);
        if (mId.find()) {
            String sel = "#" + escapeCssIdent(mId.group(1));
            return new MappingResult(true, false, sel, sel, SourceKind.JS, absLine);
        }

        Matcher mQs = JS_QUERY_SELECTOR.matcher(currentLine);
        if (mQs.find()) {
            String rawSel = mQs.group(2).trim();
            if (!rawSel.isEmpty() && !rawSel.contains("${")) {
                boolean multi = currentLine.contains("querySelectorAll");
                return new MappingResult(true, multi, rawSel, rawSel, SourceKind.JS, absLine);
            }
        }

        Matcher mCls = JS_GET_BY_CLASS.matcher(currentLine);
        if (mCls.find()) {
            String[] cls = mCls.group(1).trim().split("\\s+");
            StringBuilder sel = new StringBuilder();
            for (String c : cls) {
                if (!c.isEmpty()) sel.append('.').append(escapeCssIdent(c));
            }
            if (sel.length() > 0) {
                return new MappingResult(true, true, sel.toString(), sel.toString(), SourceKind.JS, absLine);
            }
        }

        // Honest non-visual fallback: identify enclosing JS function name if present
        String funcName = findEnclosingJsFunctionName(js, offset);
        String label = funcName.isEmpty() ? "" : funcName + "()";
        return new MappingResult(false, false, "", label, SourceKind.JS, absLine);
    }

    private static String extractLineAtOffset(String text, int offset) {
        int clamped = Math.max(0, Math.min(text.length(), offset));
        int start = text.lastIndexOf('\n', Math.max(0, clamped - 1));
        start = start < 0 ? 0 : start + 1;
        int end = text.indexOf('\n', clamped);
        if (end < 0) end = text.length();
        return text.substring(start, end);
    }

    private static String findEnclosingJsFunctionName(String js, int offset) {
        int scanStart = Math.max(0, offset - 2000);
        String window = js.substring(scanStart, Math.min(js.length(), offset));
        Matcher m = JS_FUNC_HEADER.matcher(window);
        String last = "";
        while (m.find()) {
            for (int g = 1; g <= 3; g++) {
                String cand = m.group(g);
                if (cand != null && !cand.isEmpty()
                        && !"if".equals(cand) && !"for".equals(cand)
                        && !"while".equals(cand) && !"switch".equals(cand) && !"catch".equals(cand)) {
                    last = cand;
                    break;
                }
            }
        }
        return last;
    }

    public static int lineColumnToOffset(String text, int line1Based, int column0Based) {
        int targetLine = Math.max(1, line1Based);
        int curLine = 1;
        int i = 0;
        while (i < text.length() && curLine < targetLine) {
            if (text.charAt(i) == '\n') curLine++;
            i++;
        }
        return Math.min(text.length(), i + Math.max(0, column0Based));
    }

    private static int offsetToLine1Based(String text, int offset) {
        int limit = Math.max(0, Math.min(text.length(), offset));
        int line = 1;
        for (int i = 0; i < limit; i++) {
            if (text.charAt(i) == '\n') line++;
        }
        return line;
    }
}
