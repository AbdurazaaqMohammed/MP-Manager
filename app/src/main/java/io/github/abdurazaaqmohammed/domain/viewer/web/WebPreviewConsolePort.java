package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.List;

/**
 * Console log store and filter port for the JavaScript console screen.
 * One instance belongs to one screen session; call {@link #bindSharedConsole(Object)}
 * with the preview engine's console store handle so logs captured by the engine are
 * observed through this port without exposing engine store classes.
 */
public interface WebPreviewConsolePort {

    interface Listener {
        void onConsoleChanged();
    }

    /**
     * Rebinds this port to an existing engine-owned console store handle.
     * Non-matching or null handles are ignored. Registered listeners stay attached.
     */
    void bindSharedConsole(Object sharedConsole);

    String getSessionNonce();

    void addListener(Listener listener);

    void removeListener(Listener listener);

    void append(ConsoleLogEntry.LogLevel level, String message, String sourceUrl,
                int lineNumber, String stackTrace, String requestType, int httpStatus);

    void restoreAll(List<ConsoleLogEntry> restored);

    void clear();

    List<ConsoleLogEntry> snapshot();

    List<ConsoleLogEntry> filter(ConsoleLogEntry.LogLevel levelFilter, String query);
}
