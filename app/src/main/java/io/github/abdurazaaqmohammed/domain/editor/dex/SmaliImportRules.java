package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure name and package checks used by the smali import flow.
 * Every rule copies one check from DexEditorActivity. Line notes cite
 * that class. This class holds zero imports and no platform types.
 */
public final class SmaliImportRules {

    public static final SmaliImportRules defaultInstance = new SmaliImportRules();

    private static final String SMALI_SUFFIX = ".smali";

    private SmaliImportRules() {
    }

    /**
     * Lower the name, then check the .smali suffix.
     * Source: DexEditorActivity L4983-4984 and L4996.
     * Null names fail this check.
     */
    public boolean isSmaliFile(String fileName) {
        if (fileName == null) return false;
        return fileName.toLowerCase().endsWith(SMALI_SUFFIX);
    }

    /**
     * Lower the name, then check the archive suffixes.
     * Source: DexEditorActivity L4988.
     * Null names fail this check.
     */
    public boolean isArchiveFile(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        return lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar");
    }

    /**
     * Drop the .smali suffix. Keep the name as-is when the suffix is absent.
     * Source: DexEditorActivity L4985 and L5008 (substring of length minus 6).
     * Null returns null.
     */
    public String stripSmaliSuffix(String name) {
        if (name == null) return null;
        if (isSmaliFile(name)) return name.substring(0, name.length() - SMALI_SUFFIX.length());
        return name;
    }

    /**
     * Trim the target package and strip leading and trailing slashes.
     * Source: DexEditorActivity L5061-5063.
     * Null becomes an empty string.
     */
    public String cleanPackage(String targetPkg) {
        String cleanPkg = targetPkg == null ? "" : targetPkg.trim();
        while (cleanPkg.startsWith("/")) cleanPkg = cleanPkg.substring(1).trim();
        while (cleanPkg.endsWith("/")) cleanPkg = cleanPkg.substring(0, cleanPkg.length() - 1).trim();
        return cleanPkg;
    }

    /**
     * Build the target class path for a relative entry path.
     * Source: DexEditorActivity L5065-5070.
     * An empty or null cleanPkg yields relPath unchanged.
     * A null relPath yields null.
     */
    public String buildTargetPath(String cleanPkg, String relPath) {
        if (relPath == null) return null;
        String pkg = cleanPkg == null ? "" : cleanPkg;
        if (pkg.isEmpty()) return relPath;
        return pkg.replace('.', '/') + "/" + relPath;
    }

    /**
     * Check that a type string looks like a descriptor.
     * Source: DexEditorActivity L5089.
     */
    public boolean isDexTypeDescriptor(String type) {
        return type != null && type.startsWith("L") && type.endsWith(";");
    }

    /**
     * Wrap a path in a descriptor shell.
     * Source: DexEditorActivity L5077.
     * Null returns null.
     */
    public String buildTypeDescriptor(String path) {
        if (path == null) return null;
        return "L" + path + ";";
    }
}
