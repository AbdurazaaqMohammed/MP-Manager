package io.github.abdurazaaqmohammed.domain.reader.epub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Text rules shared by the book engines: tag stripping, chapter HTML
 * splitting and heading detection.
 * Moved verbatim from feature/reader/TextBookEngine.java:315-320,1671-1702.
 */
public final class BookTextRules {

    private BookTextRules() {}

    public static String stripTags(String html) {
        if (html == null) return "";
        return html.replaceAll("<[^>]+>", " ")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replaceAll("\\s+", " ").trim();
    }

    public static List<String> splitHtml(String html, int maxChars) {
        List<String> chunks = new ArrayList<>();
        int from = 0;
        while (from < html.length()) {
            if (html.length() - from <= maxChars) {
                chunks.add(html.substring(from));
                break;
            }
            int cut = html.lastIndexOf("</p>", from + maxChars);
            if (cut <= from) cut = html.lastIndexOf('<', from + maxChars);
            if (cut <= from) cut = from + maxChars;
            else cut += 4;
            chunks.add(html.substring(from, cut));
            from = cut;
        }
        if (chunks.isEmpty()) chunks.add(html);
        return chunks;
    }

    public static String headingOf(String html, int index) {
        if (html == null) return "Chapter " + (index + 1);
        String lower = html.toLowerCase(Locale.ROOT);
        int at = lower.indexOf("<h1");
        if (at < 0) at = lower.indexOf("<h2");
        if (at < 0) return "Chapter " + (index + 1);
        int end = html.indexOf('>', at);
        if (end < 0) return "Chapter " + (index + 1);
        int close = html.indexOf('<', end);
        if (close < 0) return "Chapter " + (index + 1);
        String title = stripTags(html.substring(end + 1, close));
        return title.isEmpty() ? "Chapter " + (index + 1) : title;
    }
}