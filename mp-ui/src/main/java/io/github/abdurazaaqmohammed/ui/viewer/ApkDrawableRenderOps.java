package io.github.abdurazaaqmohammed.ui.viewer;

import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Static helpers extracted from {@link ApkDrawableRenderer}. Bodies are
 * unchanged from the original renderer.
 */
public final class ApkDrawableRenderOps {

    private ApkDrawableRenderOps() {
    }

    public static String shortReason(Throwable t) {
        String s = t.getClass().getSimpleName();
        return s == null ? "unknown error" : s;
    }

    /** Shared: used by {@link DrawableResolver} for nested references. */
    public static byte[] readEntryBytes(File archive, String entryPath, int limit) {
        if (archive == null || entryPath == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = ArchiveBrowseUtil.openEntry(archive, entryPath)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > limit) return null;
                out.write(buf, 0, n);
            }
        } catch (Throwable t) {
            return null;
        }
        return out.toByteArray();
    }

    public static byte[] readFileBytes(File file, int limit) {
        if (file == null || !file.isFile() || file.length() > limit) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > limit) return null;
                out.write(buf, 0, n);
            }
        } catch (Throwable t) {
            return null;
        }
        return out.toByteArray();
    }

    public static String resourceType(String entryPath) {
        String dir = resourceDir(entryPath);
        if (dir == null) return null;
        int dash = dir.indexOf('-');
        String type = dash >= 0 ? dir.substring(0, dash) : dir;
        if ("drawable".equals(type) || "mipmap".equals(type) || "color".equals(type)) {
            return type;
        }
        return null;
    }

    public static String resourceName(String entryPath) {
        if (entryPath == null) return null;
        String p = entryPath.replace('\\', '/');
        int slash = p.lastIndexOf('/');
        String file = slash >= 0 ? p.substring(slash + 1) : p;
        if (!file.toLowerCase(Locale.ROOT).endsWith(".xml")) return null;
        String name = file.substring(0, file.length() - 4);
        // Resource names cannot contain these; aapt2 mangles them to '_'.
        return name.replace('.', '_').replace('-', '_').replace(':', '_');
    }

    public static String resourceDir(String entryPath) {
        if (entryPath == null) return null;
        String p = entryPath.replace('\\', '/');
        int slash = p.lastIndexOf('/');
        if (slash < 0) return null;
        String parent = p.substring(0, slash);
        int prev = parent.lastIndexOf('/');
        return prev >= 0 ? parent.substring(prev + 1) : parent;
    }
}