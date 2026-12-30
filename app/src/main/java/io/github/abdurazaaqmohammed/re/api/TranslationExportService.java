package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import java.io.File;
import java.util.List;

/**
 * String export API over the APK string extraction engine.
 *
 * <p>Screen code obtains one instance through {@link ReGateway} and calls
 * these methods instead of the engine class.
 * The engine stays inside the re domain. Method signatures expose only
 * plain data: strings, numbers, files, and the result types defined here.
 */
public interface TranslationExportService {

    /** Represents a single string entry for translation. */
    class StringEntry {
        public final String name;       // resource name, e.g. "app_name"
        public final String value;      // source text, e.g. "My App"
        public final int resId;         // resource id, 0 when unknown
        public final String translation; // existing translation, or "" for the translator

        public StringEntry(String name, String value, int resId) {
            this(name, value, resId, "");
        }

        public StringEntry(String name, String value, int resId, String translation) {
            this.name = name;
            this.value = value;
            this.resId = resId;
            this.translation = translation == null ? "" : translation;
        }
    }

    /** Result of a translation export operation. */
    class ExportResult {
        public final boolean success;
        public final File exportedFile;
        public final String errorMessage;
        public final int stringCount;

        public ExportResult(boolean success, File file, String error, int count) {
            this.success = success;
            this.exportedFile = file;
            this.errorMessage = error;
            this.stringCount = count;
        }
    }

    /**
     * Extracts every {@code @string} resource from an APK and exports it.
     *
     * @param context Application context
     * @param apkFile The APK file to extract strings from
     * @param format Export format: "json" or "mtd"
     * @param outputDir Directory to save the exported file
     * @return ExportResult with the exported file or error
     */
    ExportResult exportStrings(Context context, File apkFile, String format, File outputDir);

    /**
     * Extracts the string entries of the APK without writing files.
     *
     * @param context Application context
     * @param apkFile The APK file to read
     * @return The extracted entries
     */
    List<StringEntry> extractStringsFromApk(Context context, File apkFile) throws Exception;
}
