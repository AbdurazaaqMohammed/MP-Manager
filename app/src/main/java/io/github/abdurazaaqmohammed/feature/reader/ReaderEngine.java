package io.github.abdurazaaqmohammed.feature.reader;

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

    /**
     * True when the engine can render each unit as a fixed page image via the
     * shared Office HTML rasterizer. Default false; the Office engine opts in.
     */
    default boolean supportsPageImages() {
        return false;
    }

    /**
     * Image-mode page count. Defaults to {@link #unitCount()}; the Office
     * engine returns its rasterized page count (may differ from units).
     */
    default int imagePageCount() {
        return unitCount();
    }

    /**
     * Aspect ratio (width / height) of one image-mode page, or 0 when the
     * page fills itself naturally. The Office engine reports sheet/slide
     * aspect ratios so the pager can size placeholder cells.
     */
    default float imagePageAspect(int page) {
        return 0f;
    }

    /**
     * Render one image-mode page off the UI thread. Implementations may
     * internally hop to the main thread for WebView work. Returns null when
     * the page cannot be rendered.
     */
    default Bitmap renderPageImage(int page, int targetWidthPx) throws Exception {
        return null;
    }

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

    static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
