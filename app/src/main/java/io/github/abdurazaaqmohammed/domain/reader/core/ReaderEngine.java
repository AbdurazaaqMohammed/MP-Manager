package io.github.abdurazaaqmohammed.domain.reader.core;

import android.graphics.Bitmap;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Common surface the unified reader activity drives for every format. */
public interface ReaderEngine extends AutoCloseable {

    final class TocEntry {
        public final String title;
        public final int unit;
        public final float fraction;

        public TocEntry(String title, int unit, float fraction) {
            this.title = title == null ? "" : title;
            this.unit = unit;
            this.fraction = fraction;
        }
    }

    final class SearchHit {
        public final int unit;
        public final float fraction;
        public final String context;

        public SearchHit(int unit, float fraction, String context) {
            this.unit = unit;
            this.fraction = fraction;
            this.context = context == null ? "" : context;
        }
    }

    ReaderFormat format();

    String title();

    int unitCount();

    default boolean isFixedPage() {
        return format().isFixedPage();
    }

    List<TocEntry> toc();

    /** Reflowable engines: generated chapter file inside the session directory. */
    File chapterFile(int unit) throws Exception;

    /** Plain text of one unit for search/TTS, or null when unavailable (PDF without pack). */
    String unitText(int unit);

    /** Fixed-page engines: render one page. targetWidthPx &lt;= 0 means page-natural width. */
    Bitmap renderPage(int unit, int targetWidthPx) throws Exception;

    /** Page size in points/pixels for aspect ratio, or null when unknown. */
    int[] pageAspect(int unit);

    /**
     * Search-match rectangles for one fixed page, in page points
     * ({x0, y0, x1, y1}, top-left origin). Empty unless the engine can
     * locate the active search query on the page (PDF + MuPDF pack).
     */
    default List<float[]> searchQuads(int unit) {
        return java.util.Collections.emptyList();
    }

    /** Optional PDF quote highlight rectangles; no-op for engines without overlay support. */
    default void setQuoteRects(java.util.Map<Integer, java.util.List<float[]>> rects) {
    }

    /** Optional outline injection for PDF text/outline pack; no-op by default. */
    default void setOutline(java.util.List<TocEntry> entries) {
    }

    /** Optional search quads injection for PDF overlay; no-op by default. */
    default void setSearchQuads(java.util.Map<Integer, java.util.List<float[]>> quads) {
    }

    /** Optional plain page texts injection for search/TTS; no-op by default. */
    default void setPageTexts(String[] texts) {
    }

    /** Session directory for reflowable engines (null when not applicable). */
    default File sessionDir() {
        return null;
    }

    /** Open EPUB book handle exposed through domain port (null when not an EPUB engine). */
    default io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort bookPort() {
        return null;
    }

    /** Whether PDF text layer is available for text search; false by default. */
    default boolean hasPageTexts() {
        return false;
    }

    /** Prepares a styled chapter file; reflowable default delegates to chapterFile(unit). */
    default File prepareChapter(int unit, String style) throws Exception {
        return chapterFile(unit);
    }

    /** Resolves an internal resource reference to a URL string. */
    default String resourceUrl(File file) throws Exception {
        return file.toURI().toString();
    }

    @Override
    void close();

    /** Default case-insensitive search over {@link #unitText(int)}. */
    default List<SearchHit> search(String query) {
        List<SearchHit> hits = new ArrayList<>();
        if (query == null || query.isEmpty()) return hits;
        String needle = query.toLowerCase(Locale.ROOT);
        int count = unitCount();
        for (int unit = 0; unit < count; unit++) {
            String text = unitText(unit);
            if (text == null || text.isEmpty()) continue;
            String haystack = text.toLowerCase(Locale.ROOT);
            int from = 0;
            int shown = 0;
            while (shown < 20) {
                int index = haystack.indexOf(needle, from);
                if (index < 0) break;
                int start = Math.max(0, index - 60);
                int end = Math.min(text.length(), index + needle.length() + 60);
                String context = text.substring(start, end).replaceAll("\\s+", " ").trim();
                float fraction = text.length() == 0 ? 0f : (float) index / text.length();
                hits.add(new SearchHit(unit, fraction, context));
                from = index + Math.max(1, query.length());
                shown++;
                if (hits.size() >= 200) return hits;
            }
        }
        return hits;
    }

