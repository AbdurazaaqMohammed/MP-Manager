package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;

/**
 * Pure-Java typed scanner for plain-text XML (including decoded binary XML),
 * shared value matching, and resource ID query parsing.
 */
public final class PlainXmlSearchScanner {

    static final int SNIPPET_LEN = 140;

    private static final Pattern PLAIN_ATTR_VALUE_PATTERN = Pattern.compile("\"([^\"]*)\"");
    private static final Pattern PLAIN_ELEMENT_TEXT_PATTERN = Pattern.compile(">([^<]+)<");
    private static final Pattern PLAIN_RES_ID_PATTERN =
            Pattern.compile("(?:[@?][a-zA-Z0-9_./:+?-]+|0[xX][0-9a-fA-F]{8})");
    private static final Pattern PLAIN_COLOR_PATTERN = Pattern.compile("#[0-9a-fA-F]{3,8}\\b");
    private static final Pattern PLAIN_INTEGER_PATTERN = Pattern.compile("-?\\d+|0[xX][0-9a-fA-F]+");
    private static final Pattern HEX_RES_ID_QUERY = Pattern.compile("^(?:[@?]?0[xX]|[@?])?([0-9a-fA-F]{8})$");

    private PlainXmlSearchScanner() {
    }

    /** Returns true when bytes start with the Android binary AXML magic header. */
    public static boolean isBinaryXml(byte[] bytes) {
        return bytes != null && bytes.length >= 4
                && bytes[0] == 0x03 && bytes[1] == 0x00 && bytes[2] == 0x08 && bytes[3] == 0x00;
    }

    /** Scans plain-text XML (including decoded binary XML) according to {@code options}. */
    public static void searchPlainXml(
            String text,
            File file,
            String displayName,
            String normQuery,
            XmlSearchOptions options,
            Pattern pattern,
            List<ContentHit> hits,
            int maxHits) {
        if (text == null || hits.size() >= maxHits) return;
        XmlSearchOptions opts = options != null ? options : XmlSearchOptions.defaults(true, false, false);
        String[] lines = text.split("\r?\n");
        Integer exactResId = (opts.type == XmlSearchType.RESOURCE_ID && pattern == null)
                ? parseOptionalResourceId(normQuery)
                : null;
        String exactHexLower = exactResId != null
                ? String.format(Locale.ROOT, "%08x", exactResId)
                : null;

        for (int i = 0; i < lines.length && hits.size() < maxHits; i++) {
            String line = lines[i];
            boolean matched = false;
            switch (opts.type) {
                case XML -> matched = matchesValue(line, normQuery, opts.matchCase, pattern);
                case STRING -> matched = matchPlainStringTokens(line, normQuery, opts.matchCase, pattern);
                case RESOURCE_ID -> {
                    Matcher m = PLAIN_RES_ID_PATTERN.matcher(line);
                    while (m.find()) {
                        String token = m.group();
                        if (matchesValue(token, normQuery, opts.matchCase, pattern)
                                || (exactHexLower != null && token.toLowerCase(Locale.ROOT).endsWith(exactHexLower))) {
                            matched = true;
                            break;
                        }
                    }
                }
                case COLOR -> {
                    Matcher m = PLAIN_COLOR_PATTERN.matcher(line);
                    while (m.find()) {
                        if (matchesValue(m.group(), normQuery, opts.matchCase, pattern)) {
                            matched = true;
                            break;
                        }
                    }
                }
                case INTEGER -> matched = matchPlainIntegerTokens(line, normQuery, opts.matchCase, pattern);
            }
            if (matched) {
                addHit(hits, file, i + 1, line.trim(), displayName);
            }
        }
    }

    private static boolean matchPlainStringTokens(String line, String normQuery, boolean matchCase, Pattern pattern) {
        Matcher attrMatcher = PLAIN_ATTR_VALUE_PATTERN.matcher(line);
        while (attrMatcher.find()) {
            String val = attrMatcher.group(1);
            if (val != null && !val.isEmpty() && !isNonStringPlainToken(val)
                    && matchesValue(val, normQuery, matchCase, pattern)) {
                return true;
            }
        }
        Matcher textMatcher = PLAIN_ELEMENT_TEXT_PATTERN.matcher(line);
        while (textMatcher.find()) {
            String val = textMatcher.group(1).trim();
            if (!val.isEmpty() && !isNonStringPlainToken(val)
                    && matchesValue(val, normQuery, matchCase, pattern)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNonStringPlainToken(String val) {
        String trimmed = val.trim();
        if (trimmed.isEmpty()) return true;
        if (trimmed.startsWith("@") || trimmed.startsWith("?")) return true;
        if (PLAIN_COLOR_PATTERN.matcher(trimmed).matches()) return true;
        return PLAIN_INTEGER_PATTERN.matcher(trimmed).matches();
    }

    private static boolean matchPlainIntegerTokens(String line, String normQuery, boolean matchCase, Pattern pattern) {
        Matcher attrMatcher = PLAIN_ATTR_VALUE_PATTERN.matcher(line);
        while (attrMatcher.find()) {
            String val = attrMatcher.group(1);
            if (val != null && PLAIN_INTEGER_PATTERN.matcher(val.trim()).matches()
                    && matchesValue(val.trim(), normQuery, matchCase, pattern)) {
                return true;
            }
        }
        Matcher textMatcher = PLAIN_ELEMENT_TEXT_PATTERN.matcher(line);
        while (textMatcher.find()) {
            String val = textMatcher.group(1).trim();
            if (PLAIN_INTEGER_PATTERN.matcher(val).matches()
                    && matchesValue(val, normQuery, matchCase, pattern)) {
                return true;
            }
        }
        return false;
    }

    static Integer parseOptionalResourceId(String query) {
        if (query == null) return null;
        Matcher m = HEX_RES_ID_QUERY.matcher(query.trim());
        if (!m.matches()) return null;
        try {
            return (int) Long.parseLong(m.group(1), 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static boolean matchesValue(String candidate, String normQuery, boolean matchCase, Pattern pattern) {
        if (candidate == null) return false;
        if (pattern != null) return pattern.matcher(candidate).find();
        if (normQuery == null || normQuery.isEmpty()) return false;
        return matchCase ? candidate.contains(normQuery)
                : candidate.toLowerCase(Locale.ROOT).contains(normQuery);
    }

    static void addHit(List<ContentHit> hits, File file, int lineNo, String snippet, String displayName) {
        String clean = snippet == null ? "" : snippet;
        if (clean.length() > SNIPPET_LEN) {
            clean = clean.substring(0, SNIPPET_LEN) + "\u2026";
        }
        hits.add(new ContentHit(file, lineNo, clean, displayName));
    }
}
