package io.github.abdurazaaqmohammed.util.io;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Links an external cancellation flag into a concrete {@link TransferControl} for engines whose
 * internal loops only call TransferControl checkpoints. Uses the sanctioned scheduler from
 * {@link AppExecutors} and stops immediately on close() without holding a worker thread.
 */
public final class TransferControlLink implements AutoCloseable {
    private final ScheduledExecutorService scheduler;
    private final ScheduledFuture<?> future;
    private final TransferControl target;
    private final BooleanSupplier cancelled;

    private TransferControlLink(TransferControl target, BooleanSupplier cancelled) {
        this.target = target;
        this.cancelled = cancelled;
        this.scheduler = AppExecutors.dedicatedScheduler("cancel-link");
        this.future = scheduler.scheduleWithFixedDelay(this::tick, 0L, 80L, TimeUnit.MILLISECONDS);
    }

    public static TransferControlLink start(TransferControl target, BooleanSupplier cancelled) {
        if (target == null || cancelled == null) return null;
        return new TransferControlLink(target, cancelled);
    }

    private void tick() {
        try {
            if (cancelled.getAsBoolean()) {
                target.cancel();
            }
        } catch (Throwable ignored) {
            // Cancellation checks must never propagate supplier failures into the scheduler.
        }
    }

    @Override
    public void close() {
        future.cancel(false);
        scheduler.shutdownNow();
    }
}
