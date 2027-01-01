package io.github.abdurazaaqmohammed.domain.editor;

import java.util.Locale;

/**
 * Pure-language rules extracted from UnifiedEditorFragment for file-scope detection
 * and comment-prefix selection. No Android dependencies.
 */
public final class EditorModeRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final EditorModeRules defaultInstance = new EditorModeRules();


    private EditorModeRules() {
        // no instances
    }

    // -----------------------------------------------------------------------
    // detectScope — ported verbatim from UnifiedEditorFragment.L3125-L3204
    // -----------------------------------------------------------------------

    /**
     * Map a file name to a TextMate scope string, or {@code null} for plain text.
     * Original implementation: {@code private static String detectScope(String name)}
     * at L3125-L3204 of UnifiedEditorFragment.java.
     *
     * @param name file name (may include path separators, parentheses, query strings)
     * @return scope identifier or {@code null}
     */
    public static  String detectScope(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase(Locale.ROOT);
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (slash >= 0) n = n.substring(slash + 1);
        while (n.endsWith(")") && n.contains("(")) {
            int open = n.lastIndexOf('(');
            n = n.substring(0, open).trim();
        }
        int q = n.indexOf('?');
        if (q >= 0) n = n.substring(0, q);
        int dot = n.lastIndexOf('.');
        if (dot < 0 || dot == n.length() - 1) return null;
        switch (n.substring(dot + 1)) {
            case "xml":
            case "axml":
            case "apk_manifest": return "text.xml";
            case "java":
            case "class":
            case "kt":
            case "kts":
            case "groovy":
            case "scala":
            case "cs": return "source.java";
            case "smali": return "source.smali";
            case "c":
            case "h": return "source.c";
            case "cpp":
            case "cc":
            case "cxx":
            case "hpp":
            case "hxx":
            case "hh": return "source.cpp";
            case "py":
            case "pyw": return "source.python";
            case "lua": return "source.lua";
            case "js":
            case "mjs":
            case "cjs":
            case "jsx":
            case "ts":
            case "tsx": return "source.js";
            case "html":
            case "htm":
            case "xhtml":
            case "vue":
            case "svelte": return "text.html.basic";
            case "css":
            case "scss":
            case "sass":
            case "less": return "source.css";
            case "md":
            case "markdown":
            case "mdown":
            case "mkd":
            case "mkdn":
            case "mdwn": return "text.html.markdown";
            case "json":
            case "har":
            case "geojson": return "source.json";
            case "rs": return "source.rust";
            case "sh":
            case "bash":
            case "zsh": return "source.shell";
            case "prop":
            case "properties":
            case "ini":
            case "conf":
            case "cfg":
            case "env":
            case "toml":
            case "service":
            case "fstab":
            case "kl":
            case "kcm":
            case "idc":
            case "te":
            case "rc": return "source.prop";
            default: return null;
        }
    }

    // -----------------------------------------------------------------------
    // usesHashComment — extracted from UnifiedEditorFragment.L2345-L2354
    // -----------------------------------------------------------------------

    /**
     * Determine whether the given file name should use a hash ("#") comment prefix.
     * Original logic at L2345-L2354 of UnifiedEditorFragment.java.
     *
     * @param fileName file name or {@code null}
     * @return {@code true} when the extension indicates a hash-comment language
     */
    public static  boolean usesHashComment(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".py") || lower.endsWith(".sh") || lower.endsWith(".smali")
                || lower.endsWith(".properties") || lower.endsWith(".prop") || lower.endsWith(".conf")
                || lower.endsWith(".ini") || lower.endsWith(".yaml") || lower.endsWith(".yml")) {
            return true;
        }
        return false;
    }
}
