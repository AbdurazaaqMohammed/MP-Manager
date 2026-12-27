package io.github.abdurazaaqmohammed.domain.network.lan;

/** Cooperative pause/cancel handle for LAN transfers. Safe to call from any thread. */
public interface LanTransferControl {
    void cancel();

    void pause();

    void resume();

    boolean isCancelled();

    boolean isPaused();

    /** Throws a cancellation signal when cancelled and parks while paused. */
    void checkpoint();
}
