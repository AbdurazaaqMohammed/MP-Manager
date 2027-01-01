package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;

/**
 * Ring-buffer diagnostic log for the office preview path. One file under the
 * reader cache dir; every entry is timestamped and the buffer keeps the most
 * recent entries so a broken render can be diagnosed without adb logcat.
 */
public final class OfficeDiagnosticLog {

    /** Entries kept; older lines are dropped on write. */
    private static final int MAX_ENTRIES = 200;
    /** Byte cap for one written log file. */
    private static final long MAX_FILE_BYTES = 256L * 1024;

    /** Serializes the read and write steps of one log call. */
    private static final Object LOCK = new Object();

    private OfficeDiagnosticLog() {}

    /** Appends one timestamped line on a background thread. */
    public static void log(Context context, String format, Object... args) {
        try {
            Context app = context != null ? context.getApplicationContext() : null;
            if (app == null) {
                app = io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder.get().appContext();
            }
            if (app == null) return;
            String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT)
                    .format(new Date()) + ' ' + (args == null || args.length == 0
                    ? format : String.format(Locale.ROOT, format, args)) + '\n';
            Context appContext = app;
            // Keep file access off the caller thread.
            AppExecutors.io().execute(() -> writeLine(appContext, line));
        } catch (Exception ignored) {
            // Diagnostics must never break the open path.
        }
    }

    /** Writes one formatted line to the log file. */
    private static void writeLine(Context app, String line) {
        try {
            synchronized (LOCK) {
                File dir = new File(app.getCacheDir(), "reader");
                if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
                File file = new File(dir, "office-diag.log");
                String existing = readPrevious(file);
                String merged = trimToEntries(existing + line);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(merged.getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) {
            // Diagnostics must never break the open path.
        }
    }

    /** Reads the old content, capped so a huge log never blocks a write. */
    private static String readPrevious(File file) {
        try {
            if (!file.isFile() || file.length() > MAX_FILE_BYTES) return "";
            byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** Keeps the last {@link #MAX_ENTRIES} lines. */
    private static String trimToEntries(String content) {
        String[] lines = content.split("\n", -1);
        ArrayDeque<String> keep = new ArrayDeque<>(MAX_ENTRIES);
        for (String line : lines) {
            if (line.isEmpty()) continue;
            if (keep.size() == MAX_ENTRIES) keep.pollFirst();
            keep.addLast(line);
        }
        StringBuilder out = new StringBuilder();
        for (String line : keep) out.append(line).append('\n');
        return out.toString();
    }
}
