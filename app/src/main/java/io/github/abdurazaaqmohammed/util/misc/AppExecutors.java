package io.github.abdurazaaqmohammed.util.misc;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