    static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** Wrap body HTML with the style placeholder the activity replaces at serve time. */
    static String chapterHtml(String bodyHtml) {
        return "<html><head><meta charset=\"utf-8\"><!--READER_STYLE--></head><body>"
                + bodyHtml + "</body></html>";
    }

    static String textToHtmlParagraphs(String text) {
        StringBuilder out = new StringBuilder();
        if (text == null) return "";
        String[] paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        StringBuilder current = new StringBuilder();
        for (String line : paragraphs) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                if (current.length() > 0) {
                    out.append("<p>").append(escapeHtml(current.toString().trim())).append("</p>\n");
                    current.setLength(0);
                }
            } else {
                if (current.length() > 0) current.append(' ');
                current.append(trimmed);
            }
        }
        if (current.length() > 0) {
            out.append("<p>").append(escapeHtml(current.toString().trim())).append("</p>\n");
        }
        return out.toString();
    }

    /** Split long text into chapter-sized chunks at paragraph boundaries. */
    static List<String> splitText(String text, int maxChars) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            chunks.add("");
            return chunks;
        }
        String[] paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        StringBuilder current = new StringBuilder();
        for (String paragraph : paragraphs) {
            if (current.length() > 0 && current.length() + paragraph.length() > maxChars) {
                chunks.add(current.toString());
                current.setLength(0);
            }
            // Hard-split a single over-long paragraph.
            int offset = 0;
            while (paragraph.length() - offset > maxChars) {
                int cut = paragraph.lastIndexOf(' ', offset + maxChars);
                if (cut <= offset) cut = offset + maxChars;
                chunks.add(paragraph.substring(offset, cut));
                offset = cut;
                while (offset < paragraph.length() && paragraph.charAt(offset) == ' ') offset++;
            }
            if (current.length() > 0) current.append('\n');
            current.append(paragraph.substring(offset));
        }
        if (current.length() > 0 || chunks.isEmpty()) chunks.add(current.toString());
        return chunks;
    }

    /**
     * Split plain text into TTS-safe chunks capped at {@code maxChars}, preferring
     * sentence boundaries and then whitespace so Android's TTS length limit never
     * silently rejects long chapters.
     */
    static List<String> splitSpeechChunks(String text, int maxChars) {
        List<String> chunks = new ArrayList<>();
        if (text == null) return chunks;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return chunks;
        int limit = Math.max(1, maxChars);
        int len = trimmed.length();
        int start = 0;
        while (start < len) {
            while (start < len && Character.isWhitespace(trimmed.charAt(start))) start++;
            if (start >= len) break;
            if (len - start <= limit) {
                String tail = trimmed.substring(start).trim();
                if (!tail.isEmpty()) chunks.add(tail);
                break;
            }
            int end = start + limit;
            int minSentence = start + Math.max(1, limit / 2);
            int cut = -1;
            for (int i = end - 1; i >= minSentence; i--) {
                char c = trimmed.charAt(i);
                if (c == '\n') {
                    cut = i + 1;
                    break;
                }
                if ((c == '.' || c == '!' || c == '?' || c == '\u2026')
                        && (i + 1 >= len || Character.isWhitespace(trimmed.charAt(i + 1)))) {
                    cut = i + 1;
                    break;
                }
            }
            if (cut <= start) {
                for (int i = end; i > start; i--) {
                    if (Character.isWhitespace(trimmed.charAt(i - 1))) {
                        cut = i;
                        break;
                    }
                }
            }
            if (cut <= start) cut = end;
            String piece = trimmed.substring(start, cut).trim();
            if (!piece.isEmpty()) chunks.add(piece);
            start = cut;
        }
        return chunks;
    }

    /**
     * Removes characters a speech engine rejects: control characters, lone
     * surrogates and repeated whitespace. PDF text extraction can emit them.
     */
    static String sanitizeSpeechText(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < text.length()
                    && Character.isLowSurrogate(text.charAt(i + 1))) {
                out.append(c).append(text.charAt(++i));
            } else if (Character.isSurrogate(c) || Character.isISOControl(c)) {
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
