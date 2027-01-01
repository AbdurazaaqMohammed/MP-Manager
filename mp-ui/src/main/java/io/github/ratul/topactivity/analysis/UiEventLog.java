package io.github.ratul.topactivity.analysis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * Bounded, thread-safe log of accessibility announcements.
 */
public final class UiEventLog {

    public static final int DEFAULT_CAPACITY = 80;

    public static final class Entry {
        public final long timestampMillis;
        public final String packageName;
        public final String className;
        public final String text;

        Entry(long timestampMillis, String packageName, String className, String text) {
            this.timestampMillis = timestampMillis;
            this.packageName = packageName == null ? "" : packageName;
            this.className = className == null ? "" : className;
            this.text = text == null ? "" : text;
        }
    }

    private final int capacity;
    private final Deque<Entry> entries = new ArrayDeque<>();

    public UiEventLog(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    public synchronized void addAnnouncement(long timestampMillis, String packageName,
                                             String className, CharSequence text) {
        String clean = UiText.sanitize(text, 500);
        if (UiText.isBlank(clean)) return;
        entries.addFirst(new Entry(timestampMillis, packageName, className, clean));
        while (entries.size() > capacity) entries.removeLast();
    }

    public synchronized List<Entry> snapshot() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized void clear() {
        entries.clear();
    }

    public synchronized String formatPlain() {
        StringBuilder out = new StringBuilder();
        for (Iterator<Entry> it = entries.iterator(); it.hasNext(); ) {
            Entry entry = it.next();
            if (out.length() > 0) out.append('\n');
            out.append(entry.timestampMillis).append(" | ")
                    .append(entry.packageName).append(" | ")
                    .append(UiText.shortClassName(entry.className)).append(" | ")
                    .append(UiText.preview(entry.text, 500));
        }
        return out.toString();
    }
}
