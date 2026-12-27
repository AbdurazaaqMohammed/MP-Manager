package io.github.abdurazaaqmohammed.domain.tools.appops;

/** Pure value outcome of one elevated command run through the configured privilege channels. */
public final class AppOpsCommandResult {
    public final int exitCode;
    public final String output;
    public final String error;
    public final boolean success;

    public AppOpsCommandResult(int exitCode, String output, String error, boolean success) {
        this.exitCode = exitCode;
        this.output = output != null ? output : "";
        this.error = error != null ? error : "";
        this.success = success;
    }
}
