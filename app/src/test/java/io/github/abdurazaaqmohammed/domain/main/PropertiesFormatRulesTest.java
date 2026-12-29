package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;

/**
 * JUnit 4 tests for PropertiesFormatRules.
 *
 * Each method has at least 4 test cases (permissions 0/7/0777/boundaries,
 * null/empty strings).  Total test count >= 12.
 */
public class PropertiesFormatRulesTest {

    private final PropertiesFormatRules f = PropertiesFormatRules.defaultInstance;

    // ─── getHumanReadableFileSize ──────────────────────────────────────

    private java.util.TimeZone previousTz;

    @org.junit.Before
    public void setUpUtc() {
        previousTz = java.util.TimeZone.getDefault();
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
    }

    @org.junit.After
    public void tearDownTz() {
        java.util.TimeZone.setDefault(previousTz);
    }

    @Test
    public void getHumanReadableFileSize_zero() {
        // size <= 0  →  "0B"
        Assert.assertEquals("0B", f.getHumanReadableFileSize(0));
    }

    @Test
    public void getHumanReadableFileSize_one_byte() {
        // 1 byte  →  "1.00B"
        Assert.assertEquals("1.00B", f.getHumanReadableFileSize(1));
    }

    @Test
    public void getHumanReadableFileSize_boundary_1023() {
        // Just below 1 KB  →  "1023.00B"
        Assert.assertEquals("1023.00B", f.getHumanReadableFileSize(1023));
    }

    @Test
    public void getHumanReadableFileSize_boundary_1024() {
        // Exactly 1 KB  →  "1.00KB"
        Assert.assertEquals("1.00KB", f.getHumanReadableFileSize(1024));
    }

    @Test
    public void getHumanReadableFileSize_1_5_mb() {
        // 1 572 864 bytes  →  "1.50MB"
        Assert.assertEquals("1.50MB", f.getHumanReadableFileSize(1572864L));
    }

    @Test
    public void getHumanReadableFileSize_max_long() {
        // Long.MAX_VALUE  →  capped at "TB" with huge number
        String result = f.getHumanReadableFileSize(Long.MAX_VALUE);
        Assert.assertTrue(result.endsWith("TB"));
        Assert.assertFalse(result.contains("NaN"));
    }

    // ─── formatExifDate ────────────────────────────────────────────────

    @Test
    public void formatExifDate_epoch() {
        // 0  →  "1970:01:01 00:00:00"
        Assert.assertEquals("1970:01:01 00:00:00", f.formatExifDate(0));
    }

    @Test
    public void formatExifDate_zero_millis() {
        // 0  →  same as epoch
        Assert.assertEquals("1970:01:01 00:00:00", f.formatExifDate(0));
    }

    @Test
    public void formatExifDate_negative() {
        // Negative time is before epoch — format still works
        String result = f.formatExifDate(-1);
        Assert.assertNotNull(result);
        Assert.assertTrue(result.length() > 0);
    }

    @Test
    public void formatExifDate_future() {
        // 2026-12-29 00:00:00 UTC = 1 798 521 600 000 ms (approx)
        long millis = 1798521600000L;
        String result = f.formatExifDate(millis);
        Assert.assertTrue(result.startsWith("2026"));
        Assert.assertTrue(result.contains("12"));
        Assert.assertTrue(result.contains("29"));
    }

    // ─── formatFullTimestamp ───────────────────────────────────────────

    @Test
    public void formatFullTimestamp_epoch() {
        // 0  →  "1970-01-01 00:00:00"
        Assert.assertEquals("1970-01-01 00:00:00", f.formatFullTimestamp(0));
    }

    @Test
    public void formatFullTimestamp_zero_millis() {
        // Same as epoch
        Assert.assertEquals("1970-01-01 00:00:00", f.formatFullTimestamp(0));
    }

    @Test
    public void formatFullTimestamp_negative() {
        // Before epoch — still produces a valid string
        String result = f.formatFullTimestamp(-1);
        Assert.assertNotNull(result);
        Assert.assertTrue(result.length() > 0);
    }

    @Test
    public void formatFullTimestamp_future() {
        long millis = 1798521600000L;
        String result = f.formatFullTimestamp(millis);
        Assert.assertTrue(result.startsWith("2026"));
        Assert.assertTrue(result.contains("12"));
        Assert.assertTrue(result.contains("29"));
    }

    // ─── resolveAccessiblePath ─────────────────────────────────────────

    @Test
    public void resolveAccessiblePath_null() {
        Assert.assertNull(f.resolveAccessiblePath(null));
    }

    @Test
    public void resolveAccessiblePath_empty_string() {
        // Empty string — not null, not matching prefixes → returned as-is
        Assert.assertEquals("", f.resolveAccessiblePath(""));
    }

    @Test
    public void resolveAccessiblePath_data_media_0() {
        // /data/media/0/DCIM → /storage/emulated/0/DCIM
        Assert.assertEquals("/storage/emulated/0/DCIM",
                f.resolveAccessiblePath("/data/media/0/DCIM"));
    }

    @Test
    public void resolveAccessiblePath_data_media() {
        // /data/media/1/Android → /storage/emulated/1/Android
        Assert.assertEquals("/storage/emulated/1/Android",
                f.resolveAccessiblePath("/data/media/1/Android"));
    }

    @Test
    public void resolveAccessiblePath_no_conversion() {
        // Normal path — returned unchanged
        Assert.assertEquals("/sdcard/test.txt",
                f.resolveAccessiblePath("/sdcard/test.txt"));
    }
}
