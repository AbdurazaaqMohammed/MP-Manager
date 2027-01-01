package io.github.abdurazaaqmohammed.domain.apk.optimize;

/**
 * Optional cancellation hook supplied by the caller (for example backed by a
 * cancellable progress session). When {@link #isCancelled()} turns true the
 * running operation stops at its next safe checkpoint and raises a cancellation.
 */
public interface ApkOptTaskControl {
    boolean isCancelled();
}
