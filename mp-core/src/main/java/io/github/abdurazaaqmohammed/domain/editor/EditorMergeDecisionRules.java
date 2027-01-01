package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure decisions for staging and launching editor text translation mode.
 * These rules contain no platform or UI types.
 */
public final class EditorMergeDecisionRules {

    public static final EditorMergeDecisionRules defaultInstance = new EditorMergeDecisionRules();

    private EditorMergeDecisionRules() {
    }

    /**
     * Decides XML staging mode from the JSON and XML editor mode flags.
     * JSON mode takes precedence over XML mode.
     */
    public boolean isXmlTranslationMode(boolean jsonEditorMode, boolean xmlEditorMode) {
        return !jsonEditorMode && xmlEditorMode;
    }

    /** Returns the staged file extension for the selected translation mode. */
    public String translationStagingExtension(boolean xmlMode) {
        return xmlMode ? ".xml" : ".json";
    }

    /** Returns the staged cache file prefix for the selected translation mode. */
    public String translationStagingPrefix(boolean xmlMode) {
        return xmlMode ? "xml_translation_" : "json_translation_";
    }

    /** Builds the staged cache file name from the mode and timestamp. */
    public String translationStagingFileName(boolean xmlMode, long timestampMillis) {
        return translationStagingPrefix(xmlMode) + timestampMillis + translationStagingExtension(xmlMode);
    }

    /**
     * Resolves the display title from the file name, then the title, then the mode default.
     * The fallback matches TextUtils.isEmpty null and length semantics.
     */
    public String translationDisplayTitle(boolean xmlMode, String fileName, String title) {
        if (!isEmpty(fileName)) return fileName;
        if (!isEmpty(title)) return title;
        return xmlMode ? "xml" : "json";
    }

    private static boolean isEmpty(String value) {
        return value == null || value.length() == 0;
    }
}
