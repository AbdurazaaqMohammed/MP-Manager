package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.File;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import io.github.abdurazaaqmohammed.domain.network.FileHttpServerRules;

/**
 * Directory listing renderer extracted verbatim from
 * feature/httpserv/FileHttpServer.java:597-659, :661-665, :767-794
 * (formatSize via domain/network/FileHttpServerRules per SC.md row 12).
 */
public final class HttpListingPage {

    private HttpListingPage() {}

    /**
     * Parsed from feature/httpserv/FileHttpServer.java:597-659. The origin
     * snapshot of staged uploads is passed in; the caller owns the lock.
     */
    public static String render(File directory, Set<File> stagedSnapshot, String displayPath,
                                String pin, boolean writable, int maxEntries) {
        File[] rawEntries = directory.listFiles();
        List<File> entries = rawEntries == null
                ? new ArrayList<>() : new ArrayList<>(Arrays.asList(rawEntries));
        entries.removeIf(entry -> stagedSnapshot.contains(entry.getAbsoluteFile()));
        entries.sort(Comparator
                .comparing((File file) -> !file.isDirectory())
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        boolean truncated = entries.size() > maxEntries;
        if (truncated) entries = entries.subList(0, maxEntries);

        String pinValue = escapeAttribute(pin);
        StringBuilder page = new StringBuilder(4096);
        page.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>").append(escape("Index of " + displayPath)).append("</title>")
                .append(HttpPages.PAGE_STYLE).append("</head><body><main>")
                .append("<h1>MP Manager HTTP File Server</h1>")
                .append("<p class=\"path\">").append(escape(displayPath)).append("</p>")
                .append("<p class=\"hint\">")
                .append(writable
                        ? "Writable access: clients with this PIN can upload, replace and delete files, "
                                + "and create folders. Tap a file to download it."
                        : "Read-only access. Tap a file to download it.")
                .append("</p>");

        if (!"/".equals(displayPath)) {
            String parent = parentPath(displayPath);
            page.append("<p class=\"parent\"><a href=\"/b?p=")
                    .append(encodeQuery(parent)).append("&amp;pin=").append(pinValue)
                    .append("\">.. up</a></p>");
        }

        page.append("<table><thead><tr><th>Name</th><th>Size</th></tr></thead><tbody>");
        for (File entry : entries) {
            String name = entry.getName();
            String childPath = displayPath.equals("/") ? "/" + name : displayPath + "/" + name;
            if (entry.isDirectory()) {
                page.append("<tr class=\"dir\"><td><a href=\"/b?p=")
                        .append(encodeQuery(childPath)).append("&amp;pin=").append(pinValue)
                        .append("\">").append(escape(name)).append("/</a></td>")
                        .append("<td class=\"size\">-</td></tr>");
            } else {
                page.append("<tr><td><a href=\"/f?p=")
                        .append(encodeQuery(childPath)).append("&amp;pin=").append(pinValue)
                        .append("\">").append(escape(name)).append("</a></td>")
                        .append("<td class=\"size\">")
                        .append(FileHttpServerRules.defaultInstance.formatSize(entry.length()))
                        .append("</td></tr>");
            }
        }
        page.append("</tbody></table>");
        if (truncated) {
            page.append("<p class=\"hint\">Showing the first ").append(maxEntries)
                    .append(" entries.</p>");
        }
        int count = entries.size();
        page.append("<p class=\"hint\">").append(count).append(count == 1 ? " entry" : " entries")
                .append("</p>");
        page.append("</main></body></html>");
        return page.toString();
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:661-665. */
    private static String parentPath(String displayPath) {
        int slash = displayPath.lastIndexOf('/');
        if (slash <= 0) return "/";
        return displayPath.substring(0, slash);
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:767-781. */
    public static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    /** Escapes a value for use inside a double-quoted HTML attribute. */
    private static String escapeAttribute(String text) {
        return escape(text).replace("\r", "").replace("\n", "");
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:788-794. */
    public static String encodeQuery(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }
}