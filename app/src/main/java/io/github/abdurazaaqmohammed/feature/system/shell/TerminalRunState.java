package io.github.abdurazaaqmohammed.feature.system.shell;

/** Tracks one command through launch, cancellation and completion across worker/UI threads. */
public final class TerminalRunState {
    public static final int CANCELLED = 130;
    public static final int FAILED_TO_START = -1;

    private long runId;
    private boolean running;
    private boolean cancelled;
    private Integer exitCode;

    public synchronized long start() {
        if (running) throw new IllegalStateException("A command is still running");
        runId++;
        running = true;
        cancelled = false;
        exitCode = null;
        return runId;
    }

    public synchronized boolean shouldRun(long id) {
        return id == runId && running && !cancelled;
    }

    public synchronized boolean cancel(long id) {
        if (!shouldRun(id)) return false;
        cancelled = true;
        exitCode = CANCELLED;
        return true;
    }

    public synchronized Integer finish(long id, Integer processExitCode) {
        if (id != runId || !running) return null;
        exitCode = cancelled ? CANCELLED
                : processExitCode != null ? processExitCode : FAILED_TO_START;
        running = false;
        return exitCode;
    }

    synchronized Integer exitCode() {
        return exitCode;
    }
}
