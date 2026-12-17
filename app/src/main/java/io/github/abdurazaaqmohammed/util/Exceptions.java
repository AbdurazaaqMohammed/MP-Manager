package io.github.abdurazaaqmohammed.util;

/**
 * Provides a short message for display.
 * Use this helper for error text in the user interface.
 * The helper returns the message from the throwable.
 * The helper returns the throwable text for a blank message.
 * The helper returns an empty string for a null throwable.
 */
public final class Exceptions {

    private Exceptions() {
    }

    public static String briefMessage(Throwable t) {
        if (t == null) return "";
        String m = t.getMessage();
        return m == null || m.trim().isEmpty() ? t.toString() : m;
    }
}
