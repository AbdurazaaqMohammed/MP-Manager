package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Summary of a single or batch APK optimize run, for UI feedback rendering. */
public final class ApkOptBatchResult {
    private final int totalTargets;
    private final int failedCount;
    private final int fellBackCount;
    private final boolean cancelled;
    private final boolean outOfMemory;
    private final String failureSummary;
    private final String lastErrorMessage;
    private final Exception lastError;

    public ApkOptBatchResult(int totalTargets, int failedCount, int fellBackCount,
                             boolean cancelled, boolean outOfMemory, String failureSummary,
                             String lastErrorMessage, Exception lastError) {
        this.totalTargets = totalTargets;
        this.failedCount = failedCount;
        this.fellBackCount = fellBackCount;
        this.cancelled = cancelled;
        this.outOfMemory = outOfMemory;
        this.failureSummary = failureSummary == null ? "" : failureSummary;
        this.lastErrorMessage = lastErrorMessage;
        this.lastError = lastError;
    }

    public int getTotalTargets() {
        return totalTargets;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public int getFellBackCount() {
        return fellBackCount;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean isOutOfMemory() {
        return outOfMemory;
    }

    public String getFailureSummary() {
        return failureSummary;
    }

    public String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public Exception getLastError() {
        return lastError;
    }
}
