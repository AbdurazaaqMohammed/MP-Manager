package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure conditions extracted from UnifiedEditorFragment.java L2400-L2586
 * (showFileMenu and openMarkdownPreview). No platform dependencies.
 */
public final class FileMenuRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final FileMenuRules defaultInstance = new FileMenuRules();

    /** Markdown extensions from the original name check (L2520-L2521). */
    private static final String[] MARKDOWN_EXTS = {
            ".md", ".markdown", ".mdown", ".mkd", ".mkdn", ".mdwn"
    };

    /** Suffix stripped before the extension check, same as the original (L2520). */
    private static final String ROOT_SUFFIX = " (root)";

    private FileMenuRules() {
        // no instances
    }

    /**
     * True when the name ends with a Markdown extension.
     * Mirrors the name check behind L2520-L2521 of UnifiedEditorFragment.java.
     */
    public boolean hasMarkdownExtension(String name) {
        if (name == null) return false;
        String clean = name.trim();
        if (clean.endsWith(ROOT_SUFFIX)) {
            clean = clean.substring(0, clean.length() - ROOT_SUFFIX.length()).trim();
        }
        if (clean.isEmpty()) return false;
        String lower = clean.toLowerCase();
        for (String ext : MARKDOWN_EXTS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    /**
     * Mirrors isMarkdownEditorMode() at L2517-L2522 of UnifiedEditorFragment.java.
     */
    public boolean isMarkdownEditorMode(boolean smali, boolean axml, String requestedScope,
                                        String fileName, String title) {
        if (smali || axml) return false;                          // L2518
        if ("text.html.markdown".equals(requestedScope)) return true; // L2519
        return hasMarkdownExtension(fileName)                    // L2520
                || hasMarkdownExtension(title);                  // L2521
    }

    /**
     * Display title pick at L2528-L2529: fileName, else title, else "Markdown".
     */
    public String resolveViewTitle(String fileName, String title) {
        if (fileName != null && !fileName.isEmpty()) return fileName; // L2528
        if (title != null && !title.isEmpty()) return title;          // L2529
        return "Markdown";                                            // L2529
    }

    /**
     * Non-null and non-empty check at L2536 of UnifiedEditorFragment.java.
     */
    public boolean hasText(String value) {
        return value != null && !value.isEmpty();
    }

    /**
     * Host activity guard at L2557 and L2579 of UnifiedEditorFragment.java.
     */
    public boolean isHostAlive(boolean present, boolean finishing, boolean destroyed) {
        return present && !finishing && !destroyed;
    }

    /**
     * Read-only menu item visibility at L2424 (type != TYPE_JAVA).
     */
    public boolean showsReadOnlyToggle(int type, int javaType) {
        return type != javaType;
    }

    /**
     * Read-only label pick at L2426 (largeFileMode && !editor.isEditable()).
     */
    public boolean usesEnableEditingLabel(boolean largeFileMode, boolean editable) {
        return largeFileMode && !editable;
    }
}
