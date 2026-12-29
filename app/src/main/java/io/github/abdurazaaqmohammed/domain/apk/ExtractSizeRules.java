package io.github.abdurazaaqmohammed.domain.apk;

/** Progress percentage and count floor expressions from APKExtractorActivity. */
public final class ExtractSizeRules {

    public static final ExtractSizeRules defaultInstance = new ExtractSizeRules();

    private ExtractSizeRules() {
    }

    /** Line 1916 percent formula (integer division). */
    public int percentProgress(int done, int total) {
        return (done * 100) / total;
    }

    /** Line 1916 percent formula for long counts. */
    public long percentProgress(long done, long total) {
        return (done * 100) / total;
    }

    /** Line 1908 minimum target count floor. */
    public int clampMin(int value) {
        return Math.max(1, value);
    }

    /** Line 1908 minimum target count floor for long. */
    public long clampMin(long value) {
        return Math.max(1, value);
    }
}
