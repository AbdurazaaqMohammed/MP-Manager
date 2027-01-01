package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.util.Locale;

/** Selects safe names for class and method exports. */
public final class ClassExportRules {
    public static final ClassExportRules defaultInstance = new ClassExportRules();
    private ClassExportRules() {}

    public String fileName(String className, String title, String method, String extension) {
        String base = className;
        if (base != null && base.startsWith("L") && base.endsWith(";")) {
            base = base.substring(1, base.length() - 1);
        }
        if (base != null) base = base.substring(base.lastIndexOf('/') + 1);
        if (base == null || base.isEmpty()) base = title;
        if (base == null || base.isEmpty()) base = "class";
        String lower = base.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".java")) base = base.substring(0, base.length() - 5);
        else if (lower.endsWith(".smali")) base = base.substring(0, base.length() - 6);
        if (base.isEmpty()) base = "class";
        if (method != null && !method.isEmpty()) base += "." + method;
        return base.replaceAll("[/\\\\:*?\"<>|\\x00-\\x1f]", "_") + extension;
    }
}
