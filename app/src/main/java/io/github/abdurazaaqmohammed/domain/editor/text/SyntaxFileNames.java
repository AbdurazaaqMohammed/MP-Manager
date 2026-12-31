package io.github.abdurazaaqmohammed.domain.editor.text;

/**
 * Pure export file-name builder.
 * Body moved verbatim from feature/editor/CustomSyntaxManager.java:750-757.
 */
public final class SyntaxFileNames {

    private SyntaxFileNames() {}

    public static String suggestedExportFileName(String displayName, boolean asMtsx) {
        String safe = (displayName == null ? "syntax" : displayName.trim())
                .replaceAll("[^A-Za-z0-9._-]+", "_")
                .replaceAll("^_+|_+$", "");
        if (safe.isEmpty()) safe = "syntax";
        return safe + (asMtsx ? ".mtsx" : ".tmLanguage.json");
    }
}