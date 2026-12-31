package io.github.abdurazaaqmohammed.util.archive;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Shared path escaping, normalization, tab splitting, and file I/O helpers
 * for {@link ArchiveStagingSession}.
 */
final class ArchiveStagingIoHelper {

    static final String COPY_PREFIX = ".stage_" + UUID.randomUUID() + "_";

    private ArchiveStagingIoHelper() {
    }

    static String normalizePath(String raw, boolean isDirectory) {
        if (raw == null || raw.isEmpty()) return "";
        String p = raw.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        p = stripTrailingSlashes(p);
        if (p.isEmpty()) return "";
        return isDirectory ? p + "/" : p;
    }

    static String stripTrailingSlashes(String s) {
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '/') end--;
        return end == s.length() ? s : s.substring(0, end);
    }

    static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\t' -> sb.append("\\t");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case '\\' -> sb.append('\\');
                    case 't' -> sb.append('\t');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String[] splitTabs(String line, int expectedColumns) {
        String[] parts = new String[expectedColumns];
        int col = 0;
        int start = 0;
        int len = line.length();
        for (int i = 0; i <= len; i++) {
            if (i == len || line.charAt(i) == '\t') {
                if (col >= expectedColumns) return null;
                parts[col++] = line.substring(start, i);
                start = i + 1;
            }
        }
        return col == expectedColumns ? parts : null;
    }

    static void copyFile(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create dir: " + parent);
        }
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            FileUtils.copyFile(in, out);
        }
    }

    static boolean replace(File temp, File target) {
        // Android uses rename(2). Windows needs an explicit replacement option in JVM tests.
        if (File.separatorChar != '\\') return temp.renameTo(target);
        try {
            java.nio.file.Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException failure) {
            return false;
        }
    }

    static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    static String nextId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
