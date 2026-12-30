package io.github.abdurazaaqmohammed.data.viewer.web;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.domain.viewer.web.JavaScriptConsole;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewConsolePort;

/** Console store adapter delegating to the existing thread-safe JavaScriptConsole engine store. */
public final class WebPreviewConsolePortImpl implements WebPreviewConsolePort {

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final JavaScriptConsole.Listener forwarder =
            () -> {
                for (Listener listener : listeners) {
                    listener.onConsoleChanged();
                }
            };

    private volatile JavaScriptConsole delegate;

    public WebPreviewConsolePortImpl() {
        this.delegate = new JavaScriptConsole();
        this.delegate.addListener(forwarder);
    }

    @Override
    public synchronized void bindSharedConsole(Object sharedConsole) {
        if (!(sharedConsole instanceof JavaScriptConsole shared) || shared == delegate) return;
        JavaScriptConsole previous = delegate;
        delegate = shared;
        previous.removeListener(forwarder);
        shared.addListener(forwarder);
    }

    @Override
    public String getSessionNonce() {
        return delegate.getSessionNonce();
    }

    @Override
    public void addListener(Listener listener) {
        if (listener != null) listeners.addIfAbsent(listener);
    }

    @Override
    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    @Override
    public void append(ConsoleLogEntry.LogLevel level, String message, String sourceUrl,
                       int lineNumber, String stackTrace, String requestType, int httpStatus) {
        delegate.append(level, message, sourceUrl,
                lineNumber, stackTrace, requestType, httpStatus);
    }

    @Override
    public void restoreAll(List<ConsoleLogEntry> restored) {
        delegate.restoreAll(restored);
    }

    @Override
    public void clear() {
        delegate.clear();
    }

    @Override
    public List<ConsoleLogEntry> snapshot() {
        return delegate.snapshot();
    }

    @Override
    public List<ConsoleLogEntry> filter(ConsoleLogEntry.LogLevel levelFilter, String query) {
        return delegate.filter(levelFilter, query);
    }
}
