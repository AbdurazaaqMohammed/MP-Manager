package io.github.abdurazaaqmohammed.domain.editor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Pure string-find-and-replace rules. No Android dependencies.
 */
public final class FindReplaceRules {

    public static final FindReplaceRules defaultInstance = new FindReplaceRules();

    private FindReplaceRules() {
        // singleton via static final field
    }

    /**
     * Returns true when {@code query} is null or has no non-whitespace characters.
     */
    public boolean isEmptyQuery(String query) {
        return query == null || query.trim().isEmpty();
    }

    /**
     * Validates the regex pattern. Returns true when the pattern compiles successfully.
     */
    public boolean isValidRegex(String regexPattern) {
        if (regexPattern == null) {
            return true;
        }
        try {
            Pattern.compile(regexPattern);
            return true;
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    /**
     * Counts how many times {@code query} appears in {@code text}.
     *
     * @param text the text to search
     * @param query the search string
     * @param regex true for regex mode, false for literal
     * @param ignoreCase false means match case; true means case-insensitive
     * @return the number of matches
     */
    public int countMatches(CharSequence text, String query, boolean regex, boolean ignoreCase) {
        if (text == null || query == null) {
            return 0;
        }
        if (isEmptyQuery(query)) {
            return 0;
        }
        if (regex) {
            if (!isValidRegex(query)) {
                return 0;
            }
        }
        int flags = Pattern.MULTILINE;
        if (ignoreCase) {
            flags |= Pattern.CASE_INSENSITIVE;
        }
        String pattern = regex ? query : Pattern.quote(query);
        Matcher matcher = Pattern.compile(pattern, flags).matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /**
     * Performs find-and-replace on {@code text}.
     *
     * @param text the original text
     * @param query the search string
     * @param replacement the replacement string
     * @param regex true for regex mode, false for literal
     * @param ignoreCase false means match case; true means case-insensitive
     * @return the resulting string after all replacements
     * @throws PatternSyntaxException when the regex pattern is invalid
     */
    public String performReplaceAll(CharSequence text, String query,
                                    String replacement, boolean regex, boolean ignoreCase)
            throws PatternSyntaxException {
        if (text == null) {
            return "";
        }
        if (isEmptyQuery(query)) {
            return text.toString();
        }
        if (!isValidRegex(query)) {
            throw new PatternSyntaxException("Invalid regex", query, -1);
        }
        int flags = Pattern.MULTILINE | (ignoreCase ? Pattern.CASE_INSENSITIVE : 0);
        String pattern = regex ? query : Pattern.quote(query);
        Matcher matcher = Pattern.compile(pattern, flags).matcher(text);
        String replacementSource = replacement == null ? "" : replacement;
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(sb, regex ? replacementSource
                    : Matcher.quoteReplacement(replacementSource));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
