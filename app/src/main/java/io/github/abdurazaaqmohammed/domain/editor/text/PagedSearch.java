package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Scans every page of a {@link PagedTextFile} for a literal query, so the paged
 * editor can offer file-wide search without loading the whole document.
 *
 * <p>Matches are reported with their page, start/end line and column inside
 * that page (0-based, ready for the Sora editor selection API) plus a short
 * single-line snippet for a result list. The scan is case-sensitive or
 * case-insensitive ({@link String#regionMatches}); it never lowercases the page
 * text, so reported offsets always map back to the original characters.</p>
 *
 * <p>A match that straddles a page boundary is not reported: pages are split
 * after line breaks, and only an overlong single line can be cut mid-line.
 * Results are capped by {@code maxResults} to keep the result list bounded.</p>
 */
public final class PagedSearch {

    public static final int DEFAULT_MAX_RESULTS = 200;
    private static final int SNIPPET_BEFORE = 30;
    private static final int SNIPPET_AFTER = 60;

    /** One hit inside one page. All line/column values are 0-based. */
    public static final class Match {
        public final int page;
        public final int startLine;
        public final int startColumn;
        public final int endLine;
        public final int endColumn;
        public final String snippet;

        private Match(int page, int startLine, int startColumn, int endLine,
                      int endColumn, String snippet) {
            this.page = page;
            this.startLine = startLine;
            this.startColumn = startColumn;
            this.endLine = endLine;
            this.endColumn = endColumn;
            this.snippet = snippet;
        }
    }

    private PagedSearch() {
    }

    /**
     * Finds literal occurrences of {@code query}, in page order, up to
     * {@code maxResults} hits across the whole file.
     *
     * @throws IllegalArgumentException when the query is empty or the cap is
     *                                  below one
     */
    public static List<Match> findAll(PagedTextFile paged, String query,
                                      boolean matchCase, int maxResults)
            throws IOException {
        return findAll(paged, query, matchCase, maxResults, -1, null);
    }

    /**
     * Searches an immutable editor snapshot in place of one session page.
     * A null {@code overrideText} searches the stored page; an empty string
     * replaces it with an empty page for this scan. Neither page files nor
     * session metadata are changed, so cancelling search preserves Reload's
     * discard baseline and the editor's dirty state.
     */
    public static List<Match> findAll(PagedTextFile paged, String query,
                                      boolean matchCase, int maxResults,
                                      int overridePage, String overrideText)
            throws IOException {
        return findAll(paged, query, matchCase, maxResults, overridePage, overrideText, null, null);
    }

    public static List<Match> findAll(PagedTextFile paged, String query,
                                      boolean matchCase, int maxResults,
                                      int overridePage, String overrideText,
                                      TransferControl control,
                                      java.util.function.BiConsumer<Integer, Integer> onPage)
            throws IOException {
        if (query == null || query.isEmpty()) {
            throw new IllegalArgumentException("query is empty");
        }
        if (maxResults < 1) {
            throw new IllegalArgumentException("maxResults < 1: " + maxResults);
        }
        if (overrideText != null && (overridePage < 0 || overridePage >= paged.pageCount())) {
            throw new IllegalArgumentException("override page " + overridePage);
        }
        List<Match> matches = new ArrayList<>();
        int totalPages = paged.pageCount();
        for (int page = 0; page < totalPages && matches.size() < maxResults; page++) {
            if (control != null) control.checkpoint();
            String text = page == overridePage && overrideText != null
                    ? overrideText : paged.readPage(page);
            collect(text, page, query, matchCase, maxResults, matches);
            if (onPage != null) onPage.accept(page + 1, totalPages);
        }
        return matches;
    }

    private static void collect(String text, int page, String query, boolean matchCase,
                                int maxResults, List<Match> out) {
        final int queryLength = query.length();
        int line = 0;
        int lineStart = 0;
        int scanned = 0;
        for (int index = 0;
             index + queryLength <= text.length() && out.size() < maxResults;
             index++) {
            for (; scanned < index; scanned++) {
                if (text.charAt(scanned) == '\n') {
                    line++;
                    lineStart = scanned + 1;
                }
            }
            if (!text.regionMatches(!matchCase, index, query, 0, queryLength)) continue;
            int endLine = line;
            int endColumn = index - lineStart;
            for (int offset = 0; offset < queryLength; offset++) {
                char c = text.charAt(index + offset);
                if (c == '\n') {
                    endLine++;
                    endColumn = 0;
                } else {
                    endColumn++;
                }
            }
            out.add(new Match(page, line, index - lineStart, endLine, endColumn,
                    snippet(text, lineStart, index, queryLength)));
            index += queryLength - 1;
        }
    }

    private static String snippet(String text, int lineStart, int matchStart, int matchLength) {
        int lineEnd = text.indexOf('\n', matchStart);
        if (lineEnd < 0) lineEnd = text.length();
        int start = Math.max(lineStart, matchStart - SNIPPET_BEFORE);
        int end = Math.min(lineEnd, matchStart + matchLength + SNIPPET_AFTER);
        StringBuilder snippet = new StringBuilder(end - start + 4);
        if (start > lineStart) snippet.append('…');
        snippet.append(text, start, end);
        if (end < lineEnd) snippet.append('…');
        return snippet.toString().replace('\r', ' ').replace('\t', ' ').trim();
    }
}
