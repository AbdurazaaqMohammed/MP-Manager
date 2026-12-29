package io.github.abdurazaaqmohammed.domain.main;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure string/number formatting rules extracted from FilePropertiesDialog.
 *
 * Extracted methods (word-for-word from the original UI class):
 * <ul>
 *   <li>getHumanReadableFileSize — originally in
 *       util/text/FileSize.java (used by FilePropertiesDialog at lines 198, 345, 374)</li>
 *   <li>formatExifDate — FilePropertiesDialog.java line 976</li>
 *   <li>formatFullTimestamp — FilePropertiesDialog.java line 981</li>
 *   <li>resolveAccessiblePath — FilePropertiesDialog.java line 986</li>
 * </ul>
 */
public final class PropertiesFormatRules {

    /** Singleton instance so consumers call {@code defaultInstance.method(...)}. */
    public static final PropertiesFormatRules defaultInstance = new PropertiesFormatRules();

    /**
     * Format a byte count into a human-readable string such as "1.50MB".
     *
     * <p>Original: util/text/FileSize.java line 4, used in
     * FilePropertiesDialog.java at lines 198, 345, 374.</p>
     *
     * @param size non-negative byte count
     * @return formatted string like "0B", "1.50KB", "3.21GB"
     */
    public String getHumanReadableFileSize(long size) {
        if (size <= 0) {
            return "0B";
        }

        String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int unitIndex = 0;

        double sizeInDouble = (double) size;

        while (sizeInDouble >= 1024 && unitIndex < units.length - 1) {
            sizeInDouble /= 1024;
            unitIndex++;
        }

        return String.format("%.2f%s", sizeInDouble, units[unitIndex]);
    }

    /**
     * Format a millisecond timestamp into Exif date string
     * "yyyy:MM:dd HH:mm:ss".
     *
     * <p>Original: FilePropertiesDialog.java line 976.</p>
     *
     * @param millis epoch milliseconds
     * @return formatted date string
     */
    public String formatExifDate(long millis) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US);
        return sdf.format(new Date(millis));
    }

    /**
     * Format a millisecond timestamp into a full ISO-style timestamp
     * "yyyy-MM-dd HH:mm:ss".
     *
     * <p>Original: FilePropertiesDialog.java line 981.</p>
     *
     * @param millis epoch milliseconds
     * @return formatted timestamp string
     */
    public String formatFullTimestamp(long millis) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        return sdf.format(new Date(millis));
    }

    /**
     * Resolve /data/media/ paths to /storage/emulated/ equivalents.
     *
     * <p>Original: FilePropertiesDialog.java line 986.</p>
     *
     * @param path the raw file path
     * @return normalized path, or {@code null} if input was {@code null}
     */
    public String resolveAccessiblePath(String path) {
        if (path == null) return null;
        if (path.startsWith("/data/media/0/")) {
            return "/storage/emulated/0/" + path.substring("/data/media/0/".length());
        } else if (path.startsWith("/data/media/")) {
            return "/storage/emulated/" + path.substring("/data/media/".length());
        }
        return path;
    }
}
