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
     * Read-only menu item visibility at L2424 (type != TYPE_JAVA).
     */
    public boolean showsReadOnlyToggle(int type, int javaType) {
        return type != javaType;
    }

}
