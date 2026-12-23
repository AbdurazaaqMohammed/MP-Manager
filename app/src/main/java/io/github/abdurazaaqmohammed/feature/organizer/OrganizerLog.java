package io.github.abdurazaaqmohammed.feature.organizer;

/** Shared log-buffer helpers for the organizer run and batch dialogs. */
final class OrganizerLog {

    private static final int CAP = 20000;

    private OrganizerLog() {
    }

    /**
     * Cap the buffer on a line boundary. Cutting at a raw character offset
     * could land inside a surrogate pair and leave half an emoji at the top.
     */
    static void trim(StringBuilder buffer) {
        if (buffer.length() <= CAP) return;
        int cut = buffer.length() - CAP;
        int nl = buffer.indexOf("\n", cut);
        buffer.delete(0, nl >= 0 ? nl + 1 : cut);
    }
}
