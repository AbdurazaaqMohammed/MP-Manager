package io.github.abdurazaaqmohammed.feature.translation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates Android/Java format placeholders ({@code %s}, {@code %1$d}, etc.) in
 * translations, detects full-width Chinese/CJK punctuation or accidental whitespace
 * inside placeholders, and computes safe auto-fixes.
 */
public final class TranslationPlaceholderChecker {

    public enum IssueKind {
        FULL_WIDTH_SYMBOL,
        BROKEN_WHITESPACE,
        PLACEHOLDER_MISMATCH,
        UNESCAPED_PERCENT
    }

    public static final class Issue {
        public final String original;
        public final String translation;
        public final Set<IssueKind> kinds;
        public final String suggestedFix;
        public final boolean autoFixable;

        Issue(String original, String translation, Set<IssueKind> kinds,
                String suggestedFix, boolean autoFixable) {
            this.original = original;
            this.translation = translation;
            this.kinds = Collections.unmodifiableSet(kinds);
            this.suggestedFix = suggestedFix;
            this.autoFixable = autoFixable;
        }
    }

    public static final class CheckReport {
        public final List<Issue> issues;

        CheckReport(List<Issue> issues) {
            this.issues = Collections.unmodifiableList(issues);
        }

        public boolean isEmpty() {
            return issues.isEmpty();
        }

        public int autoFixableCount() {
            int count = 0;
            for (Issue issue : issues) {
                if (issue.autoFixable && issue.suggestedFix != null) count++;
            }
            return count;
        }

        public Set<String> errorOriginals() {
            Set<String> out = new LinkedHashSet<>();
            for (Issue issue : issues) {
                out.add(issue.original);
            }
            return out;
        }

        public Map<String, String> autoFixes() {
            Map<String, String> fixes = new LinkedHashMap<>();
            for (Issue issue : issues) {
                if (issue.autoFixable && issue.suggestedFix != null) {
                    fixes.put(issue.original, issue.suggestedFix);
                }
            }
            return fixes;
        }
    }

    private static final class ScanResult {
        final Map<String, Integer> counts = new LinkedHashMap<>();
        boolean hasStrayPercent;
    }

    // Valid printf format specifier anchored at '%'
    private static final Pattern FORMAT_SPECIFIER_AT_POS = Pattern.compile(
            "^%(?:(\\d+)\\$)?([-#+ 0,(<]*)(\\d*)(?:\\.(\\d+))?(?:([tT][a-zA-Z])|([bBhHsScCdoxXeEfgGaAn]))");

    // Candidate placeholder span including full-width CJK punctuation or accidental whitespace
    private static final Pattern BROKEN_PLACEHOLDER_CANDIDATE = Pattern.compile(
            "[%\uFF05](?:\\s*[0-9\uFF10-\uFF19]+\\s*[$\\uFF04\\uFFE5])?\\s*[-#+0,(<\\uFF0E.]*[0-9\uFF10-\uFF19\\uFF0E.]*\\s*[tT\uFF54\uFF34]?[a-zA-Z\uFF21-\uFF3A\uFF41-\uFF5A]");

    private static final Pattern FULL_WIDTH_ESCAPED_PERCENT = Pattern.compile("\uFF05[%\uFF05]");

    private TranslationPlaceholderChecker() {
    }

    /** Extracts canonical format placeholder counts (handling %% escapes cleanly). */
    public static Map<String, Integer> countPlaceholders(String text) {
        return scanPlaceholders(text).counts;
    }

    private static ScanResult scanPlaceholders(String text) {
        ScanResult result = new ScanResult();
        if (text == null || text.indexOf('%') < 0) return result;
        int len = text.length();
        for (int i = 0; i < len; ) {
            if (text.charAt(i) != '%') {
                i++;
                continue;
            }
            if (i + 1 < len && text.charAt(i + 1) == '%') {
                i += 2;
                continue;
            }
            Matcher m = FORMAT_SPECIFIER_AT_POS.matcher(text.substring(i));
            if (m.find()) {
                String token = m.group().toLowerCase(Locale.ROOT);
                result.counts.put(token, result.counts.getOrDefault(token, 0) + 1);
                i += m.end();
            } else {
                result.hasStrayPercent = true;
                i++;
            }
        }
        return result;
    }

    /** Returns true when a placeholder-like sequence uses full-width characters such as ％, ＄, ￥, ０-９, or ａ-ｚ. */
    public static boolean hasFullWidthPlaceholder(String text) {
        if (text == null || text.isEmpty()) return false;
        if (FULL_WIDTH_ESCAPED_PERCENT.matcher(text).find()) return true;
        Matcher m = BROKEN_PLACEHOLDER_CANDIDATE.matcher(text);
        while (m.find()) {
            String span = m.group();
            for (int i = 0; i < span.length(); i++) {
                char c = span.charAt(i);
                if (c == '\uFF05' || c == '\uFF04' || c == '\uFFE5'
                        || (c >= '\uFF10' && c <= '\uFF19')
                        || (c >= '\uFF21' && c <= '\uFF3A')
                        || (c >= '\uFF41' && c <= '\uFF5A')
                        || c == '\uFF0E') {
                    return true;
                }
            }
        }
        return false;
    }

