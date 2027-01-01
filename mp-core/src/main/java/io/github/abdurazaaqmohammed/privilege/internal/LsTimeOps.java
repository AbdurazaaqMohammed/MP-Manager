package io.github.abdurazaaqmohammed.privilege.internal;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Pure parsers for {@code ls -l} time fields. Bodies moved from RootManager
 * without changes.
 */
final class LsTimeOps {

    private LsTimeOps() {
    }

    private static long parseLsTime(String month, String day, String time) {
        try {
            boolean hasYear = time.matches("\\d{4}");
            String pattern = hasYear ? "MMM d yyyy" : "MMM d HH:mm";
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setLenient(false);
            if (!hasYear) {
                Calendar now = Calendar.getInstance();
                format.setCalendar(now);
            }
            return format.parse(month + " " + day + " " + time).getTime();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private static long parseLsDateTime(String date, String time) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(date + " " + time).getTime();
        } catch (Exception ignored) {
            return 0L;
        }
    }

    /**
     * Parses the date field of an {@code ls -l} line. Toybox prints several
     * shapes depending on the file's age and build, and the previous parser
     * only understood two of them, so every line in the {@code MM-DD HH:MM}
     * form was discarded - which silently emptied a listing and dropped the
     * whole folder onto the metadata-less fallback.
     */
    static long parseLsDateTimeFlexible(String dateTime) {
        if (dateTime == null) return 0L;
        String value = dateTime.trim();
        try {
            if (value.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                String[] p = value.split("\\s+", 2);
                String date = p[0];
                String time = p.length > 1 ? p[1] : null;
                if (time != null && time.matches("\\d{4}")) time = null;
                if (time == null) return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date).getTime();
                return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                        .parse(date + " " + time).getTime();
            }
            if (value.matches("\\d{2}-\\d{2}-\\d{4}")) {
                return new SimpleDateFormat("MM-dd-yyyy", Locale.US).parse(value).getTime();
            }
            if (value.matches("\\d{2}-\\d{2}.*")) {
                String[] p = value.split("\\s+", 2);
                if (p.length == 2 && p[1].matches("\\d{2}:\\d{2}")) {
                    // toybox only omits the year for files in the current year.
                    return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                            .parse(Calendar.getInstance().get(Calendar.YEAR) + "-" + p[0] + " " + p[1])
                            .getTime();
                }
                if (p.length == 2 && p[1].matches("\\d{4}")) {
                    return new SimpleDateFormat("MM-dd-yyyy", Locale.US)
                            .parse(p[0] + "-" + p[1]).getTime();
                }
                return 0L;
            }
            String[] p = value.split("\\s+", 3);
            if (p.length == 3) {
                long t = parseLsTime(p[0], p[1], p[2]);
                if (t > 0 && !p[2].matches("\\d{4}")) {
                    // "Jan  1 09:30" omits the year. DateFormat.parse clears the
                    // calendar, so the result lands in 1900; re-anchor it to the
                    // current year (backing off one if that would be in future).
                    Calendar parsed = Calendar.getInstance();
                    parsed.setTimeInMillis(t);
                    Calendar c = Calendar.getInstance();
                    c.clear();
                    c.set(Calendar.YEAR, Calendar.getInstance().get(Calendar.YEAR));
                    c.set(Calendar.MONTH, parsed.get(Calendar.MONTH));
                    c.set(Calendar.DAY_OF_MONTH, parsed.get(Calendar.DAY_OF_MONTH));
                    c.set(Calendar.HOUR_OF_DAY, parsed.get(Calendar.HOUR_OF_DAY));
                    c.set(Calendar.MINUTE, parsed.get(Calendar.MINUTE));
                    c.set(Calendar.SECOND, 0);
                    if (c.getTimeInMillis() > System.currentTimeMillis() + 86400000L) {
                        c.add(Calendar.YEAR, -1);
                    }
                    t = c.getTimeInMillis();
                }
                return t;
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }
}
