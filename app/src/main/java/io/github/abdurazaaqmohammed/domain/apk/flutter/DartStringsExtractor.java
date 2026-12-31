package io.github.abdurazaaqmohammed.domain.apk.flutter;


import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import net.lingala.zip4j.model.FileHeader;

/**
 * Extracts URLs, API endpoints, Dart symbols, and strings from libapp.so and Flutter APKs.
 */
public final class DartStringsExtractor {

    public interface ProgressCallback {
        void onProgress(long bytesRead, long totalBytes);
    }

    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[a-zA-Z0-9.-]+(?:/[a-zA-Z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]*)?");

    private static final Pattern ENDPOINT_PATTERN =
            Pattern.compile("/(?:api|v[0-9]|auth|oauth|users|login|register)/[a-zA-Z0-9._/-]+");

    /** Typed category of an extracted string. The token is the export file format. */
    public enum Category {
        URL("URL"),
        ENDPOINT("Endpoint"),
        DART_SYMBOL("Dart Symbol"),
        STRING("String");

        private final String token;

        Category(String token) {
            this.token = token;
        }

        /** Returns the token written by the exported strings file format. */
        public String token() {
            return token;
        }
    }

    public record DartStringItem(String text, String category) {
        public DartStringItem(String text, Category category) {
            this(text, category.token());
        }
    }

    private DartStringsExtractor() {
    }

    public static List<DartStringItem> extractFromLibrary(File libFile, int minLength) throws IOException {
        return extractFromLibrary(libFile, minLength, null, null);
    }

    public static List<DartStringItem> extractFromLibrary(
            File libFile, int minLength, TransferControl control, ProgressCallback progress) throws IOException {
        if (libFile == null || !libFile.isFile()) return Collections.emptyList();
        long total = Math.max(0L, libFile.length());
        long[] done = {0L};
        try (InputStream is = new BufferedInputStream(new FileInputStream(libFile), 64 * 1024)) {
            return extractFromStream(is, minLength, control, progress, done, total);
        }
    }

    public static List<DartStringItem> extractFromApk(File apkFile, int minLength) throws IOException {
        return extractFromApk(apkFile, minLength, null, null);
    }

    public static List<DartStringItem> extractFromApk(
            File apkFile, int minLength, TransferControl control, ProgressCallback progress) throws IOException {
        if (apkFile == null || !apkFile.isFile()) return Collections.emptyList();
        List<DartStringItem> results = new ArrayList<>();
        List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
        List<FileHeader> matching = new ArrayList<>();
        long total = 0L;
        for (FileHeader fh : headers) {
            if (control != null) control.checkpoint();
            String name = fh.getFileName();
            if (name == null) continue;
            if (name.endsWith(FlutterDetector.LIB_APP) || name.endsWith(FlutterDetector.LIB_FLUTTER)) {
                matching.add(fh);
                total += Math.max(0L, fh.getUncompressedSize());
            }
        }
        long[] done = {0L};
        for (FileHeader fh : matching) {
            if (control != null) control.checkpoint();
            try (InputStream is = ZipCompat.openEntry(apkFile, fh.getFileName())) {
                results.addAll(extractFromStream(is, minLength, control, progress, done, total));
            } catch (io.github.abdurazaaqmohammed.util.io.TransferCancelledException e) {
                throw e;
            } catch (Exception ignored) {
            }
        }
        return results;
    }

    private static List<DartStringItem> extractFromStream(
            InputStream in, int minLength, TransferControl control, ProgressCallback progress,
            long[] bytesDone, long totalBytes) throws IOException {
        Set<String> seen = new HashSet<>();
        List<DartStringItem> items = new ArrayList<>();

        byte[] buf = new byte[64 * 1024];
        StringBuilder current = new StringBuilder();
        int n;

        while ((n = in.read(buf)) != -1) {
            if (control != null) control.checkpoint();
            for (int i = 0; i < n; i++) {
                byte b = buf[i];
                if ((b >= 32 && b <= 126) || b == 9 || b == 10) {
                    current.append((char) b);
                } else {
                    if (current.length() >= minLength) {
                        String s = current.toString().trim();
                        if (s.length() >= minLength && !seen.contains(s)) {
                            seen.add(s);
                            items.add(new DartStringItem(s, categorize(s)));
                        }
                    }
                    current.setLength(0);
                }
            }
            bytesDone[0] += n;
            if (progress != null && totalBytes > 0) {
                progress.onProgress(Math.min(bytesDone[0], totalBytes), totalBytes);
            }
        }

        if (current.length() >= minLength) {
            String s = current.toString().trim();
            if (!seen.contains(s)) {
                items.add(new DartStringItem(s, categorize(s)));
            }
        }

        return items;
    }

    private static Category categorize(String text) {
        if (URL_PATTERN.matcher(text).matches() || text.startsWith("http://") || text.startsWith("https://")) {
            return Category.URL;
        }
        if (ENDPOINT_PATTERN.matcher(text).find() || text.startsWith("/api/")) {
            return Category.ENDPOINT;
        }
        if (text.startsWith("package:") || text.startsWith("dart:")) {
            return Category.DART_SYMBOL;
        }
        return Category.STRING;
    }

    public static void exportToFile(List<DartStringItem> items, File outputFile) throws IOException {
        if (items == null || outputFile == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("# Dart & Flutter Extracted Strings\n");
        sb.append("# Total entries: ").append(items.size()).append("\n\n");

        for (DartStringItem item : items) {
            sb.append("[").append(item.category).append("] ").append(item.text).append("\n");
        }
        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
    }
}
