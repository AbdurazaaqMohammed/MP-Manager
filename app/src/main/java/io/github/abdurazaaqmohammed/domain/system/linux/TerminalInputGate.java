package io.github.abdurazaaqmohammed.domain.system.linux;

/** Gives cancellation priority over ordinary input. */
public final class TerminalInputGate {
    private int epoch;
    private int interrupts;

    public synchronized int snapshot() { return epoch; }
    public synchronized void invalidate() { ++epoch; }
    public synchronized int interrupt() { interrupts++; return ++epoch; }
    public synchronized void completeInterrupt() { interrupts--; }
    public synchronized boolean permits(int token, boolean control) {
        return token == epoch && (control || interrupts == 0);
    }
}
