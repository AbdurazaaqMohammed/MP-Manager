package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.List;
import java.util.Locale;

/**
 * Pure file-name to scope matching for custom syntaxes.
 * Body moved verbatim from feature/editor/CustomSyntaxManager.java:180-191;
 * the caller list replaces the Context-backed listCustomSyntaxes call.
 */
public final class CustomSyntaxMatchers {

    private CustomSyntaxMatchers() {}

    public static String findScopeForFileName(List<CustomSyntaxInfo> syntaxes, String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        if (dot < 0 || dot == lower.length() - 1) return null;
        String ext = lower.substring(dot + 1);
        for (CustomSyntaxInfo info : syntaxes) {
            for (String supported : info.extensions) {
                if (ext.equalsIgnoreCase(supported)) {
                    return info.scopeName;
                }
            }
        }
        return null;
    }
}