package io.github.abdurazaaqmohammed.privilege.api;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Best-effort symlink resolution for this warning layer, including a new entry's existing parent. */
public final class SafetyPathResolver {
    public interface Resolver {
        String resolve(String absolutePath) throws IOException;
    }

    private SafetyPathResolver() { }

    public static String resolve(String absolutePath) throws IOException {
        // Android paths are POSIX paths. Keep host JVM tests independent of Windows drive roots.
        if (File.separatorChar != '/') return absolutePath;
        try {
            return new File(absolutePath).getCanonicalPath();
        } catch (IOException primaryFailure) {
            String fallback = resolveRestrictedAndroidAppData(absolutePath);
            if (fallback != null) return fallback;
            throw primaryFailure;
        }
    }

    private static String resolveRestrictedAndroidAppData(String absolutePath) {
        if (absolutePath == null || !absolutePath.startsWith("/")) return null;
        for (String seg : absolutePath.split("/")) {
            if ("..".equals(seg)) return null;
        }
        boolean isExternalRestricted =
                absolutePath.equals("/storage/emulated/0/Android/data")
                        || absolutePath.startsWith("/storage/emulated/0/Android/data/")
                        || absolutePath.equals("/storage/emulated/0/Android/obb")
                        || absolutePath.startsWith("/storage/emulated/0/Android/obb/")
                        || absolutePath.equals("/sdcard/Android/data")
                        || absolutePath.startsWith("/sdcard/Android/data/")
                        || absolutePath.equals("/sdcard/Android/obb")
                        || absolutePath.startsWith("/sdcard/Android/obb/");
        boolean isInternalRestricted =
                absolutePath.equals("/data/data")
                        || absolutePath.startsWith("/data/data/")
                        || absolutePath.startsWith("/data/user/");
        if (!isExternalRestricted && !isInternalRestricted) return null;

        List<String> suffix = new ArrayList<>();
        File cur = new File(absolutePath);
        while (cur != null) {
            suffix.add(cur.getName());
            File parent = cur.getParentFile();
            if (parent == null) break;
            try {
                String parentCanonical = parent.getCanonicalPath();
                if (isExpectedRestrictedAnchor(parentCanonical, isExternalRestricted)) {
                    Collections.reverse(suffix);
                    StringBuilder out = new StringBuilder(parentCanonical);
                    for (String part : suffix) {
                        if (!part.isEmpty()) {
                            if (out.length() > 1 && out.charAt(out.length() - 1) != '/') out.append('/');
                            out.append(part);
                        }
                    }
                    return out.toString();
                }
            } catch (IOException ignored) {
            }
            cur = parent;
        }
        return null;
    }

    private static boolean isExpectedRestrictedAnchor(String resolvedAncestor, boolean isExternalRestricted) {
        if (isExternalRestricted) {
            return resolvedAncestor.startsWith("/storage/")
                    || resolvedAncestor.startsWith("/sdcard/")
                    || resolvedAncestor.startsWith("/mnt/");
        }
        return resolvedAncestor.equals("/data")
                || resolvedAncestor.equals("/data/data")
                || resolvedAncestor.startsWith("/data/data/")
                || resolvedAncestor.equals("/data/user")
                || resolvedAncestor.startsWith("/data/user/");
    }
}
