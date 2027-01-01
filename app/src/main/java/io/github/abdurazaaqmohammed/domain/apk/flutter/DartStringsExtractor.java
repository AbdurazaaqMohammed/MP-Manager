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

    /** Safe point that can pause, cancel, or stop a scan. */
    public interface Checkpoint {
        void check() throws IOException;
    }

    /** Receives each unique printable string from one stream. */
    public interface StringConsumer {
        void accept(String text) throws IOException;
    }

    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[a-zA-Z0-9.-]+(?:/[a-zA-Z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]*)?");

    private static final Pattern ENDPOINT_PATTERN =
            Pattern.compile("/(?:api|v[0-9]|auth|oauth|users|login|register)/[a-zA-Z0-9._/-]+");

    public record DartStringItem(String text, String category) {}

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
            if (FlutterDetector.isFlutterLibraryEntry(name)) {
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

    /** Scans unique printable strings from one stream and gives them to the consumer. */
    public static void scanStream(InputStream in, int minLength,
                                  Checkpoint checkpoint, StringConsumer consumer) throws IOException {
        if (in == null) return;
        scanStreamInternal(in, minLength, checkpoint, consumer, null, null, 0L);
    }

    private static List<DartStringItem> extractFromStream(
            InputStream in, int minLength, TransferControl control, ProgressCallback progress,
            long[] bytesDone, long totalBytes) throws IOException {
        List<DartStringItem> items = new ArrayList<>();
        scanStreamInternal(in, minLength,
                control == null ? null : control::checkpoint,
                text -> items.add(new DartStringItem(text, categorize(text))),
                progress, bytesDone, totalBytes);
        return items;
    }

    private static void scanStreamInternal(
            InputStream in, int minLength, Checkpoint checkpoint, StringConsumer consumer,
            ProgressCallback progress, long[] bytesDone, long totalBytes) throws IOException {
        Set<String> seen = new HashSet<>();
        byte[] buf = new byte[64 * 1024];
        StringBuilder current = new StringBuilder();
        int n;

        while ((n = in.read(buf)) != -1) {
            if (checkpoint != null) checkpoint.check();
            for (int i = 0; i < n; i++) {
                byte b = buf[i];
                if ((b >= 32 && b <= 126) || b == 9 || b == 10) {
                    current.append((char) b);
                } else {
                    emit(current, minLength, seen, consumer);
                    current.setLength(0);
                }
            }
            if (bytesDone != null) bytesDone[0] += n;
            if (progress != null && totalBytes > 0) {
                progress.onProgress(Math.min(bytesDone[0], totalBytes), totalBytes);
            }
        }
        emit(current, minLength, seen, consumer);
    }

    private static void emit(StringBuilder current, int minLength,
                             Set<String> seen, StringConsumer consumer) throws IOException {
        if (current.length() < minLength) return;
        String text = current.toString().trim();
        if (text.length() >= minLength && seen.add(text) && consumer != null) {
            consumer.accept(text);
        }
    }

    private static String categorize(String text) {
        if (URL_PATTERN.matcher(text).matches() || text.startsWith("http://") || text.startsWith("https://")) {
            return "URL";
        }
        if (ENDPOINT_PATTERN.matcher(text).find() || text.startsWith("/api/")) {
            return "Endpoint";
        }
        if (text.startsWith("package:") || text.startsWith("dart:")) {
            return "Dart Symbol";
        }
        return "String";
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
