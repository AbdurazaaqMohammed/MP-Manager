package io.github.abdurazaaqmohammed.domain.network.http;

import java.util.Locale;

/**
 * Range header rules extracted verbatim from
 * feature/httpserv/FileHttpServer.java:565-595.
 */
public final class HttpRangeRules {

    private HttpRangeRules() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:565-595. */
    public static long[] parseRange(String header, long size) {
        String value = header.trim();
        if (!value.toLowerCase(Locale.ROOT).startsWith("bytes=")) return null;
        value = value.substring(6).trim();
        if (value.contains(",")) return null;
        int dash = value.indexOf('-');
        if (dash < 0) return null;
        String first = value.substring(0, dash).trim();
        String second = value.substring(dash + 1).trim();
        if (size <= 0) return null;
        long start;
        long end;
        try {
            if (first.isEmpty()) {
                if (second.isEmpty()) return null;
                long suffix = Long.parseLong(second);
                if (suffix <= 0) return null;
                start = Math.max(0, size - suffix);
                end = size - 1;
            } else {
                start = Long.parseLong(first);
                if (start < 0 || start >= size) return null;
                end = second.isEmpty() ? size - 1 : Long.parseLong(second);
                if (end < start) return null;
                if (end >= size) end = size - 1;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return new long[]{start, end};
    }
}