    /** Returns true when the translation contains internal spaces inside a placeholder while the original uses placeholders. */
    public static boolean hasBrokenWhitespacePlaceholder(String original, String translation) {
        if (translation == null) return false;
        ScanResult origScan = scanPlaceholders(original);
        if (origScan.counts.isEmpty()) return false;
        Matcher m = BROKEN_PLACEHOLDER_CANDIDATE.matcher(translation);
        while (m.find()) {
            String span = m.group();
            if (origScan.counts.containsKey(span.toLowerCase(Locale.ROOT))) {
                continue;
            }
            for (int i = 0; i < span.length(); i++) {
                if (Character.isWhitespace(span.charAt(i))) {
                    // Distinguish real "% s" or "%1$ d" from valid "% d" flag
                    String compact = stripWhitespaceAndFullWidth(span);
                    if (FORMAT_SPECIFIER_AT_POS.matcher(compact).matches()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Inspects one original/translation pair and returns null if valid. */
    public static Issue inspect(String original, String translation) {
        if (original == null || translation == null) return null;
        ScanResult origScan = scanPlaceholders(original);
        ScanResult transScan = scanPlaceholders(translation);

        EnumSet<IssueKind> kinds = EnumSet.noneOf(IssueKind.class);
        if (hasFullWidthPlaceholder(translation)
                && (!origScan.counts.isEmpty() || original.contains("%%"))) {
            kinds.add(IssueKind.FULL_WIDTH_SYMBOL);
        }
        if (hasBrokenWhitespacePlaceholder(original, translation)) {
            kinds.add(IssueKind.BROKEN_WHITESPACE);
        }
        if (!origScan.counts.isEmpty() && transScan.hasStrayPercent) {
            kinds.add(IssueKind.UNESCAPED_PERCENT);
        }
        if ((!origScan.counts.isEmpty() || !transScan.counts.isEmpty())
                && !origScan.counts.equals(transScan.counts)) {
            kinds.add(IssueKind.PLACEHOLDER_MISMATCH);
        }
        if (kinds.isEmpty()) return null;

        String suggested = tryAutoFix(original, translation);
        boolean autoFixable = false;
        if (suggested != null && !suggested.equals(translation)) {
            ScanResult fixedOrig = origScan;
            ScanResult fixedTrans = scanPlaceholders(suggested);
            boolean stillBroken = hasFullWidthPlaceholder(suggested)
                    || hasBrokenWhitespacePlaceholder(original, suggested)
                    || (!fixedOrig.counts.isEmpty() && fixedTrans.hasStrayPercent)
                    || !fixedOrig.counts.equals(fixedTrans.counts);
            autoFixable = !stillBroken;
            if (!autoFixable) suggested = null;
        } else {
            suggested = null;
        }
        return new Issue(original, translation, kinds, suggested, autoFixable);
    }

    /** Attempts to repair full-width placeholder punctuation/digits/spaces without altering ordinary text. */
    public static String tryAutoFix(String original, String translation) {
        if (translation == null || translation.isEmpty()) return null;
        ScanResult origScan = scanPlaceholders(original);

        String updated = FULL_WIDTH_ESCAPED_PERCENT.matcher(translation).replaceAll("%%");
        Matcher m = BROKEN_PLACEHOLDER_CANDIDATE.matcher(updated);
        StringBuffer sb = new StringBuffer();
        boolean changed = !updated.equals(translation);
        while (m.find()) {
            String span = m.group();
            String normalized = stripWhitespaceAndFullWidth(span);
            if (!FORMAT_SPECIFIER_AT_POS.matcher(normalized).matches()) {
                String lowerToken = normalized.toLowerCase(Locale.ROOT);
                if (origScan.counts.containsKey(lowerToken)
                        && FORMAT_SPECIFIER_AT_POS.matcher(lowerToken).matches()) {
                    normalized = lowerToken;
                }
            }
            if (!normalized.equals(span) && FORMAT_SPECIFIER_AT_POS.matcher(normalized).matches()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(normalized));
                changed = true;
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(span));
            }
        }
        m.appendTail(sb);
        return changed ? sb.toString() : null;
    }

    private static String stripWhitespaceAndFullWidth(String span) {
        StringBuilder out = new StringBuilder(span.length());
        for (int i = 0; i < span.length(); i++) {
            char c = span.charAt(i);
            if (Character.isWhitespace(c)) continue;
            if (c == '\uFF05') {
                out.append('%');
            } else if (c == '\uFF04' || c == '\uFFE5') {
                out.append('$');
            } else if (c == '\uFF0E') {
                out.append('.');
            } else if (c >= '\uFF10' && c <= '\uFF19') {
                out.append((char) ('0' + (c - '\uFF10')));
            } else if (c >= '\uFF21' && c <= '\uFF3A') {
                out.append((char) ('A' + (c - '\uFF21')));
            } else if (c >= '\uFF41' && c <= '\uFF5A') {
                out.append((char) ('a' + (c - '\uFF41')));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Checks every entry present in {@code translations} against its original string. */
    public static CheckReport checkAll(Collection<String> originals, Map<String, String> translations) {
        List<Issue> issues = new ArrayList<>();
        if (originals == null || translations == null || translations.isEmpty()) {
            return new CheckReport(issues);
        }
        for (String original : originals) {
            if (original == null) continue;
            String tr = translations.get(original);
            if (tr == null) continue;
            Issue issue = inspect(original, tr);
            if (issue != null) {
                issues.add(issue);
            }
        }
        return new CheckReport(issues);
    }
}
