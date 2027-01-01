package io.github.abdurazaaqmohammed.util.text;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Shared date formatting for cache rows and extractor listings.
 * Moved verbatim from APKExtractorActivity so data layers do not
 * import a feature activity.
 */
public final class DateFormatUtil {

    private DateFormatUtil() {
    }

    public static String formatDate(long millis, String pattern) {
        if (pattern == null || pattern.isEmpty() || pattern.equals("default")) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(millis));
        }
        if (pattern.equals("locale")) return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(millis));
        try {
            return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(millis));
        } catch (Exception e) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(millis));
        }
    }
}
