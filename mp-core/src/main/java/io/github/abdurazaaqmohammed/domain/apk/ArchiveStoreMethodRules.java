package io.github.abdurazaaqmohammed.domain.apk;

import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.enums.CompressionMethod;

/**
 * Pure compression-method decision for a single entry rewrite.
 * Extracted verbatim from ui/apk/ApkResultHandler. No behavior changes.
 */
public class ArchiveStoreMethodRules {

    /** Instance handle for UI callers; static-call sites are gate-banned. */
    public static final ArchiveStoreMethodRules defaultInstance = new ArchiveStoreMethodRules();

    /**
     * True when the replacement entry must be stored without compression:
     * an existing header keeps its method, a new entry stores only the
     * manifest and the arsc table.
     * Original: ApkResultHandler#offerModifiedFileResult, lines 264-269.
     */
    public static boolean shouldStore(FileHeader origHeader, String modifiedFileName) {
        if (origHeader != null) {
            return origHeader.getCompressionMethod() == CompressionMethod.STORE;
        }
        return modifiedFileName.equals("AndroidManifest.xml") || modifiedFileName.equals("resources.arsc");
    }
}