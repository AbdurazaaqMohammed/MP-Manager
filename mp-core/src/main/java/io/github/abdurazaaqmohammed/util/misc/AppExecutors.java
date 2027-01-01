package io.github.abdurazaaqmohammed.util.misc;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared application thread pools and lifecycle-safe main-thread UI dispatchers.
 */
public final class AppExecutors {

    private static final ExecutorService IO_EXECUTOR =
            Executors.newCachedThreadPool(new NamedDaemonFactory("mp-io-"));

    private static final ExecutorService CPU_EXECUTOR =
            Executors.newFixedThreadPool(
                    Math.max(2, Runtime.getRuntime().availableProcessors()),
                    new NamedDaemonFactory("mp-cpu-"));

    // Lazy init: touching Looper in <clinit> crashes JVM unit tests
    // that do not mock the android framework.
    private static volatile Handler mainHandler;

    private AppExecutors() {
    }

    public static ExecutorService io() {
        return IO_EXECUTOR;
    }

    public static ExecutorService cpu() {
        return CPU_EXECUTOR;
    }

    /**
     * Returns a new dedicated single-background-thread executor.
     * The caller owns the shutdown lifecycle.
     * Intended for long-lived workers that need join-and-cancel semantics,
     * which the shared pools do not provide.
     * Sanctioned replacement for ad-hoc {@code Executors.newSingleThreadExecutor} calls.
     */
    public static ExecutorService dedicatedWorker() {
        return Executors.newSingleThreadExecutor(new NamedDaemonFactory("mp-worker-"));
    }

    /**
     * Returns a new fixed-size pool of daemon worker threads.
     * The caller owns the shutdown lifecycle.
     * Intended for bounded parallel fan-out, such as multi-file search
     * or parallel dex load, where a shared pool would be starved
     * or cancellation-coupled.
     * Clamps {@code size} to a minimum of 1.
     * Sanctioned replacement for ad-hoc {@code Executors.newFixedThreadPool} calls.
     */
    public static ExecutorService fixedWorkerPool(int size) {
        return Executors.newFixedThreadPool(Math.max(1, size), new NamedDaemonFactory("mp-worker-"));
    }

    /**
     * Returns a new dedicated single-thread scheduler with daemon threads.
     * The caller owns the shutdown lifecycle.
     * Intended for long-lived debounced schedulers, such as autosave,
     * that need {@code schedule} or {@code scheduleAtFixedRate}.
     * Sanctioned replacement for ad-hoc {@code Executors.newSingleThreadScheduledExecutor} calls.
     */
    public static ScheduledExecutorService dedicatedScheduler(String threadLabel) {
        return Executors.newSingleThreadScheduledExecutor(new NamedDaemonFactory("mp-" + threadLabel + "-"));
    }

    public static Handler mainHandler() {
        Handler handler = mainHandler;
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
            mainHandler = handler;
        }
        return handler;
    }

    /**
     * Posts {@code action} to the main thread only if {@code activity} is still alive.
     */
    public static void runOnUiIfAlive(@Nullable Activity activity, @NonNull Runnable action) {
        if (!isActivityAlive(activity)) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
            return;
        }
        mainHandler().post(() -> {
            if (isActivityAlive(activity)) {
                action.run();
            }
        });
    }

    public static boolean isActivityAlive(@Nullable Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    /**
     * Posts {@code action} to the main thread only if {@code context} is still alive.
     *
     * <p>If {@code context} is an {@link Activity}, the same lifecycle checks as
     * {@link #runOnUiIfAlive(Activity, Runnable)} apply.  For non-Activity
     * contexts the action runs unconditionally on the main thread.
     */
    public static void runOnUiIfAlive(@Nullable Context context, @NonNull Runnable action) {
        if (context instanceof Activity activity && !isActivityAlive(activity)) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
            return;
        }
        mainHandler().post(() -> {
            if (context instanceof Activity activity && !isActivityAlive(activity)) return;
            action.run();
        });
    }

    /**
     * Starts {@code task} on a daemon thread of its own.
     *
     * <p>A pool cannot host a blocking reader: it would lose one of its threads for as long as the
     * session it reads from lives. The few such readers therefore get a named thread that dies with
     * the process instead of a pool slot.
     */
    public static Thread startDaemon(String name, Runnable task) {
        Thread thread = new NamedDaemonFactory(name + "-").newThread(task);
        thread.start();
        return thread;
    }

    private static final class NamedDaemonFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        NamedDaemonFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(@NonNull Runnable r) {
            Thread t = new Thread(r, prefix + counter.getAndIncrement());
            t.setDaemon(true);
            return t;
        }
    }
}
