package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.editor.text.CodePreviewMapperRules;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.MappingResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.SourceKind;

import static io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.offsetToLine1Based;

/**
 * CSS cursor mapping for the live preview: rule parsing and dynamic pseudo-class stripping.
 *
 * <p>Origin: feature/webpreview/livecoding/CodePreviewMapper.java:100,511-669.
 */
public final class CssCursorMapper {

    /** Origin: CodePreviewMapper.java:100. */
    private static final Pattern PSEUDO_DYNAMIC_STRIP = Pattern.compile("::(?:before|after|placeholder|selection|first-line|first-letter|marker|backdrop)|:(?:hover|focus|focus-visible|focus-within|active|visited|link|target)(?![A-Za-z0-9_-])", Pattern.CASE_INSENSITIVE);

    private CssCursorMapper() {}

    // --- CSS mapping ---

    /** Origin: CodePreviewMapper.java:513-523. */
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

    /** Origin: CodePreviewMapper.java:525-541. */
    static MappingResult mapCssCursor(String css, int offset, int line1Based) {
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

    /** Origin: CodePreviewMapper.java:543-608. */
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

    /** Origin: CodePreviewMapper.java:610-624. */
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

    /** Origin: CodePreviewMapper.java:626-651. */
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

    /** Origin: CodePreviewMapper.java:653-665. */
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

    /** Origin: CodePreviewMapper.java:667-669. */
    private static int skipQuoted(String s, int quoteStart) {
        return CodePreviewMapperRules.defaultInstance.skipQuoted(s, quoteStart);
    }
}
