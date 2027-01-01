package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure search query parsing rules extracted from SearchFragment.java.
 * Original line numbers refer to app/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/SearchFragment.java.
 */
public final class SearchQueryParseRules {

    public static final SearchQueryParseRules defaultInstance = new SearchQueryParseRules();

    /** Original SearchFragment.java line 2546. */
    private static final String NON_POOL_CONTEXT_CHARS = "(){}<>-,. \t\r\n\"'|:\\#";

    private SearchQueryParseRules() {
    }

    /**
     * Trim the query and strip a leading "0x" prefix for hex parsing.
     * Original lines 1665-1667.
     */
    public String stripHexPrefix(String query) {
        String q = query.trim();
        if (q.startsWith("0x")) q = q.substring(2);
        return q;
    }

    /**
     * Build the highlight form of a hex query: "0x" plus lowercase text.
     * Original line 1669.
     */
    public String normalizeHexHighlight(String q) {
        return "0x" + q.toLowerCase();
    }

    /**
     * Decide whether a query can still match a file header.
     * Original lines 1702-1704.
     */
    public boolean queryCouldMatchHeader(String query) {
        String lowerQuery = query.toLowerCase(java.util.Locale.ROOT);
        return !query.isEmpty()
                && (lowerQuery.startsWith("#") || lowerQuery.contains("classes") || lowerQuery.contains("dex"));
    }

    /**
     * Split the saved exclude list into trimmed, non-empty tokens.
     * Original lines 1685-1688.
     */
    public String[] splitExcludeList(String savedExcludes) {
        java.util.List<String> result = new java.util.ArrayList<>();
        for (String s : savedExcludes.split("\n")) {
            String t = s.trim();
            if (!t.isEmpty()) result.add(t);
        }
        return result.toArray(new String[0]);
    }

    /**
     * A query with a separator, comma, or open brace is a common smali word.
     * Original lines 2530 and 2534-2535.
     */
    public boolean hasCommonWordShape(String query) {
        if (query.contains(" ") || query.contains(",") || query.contains("{")) return true;
        char first = query.charAt(0);
        return !Character.isLetter(first) && first != 'L';
    }

    /**
     * True when the query carries a character the dex string pool never holds.
     * Original lines 2548-2553.
     */
    public static boolean containsNonPoolContextChar(String query) {
        final int n = query.length();
        for (int i = 0; i < n; i++)
            if (NON_POOL_CONTEXT_CHARS.indexOf(query.charAt(i)) >= 0) return true;
        return false;
    }

    /**
     * Flatten line breaks into spaces for display text.
     * Original lines 2779 and 2790.
     */
    public String flattenLineBreaks(String text) {
        return text.replace("\n", " ").replace("\r", " ");
    }
}
