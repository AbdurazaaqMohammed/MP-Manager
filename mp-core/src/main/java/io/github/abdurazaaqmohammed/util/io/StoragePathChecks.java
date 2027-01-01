package io.github.abdurazaaqmohammed.util.io;

import java.util.Locale;

/**
 * Pure path-suffix checks shared by archive, rename and icon code.
 * Moved verbatim from ApkIconHelper so util layers do not import
 * a feature class.
 */
public final class StoragePathChecks {

    private StoragePathChecks() {
    }

    public static boolean isApkLikeExt(String extWithDot) {
        return ".apk".equals(extWithDot) || ".apks".equals(extWithDot)
                || ".xapk".equals(extWithDot) || ".apkm".equals(extWithDot)
                || ".aspk".equals(extWithDot);
    }

    public static boolean isApkLikeFile(String name) {
        if (name == null) return false;
        String l = name.toLowerCase(Locale.ROOT);
        return l.endsWith(".apk") || l.endsWith(".apks") || l.endsWith(".xapk")
                || l.endsWith(".apkm") || l.endsWith(".aspk");
    }

    /**
     * True for archives that are really signable APKs. Split bundles
     * (.apks/.xapk/.apkm/.aspk) are containers, so signing one rewrites the
     * container rather than the app inside it.
     */
    public static boolean isApkArchiveName(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".apk");
    }
}
