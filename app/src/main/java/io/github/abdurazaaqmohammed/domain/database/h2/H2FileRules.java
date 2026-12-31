package io.github.abdurazaaqmohammed.domain.database.h2;

import java.io.File;
import java.util.Locale;

/** Pure file-name rules for the H2 editor (A2 row 15). */
public final class H2FileRules {

    private H2FileRules() {
    }

    /** Strips the H2 suffix so the JDBC URL names the database, not the file. Body verbatim from origin H2Editor.java:80-88. */
    public static String baseName(File file) {
        String path = file.getAbsolutePath();
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mv.db")) return path.substring(0, path.length() - 6);
        if (lower.endsWith(".h2.db")) return path.substring(0, path.length() - 6);
        if (lower.endsWith(".db")) return path.substring(0, path.length() - 3);
        return path;
    }
}