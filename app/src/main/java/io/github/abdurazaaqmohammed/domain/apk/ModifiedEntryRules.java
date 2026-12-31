package io.github.abdurazaaqmohammed.domain.apk;

import java.io.File;

/**
 * Pure entry-name decisions for modified-file save-back.
 * Extracted verbatim from ui/apk/ApkResultHandler. No behavior changes.
 */
public class ModifiedEntryRules {

    /** Instance handle for UI callers; static-call sites are gate-banned. */
    public static final ModifiedEntryRules defaultInstance = new ModifiedEntryRules();

    /**
     * Returns {@code entryPath} when it carries a value, otherwise null.
     * Original: ApkResultHandler#offerModifiedFileResult, line 152.
     */
    public static String entryNameOrNull(String entryPath) {
        return (entryPath != null && !entryPath.isEmpty()) ? entryPath : null;
    }

    /**
     * Returns the segment after the last slash of a path or entry name.
     * Original: ApkResultHandler#offerModifiedFileResult, lines 154-155.
     */
    public static String fileNameOf(String pathOrEntry) {
        return pathOrEntry.substring(pathOrEntry.lastIndexOf("/") + 1);
    }

    /**
     * True when the entry name looks like a Dex output of the editor.
     * Original: ApkResultHandler, lines 212 and 361.
     */
    public static boolean isDexEntryName(String modifiedFileName) {
        return modifiedFileName.startsWith("classes") && modifiedFileName.endsWith(".dex");
    }

    /**
     * Returns the explicit extra archive when it names an existing file,
     * otherwise null so the caller can fall back.
     * Original: ApkResultHandler#offerModifiedFileResult, lines 114-117.
     */
    public static File preferredExtraArchive(String zipFileExtra) {
        if (zipFileExtra != null && !zipFileExtra.isEmpty()) {
            File zp = new File(zipFileExtra);
            if (zp.isFile()) return zp;
        }
        return null;
    }
}