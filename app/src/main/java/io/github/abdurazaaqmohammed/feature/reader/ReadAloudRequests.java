package io.github.abdurazaaqmohammed.feature.reader;

/**
 * Holds read-aloud requests that wait for a dependency.
 *
 * <p>Two dependencies can delay a read-aloud tap: the speech engine can
 * still be initializing, and PDF page text can still be extracting. Each
 * slot keeps only the latest request, so a second tap never queues the same
 * speech twice. The owner runs the request when the dependency arrives.</p>
 */
public final class ReadAloudRequests {

    private Runnable pendingStart;
    private Runnable pendingText;

    /** Saves a request that waits for the speech engine. */
    public void requestStart(Runnable start) {
        if (start != null) pendingStart = start;
    }

    /** Runs the saved engine request, if any. */
    public void engineReady() {
        Runnable start = pendingStart;
        pendingStart = null;
        if (start != null) start.run();
    }

    /** Saves a request that waits for PDF page text. */
    public void requestWhenTextReady(Runnable start) {
        if (start != null) pendingText = start;
    }

    /** Runs the saved text request, if any. */
    public void textReady() {
        Runnable start = pendingText;
        pendingText = null;
        if (start != null) start.run();
    }

    /** Drops every pending request, for example when the screen closes. */
    public void cancelAll() {
        pendingStart = null;
        pendingText = null;
    }

    public boolean hasPendingStart() {
        return pendingStart != null;
    }

    public boolean hasPendingText() {
        return pendingText != null;
    }
}
