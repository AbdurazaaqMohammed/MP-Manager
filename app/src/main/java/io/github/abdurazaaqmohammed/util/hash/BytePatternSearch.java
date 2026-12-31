package io.github.abdurazaaqmohammed.util.hash;

import java.util.function.BooleanSupplier;

/** Linear-time, bounded-buffer search of a virtual file, including reverse search. */
public final class BytePatternSearch {
    public interface Source { byte[] read(long start, long end); }
    private static final int BLOCK = 64 * 1024;
    private BytePatternSearch() {}

    /** Result of a bounded forward enumeration. */
    public static final class MatchResult {
        public final long[] starts;
        public final boolean truncated;
        public final boolean aborted;

        MatchResult(long[] starts, boolean truncated, boolean aborted) {
            this.starts = starts;
            this.truncated = truncated;
            this.aborted = aborted;
        }
    }

    public static long find(Source source, long size, byte[] pattern, long start,
                            boolean forward, BooleanSupplier cancelled) {
        return find(source, size, pattern, start, forward, cancelled, null);
    }

    /**
     * Enumerates forward matches from {@code start} up to {@code limit}.
     * The result reports when more matches exist beyond the limit.
     */
    public static MatchResult findAll(Source source, long size, byte[] pattern,
                                      long start, int limit, BooleanSupplier cancelled) {
        if (pattern == null || pattern.length == 0 || pattern.length > size || limit <= 0) {
            return new MatchResult(new long[0], false, false);
        }
        int[] prefix = new int[pattern.length];
        for (int i = 1, j = 0; i < pattern.length; i++) {
            while (j > 0 && pattern[i] != pattern[j]) j = prefix[j - 1];
            if (pattern[i] == pattern[j]) j++;
            prefix[i] = j;
        }
        int capacity = limit < Integer.MAX_VALUE ? limit + 1 : limit;
        long[] found = new long[Math.min(capacity, 1024)];
        int count = 0;
        boolean truncated = false;
        int matched = 0;
        long position = Math.max(0, start);
        while (position < size) {
            if (cancelled.getAsBoolean()) {
                return new MatchResult(java.util.Arrays.copyOf(found, 0), false, true);
            }
            long to = Math.min(size, position + BLOCK);
            byte[] bytes = source.read(position, to);
            if (bytes.length != to - position) {
                return new MatchResult(java.util.Arrays.copyOf(found, 0), false, true);
            }
            for (int n = 0; n < bytes.length; n++) {
                if ((n & 4095) == 0 && cancelled.getAsBoolean()) {
                    return new MatchResult(java.util.Arrays.copyOf(found, 0), false, true);
                }
                byte b = bytes[n];
                while (matched > 0 && b != pattern[matched]) matched = prefix[matched - 1];
                if (b == pattern[matched]) matched++;
                if (matched == pattern.length) {
                    long matchStart = position + n - pattern.length + 1L;
                    if (matchStart >= start) {
                        if (count == capacity) {
                            truncated = true;
                            break;
                        }
                        if (count == found.length) {
                            found = java.util.Arrays.copyOf(found,
                                    (int) Math.min((long) capacity, found.length * 2L));
                        }
                        found[count++] = matchStart;
                        if (count > limit) {
                            truncated = true;
                            count = limit;
                            break;
                        }
                    }
                    matched = prefix[matched - 1];
                }
            }
            if (truncated) break;
            position = to;
        }
        return new MatchResult(java.util.Arrays.copyOf(found, count), truncated, false);
    }

    public static long find(Source source, long size, byte[] pattern, long start,
                            boolean forward, BooleanSupplier cancelled,
                            java.util.function.LongConsumer onBytesScanned) {
        if (pattern.length == 0 || pattern.length > size) return -1;
        byte[] needle = pattern;
        if (!forward) {
            needle = new byte[pattern.length];
            for (int i = 0; i < pattern.length; i++) needle[i] = pattern[pattern.length - 1 - i];
        }
        int[] prefix = new int[needle.length];
        for (int i = 1, j = 0; i < needle.length; i++) {
            while (j > 0 && needle[i] != needle[j]) j = prefix[j - 1];
            if (needle[i] == needle[j]) j++;
            prefix[i] = j;
        }
        int matched = 0;
        long scanned = 0L;
        long position = forward ? Math.max(0, start) : Math.min(start, size - needle.length) + needle.length;
        while (forward ? position < size : position > 0) {
            if (cancelled.getAsBoolean()) return -1;
            long from = forward ? position : Math.max(0, position - BLOCK);
            long to = forward ? Math.min(size, position + BLOCK) : position;
            byte[] bytes = source.read(from, to);
            if (bytes.length != to - from) return -1;
            for (int n = 0; n < bytes.length; n++) {
                if ((n & 4095) == 0 && cancelled.getAsBoolean()) return -1;
                int i = forward ? n : bytes.length - 1 - n;
                while (matched > 0 && bytes[i] != needle[matched]) matched = prefix[matched - 1];
                if (bytes[i] == needle[matched]) matched++;
                if (matched == needle.length) return forward ? from + i - needle.length + 1 : from + i;
            }
            scanned += bytes.length;
            if (onBytesScanned != null) onBytesScanned.accept(scanned);
            position = forward ? to : from;
        }
        return -1;
    }
}
