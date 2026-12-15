package io.github.abdurazaaqmohammed.feature.webpreview.tools;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry;

/**
 * Thread-safe developer console store shared with WebViewEngine.
 * Captures console.log/warn/error, JS exceptions, rendering errors, and failed resource loads.
 */
public final class JavaScriptConsole {

    public interface Listener {
        void onConsoleChanged();
    }

    private static final int MAX_ENTRIES = 500;

    private final List<ConsoleLogEntry> entries = new ArrayList<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong idGenerator = new AtomicLong(1);
    private final String sessionNonce = UUID.randomUUID().toString().replace("-", "");

    public String getSessionNonce() {
        return sessionNonce;
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void append(ConsoleLogEntry.LogLevel level,
                       String message,
                       String sourceUrl,
                       int lineNumber,
                       String stackTrace,
                       String requestType,
                       int httpStatus) {
        ConsoleLogEntry entry = new ConsoleLogEntry(
                idGenerator.getAndIncrement(),
                System.currentTimeMillis(),
                level,
                message,
                sourceUrl,
                lineNumber,
                stackTrace,
                requestType,
                httpStatus
        );
        synchronized (entries) {
            if (entries.size() >= MAX_ENTRIES) {
                entries.remove(0);
            }
            entries.add(entry);
        }
        notifyListeners();
    }

    /** Replaces the captured entries (recreation restore); ids are kept
     *  unique against future appends by advancing the generator. */
    public void restoreAll(List<ConsoleLogEntry> restored) {
        synchronized (entries) {
            entries.clear();
            if (restored != null) {
                entries.addAll(restored);
            }
        }
        if (restored != null) {
            for (ConsoleLogEntry entry : restored) {
                idGenerator.accumulateAndGet(entry.id + 1, Math::max);
            }
        }
        notifyListeners();
    }

    public void clear() {
        synchronized (entries) {
            entries.clear();
        }
        notifyListeners();
    }

    public List<ConsoleLogEntry> snapshot() {
        synchronized (entries) {
            return new ArrayList<>(entries);
        }
    }

    public List<ConsoleLogEntry> filter(ConsoleLogEntry.LogLevel levelFilter, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ConsoleLogEntry> out = new ArrayList<>();
        synchronized (entries) {
            for (ConsoleLogEntry e : entries) {
                if (levelFilter != null && e.level != levelFilter) continue;
                if (!q.isEmpty()) {
                    boolean matches = e.message.toLowerCase(Locale.ROOT).contains(q)
                            || e.sourceUrl.toLowerCase(Locale.ROOT).contains(q)
                            || e.stackTrace.toLowerCase(Locale.ROOT).contains(q)
                            || e.requestType.toLowerCase(Locale.ROOT).contains(q);
                    if (!matches) continue;
                }
                out.add(e);
            }
        }
        return out;
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            l.onConsoleChanged();
        }
    }
}
