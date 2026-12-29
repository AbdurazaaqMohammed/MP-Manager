package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure save rules extracted from the dex editor save flow.
 * Every method takes only primitive values and returns only primitive values.
 * This class holds no state and performs no I/O.
 */
public final class DexSaveRules {

    public static final DexSaveRules defaultInstance = new DexSaveRules();

    private DexSaveRules() {
    }

    /**
     * Source: DexEditorActivity.saveTab.
     * A tab saves only when its type is 0 and the snapshot code differs
     * from the cached smali; otherwise the result is NOT_MODIFIED.
     */
    public boolean shouldSaveTab(int tabType, boolean sameAsCachedSmali) {
        return tabType == 0 && !sameAsCachedSmali;
    }

    /**
     * Source: DexEditorActivity.saveTab catch block.
     * The save counts as cancelled when the transfer reports cancellation
     * or the progress dialog is cancelling.
     */
    public boolean isSaveCancelled(boolean cancellationFlag, boolean progressCancelling) {
        return cancellationFlag || progressCancelling;
    }

    /**
     * Source: DexEditorActivity.saveTab error detail.
     * Use the exception message when it exists, else the fallback text.
     */
    public String resolveErrorDetail(String message, String fallback) {
        return message != null ? message : fallback;
    }

    /**
     * Source: DexEditorActivity.finishSaveUi completion rule.
     * Mark the document saved only when the session exists, the status is
     * SAVED or NOT_MODIFIED, and the submitted revision still matches.
     */
    public boolean shouldMarkSaved(boolean sessionPresent, boolean saveOrUnmodified, boolean revisionUnchanged) {
        return sessionPresent && saveOrUnmodified && revisionUnchanged;
    }

    /**
     * Source: DexEditorActivity.importSmaliFiles target version resolution.
     * A positive configured version wins. Otherwise use the opened version
     * when the tree is available. Any non-positive result falls back to 35.
     */
    public int resolveTargetVersion(int configuredVersion, boolean treeAvailable, int openedVersion) {
        int version = configuredVersion > 0
                ? configuredVersion
                : (treeAvailable ? openedVersion : 35);
        if (version <= 0) {
            version = 35;
        }
        return version;
    }

    /**
     * Source: DexEditorActivity.importSmaliFiles package normalization.
     * Treat null as empty. Trim whitespace. Strip leading and trailing
     * slashes, trimming again after every strip.
     */
    public String normalizeTargetPackage(String targetPackage) {
        String clean = targetPackage == null ? "" : targetPackage.trim();
        while (clean.startsWith("/")) {
            clean = clean.substring(1).trim();
        }
        while (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1).trim();
        }
        return clean;
    }

    /**
     * Source: DexEditorActivity.importSmaliFiles desired path construction.
     * An empty package keeps the relative path. Otherwise convert the
     * package dots to slashes and join it with the relative path.
     */
    public String computeDesiredPath(String cleanPackage, String relativePath) {
        String pkg = cleanPackage == null ? "" : cleanPackage;
        if (pkg.isEmpty()) {
            return relativePath;
        }
        return pkg.replace('.', '/') + "/" + relativePath;
    }
}
