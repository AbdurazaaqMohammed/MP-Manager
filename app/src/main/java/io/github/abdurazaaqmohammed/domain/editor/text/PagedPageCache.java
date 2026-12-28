package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small LRU cache of page text for the paged editor, so moving between
 * neighbouring pages does not re-read and re-decode the same page file.
 *
 * <p>Capacity is 3 by default: the page being viewed plus its two neighbours,
 * which is exactly what the prefetch step fills. Values are immutable
 * {@code String}s — the editor receives a fresh document built from the cached
 * text, so a cached entry is never aliased with the live editor buffer.</p>
 *
 * <p>Thread-safe: the activity reads from the UI thread and fills from its IO
 * executor. Synchronized methods are enough; contention is trivial.</p>
 */
public final class PagedPageCache {

    public static final int DEFAULT_CAPACITY = 3;

    private final int capacity;
    private final LinkedHashMap<Integer, String> entries;

    public PagedPageCache() {
        this(DEFAULT_CAPACITY);
    }

    public PagedPageCache(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity < 1: " + capacity);
        this.capacity = capacity;
        this.entries = new LinkedHashMap<>(capacity + 1, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest) {
                return size() > PagedPageCache.this.capacity;
            }
        };
    }

    public int capacity() {
        return capacity;
    }

    /** Returns the cached text, or null. Marks the entry as most recently used. */
    public synchronized String get(int page) {
        return entries.get(page);
    }

    /** Stores page text; null or empty text is still cached (an empty page is valid). */
    public synchronized void put(int page, String text) {
        if (page < 0) return;
        entries.put(page, text == null ? "" : text);
    }

    public synchronized boolean contains(int page) {
        return entries.containsKey(page);
    }

    public synchronized void remove(int page) {
        entries.remove(page);
    }

    public synchronized void clear() {
        entries.clear();
    }

    public synchronized int size() {
        return entries.size();
    }

    /**
     * Pages worth prefetching around {@code page}: previous then next, clamped
     * to {@code [0, pageCount)} and excluding already-cached entries.
     */
    public synchronized int[] missingNeighbours(int page, int pageCount) {
        int[] candidates = {page - 1, page + 1};
        int[] missing = new int[2];
        int count = 0;
        for (int candidate : candidates) {
            if (candidate < 0 || candidate >= pageCount) continue;
            if (entries.containsKey(candidate)) continue;
            missing[count++] = candidate;
        }
        if (count == 0) return new int[0];
        int[] result = new int[count];
        System.arraycopy(missing, 0, result, 0, count);
        return result;
    }
}
