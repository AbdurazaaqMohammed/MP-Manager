package io.github.abdurazaaqmohammed.util.io;

import java.io.File;

/**
 * One canonical text form for a location inside an archive.
 *
 * <p>The pane header used to show the inner path alone, the archive path
 * alone, or {@code archive!inner} depending on which code path refreshed it.
 * Every caller now formats through this class, so the header text depends only
 * on the location, not on the last action.</p>
 */
public final class ArchiveLocationDisplay {

    private ArchiveLocationDisplay() {
    }

    /**
     * Formats {@code archive} plus {@code inner}. An empty inner path shows the
     * archive alone; otherwise the result is {@code archive!inner}.
     */
    public static String format(File archive, String inner) {
        String base = SafFile.displayPathOf(archive);
        if (base == null) base = "";
        String clean = normalizeInner(inner);
        if (clean.isEmpty()) return base;
        return base.isEmpty() ? clean : base + "!" + clean;
    }

    /** Trims leading and trailing separators so the same folder has the same text. */
    static String normalizeInner(String inner) {
        if (inner == null) return "";
        String clean = inner.replace('\\', '/').trim();
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        return clean;
    }
}
