package io.github.abdurazaaqmohammed.privilege.internal;



import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuProcessFactory;
import rikka.shizuku.ShizukuProvider;
import rikka.shizuku.ShizukuRemoteProcess;

/**
 * Thin wrapper around the Shizuku binder API for running shell commands as the shell (uid 2000).
 * Used to access /storage/emulated/0/Android/data which is blocked for regular apps on Android 11+.
 */
public final class ShizukuShell {

    private static final String TAG = "ShizukuShell";
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final long DEFAULT_TIMEOUT_SECONDS = 30;

    private static final List<Runnable> BINDER_CALLBACKS = new ArrayList<>();
    private static boolean listenerRegistered;

    private ShizukuShell() {
    }

    /**
     * Registers binder listeners and asks the Shizuku server for its binder.
     * The server pushes the binder to our provider when it observes our process start;
     * if that push raced with (or predates) our process start we never receive it,
     * so explicitly request it via the provider's requestBinderForNonProviderProcess.
     */
    public static void warmUp(Context context) {
        try {
            if (!listenerRegistered) {
                listenerRegistered = true;
                Shizuku.addBinderReceivedListenerSticky(() -> {
                    Log.d(TAG, "binder received, granted=" + isGranted());
                    ShizukuManager.clearCachedState();
                    PrivilegeManager.invalidateRouting();
                    notifyBinderCallbacks();
                });
                Shizuku.addBinderDeadListener(() -> {
                    Log.d(TAG, "binder dead");
                    ShizukuManager.clearCachedState();
                    PrivilegeManager.invalidateRouting();
                    ShizukuListingCache.clearAll();
                    NativeRootManager.resetShizukuServe();
                    shutdownPool();
                });
            }
            Log.d(TAG, "warmUp: binder=" + Shizuku.getBinder() + " ping=" + Shizuku.pingBinder());
        } catch (Throwable t) {
            Log.d(TAG, "warmUp listener registration failed", t);
        }
        try {
            ShizukuProvider.requestBinderForNonProviderProcess(context);
        } catch (Throwable t) {
            Log.d(TAG, "requestBinderForNonProviderProcess failed", t);
        }
    }

    /** Callbacks invoked when the binder arrives; e.g. retrying a folder load that failed earlier. */
    public static void onBinderReceived(Runnable callback) {
        synchronized (BINDER_CALLBACKS) {
            BINDER_CALLBACKS.add(callback);
        }
    }

    private static void notifyBinderCallbacks() {
        Runnable[] callbacks;
        synchronized (BINDER_CALLBACKS) {
            callbacks = BINDER_CALLBACKS.toArray(new Runnable[0]);
        }
        for (Runnable r : callbacks) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Shizuku app installed and its binder is alive. */
    public static boolean isAvailable() {
        try {
            boolean ping = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Shizuku.pingBinder();
            Log.d(TAG, "isAvailable: " + ping);
            return ping;
        } catch (Throwable t) {
            Log.d(TAG, "isAvailable failed", t);
            return false;
        }
    }

    /** Shizuku app installed (binder may not be running yet). */
    public static boolean isInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static boolean isGranted() {
        if (!isAvailable()) {
            Log.d(TAG, "isGranted: false (binder not available)");
            return false;
        }
        try {
            boolean granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "isGranted: " + granted);
            return granted;
        } catch (Throwable t) {
            Log.d(TAG, "isGranted failed", t);
            return false;
        }
    }

    public static void requestPermission() {
        if (isAvailable() && !isGranted()) {
            Shizuku.requestPermission(0);
        }
    }

    /** Open the Shizuku app so the user can start the service. */
    public static void openShizukuApp(Context context) {
        try {
            context.startActivity(context.getPackageManager().getLaunchIntentForPackage(SHIZUKU_PACKAGE));
        } catch (Throwable ignored) {
        }
    }

    /**
     * Run a command via Shizuku's shell process. Arguments must already be escaped
     * (see {@link ShellQuote#escapeShellArg}).
     */
    public static Result exec(String command) {
        return exec(command, DEFAULT_TIMEOUT_SECONDS);
    }

    public static Result exec(String command, long timeoutSeconds) {
        return exec(command, timeoutSeconds, null);
    }

    /**
     * @param progress receives {@link ShellProgress}
     *                 markers from stdout while the command runs; marker lines are
     *                 stripped from {@link Result#stdout}
     */
    public static Result exec(String command, long timeoutSeconds,
                              ShellProgress.Listener progress) {
        if (!isGranted()) {
            Log.d(TAG, "exec: not granted, refusing: " + command);
            return new Result(false, "", "Shizuku not granted", -1);
        }
        if (progress == null && canUsePooledShell(command)) {
            Result pooled = PersistentPool.tryExec(command, timeoutSeconds);
            if (pooled != null) return pooled;
        }
        try {
            ShizukuRemoteProcess p =
                    (ShizukuRemoteProcess) new ShizukuProcessFactory()
                            .newProcess(new String[]{"sh", "-c", command}, null, "/");
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            Thread outT = drain(p.getInputStream(), out, progress);
            Thread errT = drain(p.getErrorStream(), err);
            // Process.waitFor(timeout) is broken here: ShizukuRemoteProcess.exitValue() is a binder
            // IPC throwing IllegalArgumentException("process hasn't exited") while still running.
            // waitForTimeout() blocks server-side and returns cleanly.
            boolean finished = p.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                Log.d(TAG, "exec: timeout after " + timeoutSeconds + "s: " + command);
                return new Result(false, out.toString(), "timeout", -1);
            }
            outT.join(1000);
            errT.join(1000);
            Log.d(TAG, "exec: exit=" + p.exitValue() + " cmd=" + command + " stderr=" + err);
            return new Result(p.exitValue() == 0, out.toString(), err.toString(), p.exitValue());
        } catch (Throwable t) {
            Log.d(TAG, "exec failed: " + command, t);
            return new Result(false, "", Exceptions.briefMessage(t), -1);
        }
    }

    public static void shutdownPool() {
        PersistentPool.shutdown();
    }

    static boolean canUsePooledShell(String command) {
        return command != null && !command.isEmpty() && command.indexOf('\0') < 0;
    }

    /**
     * Parses a stdout/stderr line for {@code markerPrefix + exitOrEmpty + "__"}, returning
     * extracted content before the sentinel (if any) and setting {@code outCode[0]} when found.
     */
    static boolean consumeMarkedLine(String line, String markerPrefix, StringBuilder target, int[] outCode) {
        int idx = line.indexOf(markerPrefix);
        if (idx < 0) {
            target.append(line).append('\n');
            return false;
        }
        int end = line.indexOf("__", idx + markerPrefix.length());
        if (end < 0) {
            target.append(line).append('\n');
            return false;
        }
        if (idx > 0) target.append(line, 0, idx);
        if (outCode != null && outCode.length > 0) {
            String codeStr = line.substring(idx + markerPrefix.length(), end);
            try {
                outCode[0] = codeStr.isEmpty() ? 0 : Integer.parseInt(codeStr);
            } catch (NumberFormatException ignored) {
                outCode[0] = -1;
            }
        }
        return true;
    }

    /** Small pool of interactive `sh` workers avoiding repeated process-spawn overhead on rapid reads. */
    private static final class PersistentPool {
        private static final int MAX_IDLE = 2;
        private static final ArrayDeque<Worker> IDLE = new ArrayDeque<>(MAX_IDLE);
        private static final AtomicLong SEQ = new AtomicLong(1L);

        static Result tryExec(String command, long timeoutSeconds) {
            Worker w = borrow();
            if (w == null) return null;
            Result r = null;
            boolean reusable = false;
            try {
                r = w.exec(command, timeoutSeconds);
                reusable = r != null && w.isAlive();
            } catch (Throwable ignored) {
            } finally {
                if (reusable) recycle(w);
                else w.closeQuietly();
            }
            return r;
        }

        private static Worker borrow() {
            synchronized (IDLE) {
                while (!IDLE.isEmpty()) {
                    Worker w = IDLE.pop();
                    if (w.isAlive()) return w;
                    w.closeQuietly();
                }
            }
            try {
                return new Worker();
            } catch (Throwable t) {
                return null;
            }
        }

        private static void recycle(Worker w) {
            synchronized (IDLE) {
                if (IDLE.size() < MAX_IDLE && w.isAlive()) {
                    IDLE.push(w);
                    return;
                }
            }
            w.closeQuietly();
        }

        static void shutdown() {
            synchronized (IDLE) {
                while (!IDLE.isEmpty()) IDLE.pop().closeQuietly();
            }
        }

        private static final class Worker {
            private final ShizukuRemoteProcess process;
            private final BufferedWriter stdin;
            private final BufferedReader stdout;
            private final BufferedReader stderr;
            private volatile boolean broken;

            Worker() throws Throwable {
                this.process = (ShizukuRemoteProcess) new ShizukuProcessFactory()
                        .newProcess(new String[]{"sh"}, null, "/");
                this.stdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
                this.stdout = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                this.stderr = new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8));
            }

            boolean isAlive() {
                return !broken;
            }

            Result exec(String command, long timeoutSeconds) throws Exception {
                final long id = SEQ.getAndIncrement();
                final String outPrefix = "\u001E__MP_O_" + id + ":";
                final String errPrefix = "\u001E__MP_E_" + id + ":";
                final StringBuilder out = new StringBuilder();
                final StringBuilder err = new StringBuilder();
                final int[] rc = new int[]{-1};

                CompletableFuture<Boolean> outDone = CompletableFuture.supplyAsync(() -> {
                    try {
                        String line;
                        while ((line = stdout.readLine()) != null) {
                            if (consumeMarkedLine(line, outPrefix, out, rc)) return true;
                        }
                    } catch (IOException ignored) {
                    }
                    return false;
                });

                CompletableFuture<Boolean> errDone = CompletableFuture.supplyAsync(() -> {
                    try {
                        String line;
                        while ((line = stderr.readLine()) != null) {
                            if (consumeMarkedLine(line, errPrefix, err, null)) return true;
                        }
                    } catch (IOException ignored) {
                    }
                    return false;
                });

                stdin.write("(\n");
                stdin.write(command);
                stdin.write("\n)\n__mp_rc=$?\nprintf '\\036__MP_O_" + id + ":%d__\\n' \"$__mp_rc\"\n"
                        + "printf '\\036__MP_E_" + id + ":__\\n' >&2\n");
                stdin.flush();

                boolean okOut = outDone.get(timeoutSeconds, TimeUnit.SECONDS);
                boolean okErr = errDone.get(Math.min(5L, timeoutSeconds), TimeUnit.SECONDS);
                if (!okOut || !okErr) {
                    broken = true;
                    return null;
                }
                return new Result(rc[0] == 0, out.toString(), err.toString(), rc[0]);
            }

            void closeQuietly() {
                broken = true;
                try { stdin.close(); } catch (Throwable ignored) {}
                try { stdout.close(); } catch (Throwable ignored) {}
                try { stderr.close(); } catch (Throwable ignored) {}
                try { process.destroy(); } catch (Throwable ignored) {}
            }
        }
    }

    public static byte[] execBytes(String command, long maxBytes, long timeoutSeconds) throws IOException {
        if (!isGranted()) throw new IOException("Shizuku not granted");
        ShizukuRemoteProcess p;
        try {
            p = (ShizukuRemoteProcess) new ShizukuProcessFactory()
                    .newProcess(new String[]{"sh", "-c", command}, null, "/");
        } catch (Throwable t) {
            throw new IOException(Exceptions.briefMessage(t), t);
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        boolean[] truncated = new boolean[1];
        Thread reader = new Thread(() -> {
            try {
                InputStream is = p.getInputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) != -1) {
                    if (bos.size() + n > maxBytes) {
                        int keep = (int) (maxBytes - bos.size());
                        if (keep > 0) bos.write(buf, 0, keep);
                        truncated[0] = true;
                        break;
                    }
                    bos.write(buf, 0, n);
                }
            } catch (IOException ignored) {
            }
            // Keep draining after a cap hit: `cat` would otherwise block on a full
            // pipe, never exit, and the wait would end in a bogus "timeout".
            try {
                InputStream rest = p.getInputStream();
                byte[] buf = new byte[65536];
                while (rest.read(buf) != -1) {
                }
            } catch (IOException ignored) {
            }
        });
        reader.start();
        StringBuilder errBuf = new StringBuilder();
        Thread errT = drain(p.getErrorStream(), errBuf);
        boolean finished;
        try {
            finished = p.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        if (!finished) {
            try {
                p.destroy();
            } catch (Throwable ignored) {
            }
            throw new IOException("timeout");
        }
        try {
            reader.join(5000);
            errT.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        int exit;
        try {
            exit = p.exitValue();
        } catch (Throwable t) {
            throw new IOException("process failed");
        }
        // Check the size cap first: a truncated read always leaves a non-zero exit
        // behind once the writer is killed, which used to be reported as "exit N".
        if (truncated[0]) throw new IOException("File too large");
        if (exit != 0) throw new IOException(describeFailure(exit, errBuf.toString()));
        return bos.toByteArray();
    }

    /**
     * Turns a bare "exit 1" into something the user can act on. The shell's
     * stderr is the only clue about *why* a read failed (SELinux denial on
     * /vendor paths, a directory opened as a file, a vanished path), and it used
     * to be drained into a throwaway buffer.
     */
    private static String describeFailure(int exit, String stderr) {
        String detail = stderr == null ? "" : stderr.trim();
        if (detail.isEmpty()) return "Shell command failed (exit " + exit + ")";
        if (detail.contains("Is a directory")) return "Cannot open as a file: it is a directory";
        if (detail.contains("Not a directory")) return "Cannot open as a file: not a directory";
        if (detail.contains("No such file")) return "No such file or directory";
        if (detail.contains("Permission denied")) {
            return detail + " (this path is not accessible to the shell user; "
                    + "grant elevated file access or use root)";
        }
        return detail;
    }

    private static Thread drain(InputStream is, StringBuilder sb) {
        return drain(is, sb, null);
    }

    private static Thread drain(InputStream is, StringBuilder sb,
                                ShellProgress.Listener progress) {
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(is))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (progress != null && ShellProgress
                            .consume(line, progress)) {
                        continue;
                    }
                    sb.append(line).append('\n');
                }
            } catch (IOException ignored) {
            }
        });
        t.start();
        return t;
    }

    /**
     * A running shell command whose stdout is read as it is produced.
     *
     * <p>{@link #execBytes} returns the whole output as one array, which is fine
     * for {@code ls} and {@code stat} but turns any large read into a memory
     * spike — and an OutOfMemoryError in this app's heap. Copying out of
     * Android/data streams through here instead, so the data crosses the binder
     * pipe once, in chunks, and never sits in the app's heap.
     */
    public static final class Stream implements Closeable {
        private final ShizukuRemoteProcess process;
        private final InputStream in;
        private final StringBuilder err = new StringBuilder();
        private final Thread errDrain;
        private boolean timedOut;

        Stream(ShizukuRemoteProcess process) {
            this.process = process;
            this.in = process.getInputStream();
            this.errDrain = drain(process.getErrorStream(), err);
        }

        public InputStream in() {
            return in;
        }

        /**
         * Waits for the command to finish once its output has been consumed.
         *
         * @return true when it exited successfully
         */
        public boolean finish(long timeoutSeconds) {
            boolean finished;
            try {
                finished = process.waitForTimeout(timeoutSeconds, TimeUnit.SECONDS);
            } catch (Throwable t) {
                return false;
            }
            if (!finished) {
                timedOut = true;
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
                return false;
            }
            try {
                errDrain.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            try {
                return process.exitValue() == 0;
            } catch (Throwable t) {
                return false;
            }
        }

        /** Human-readable reason for a failed {@link #finish}. */
        public String describeFailure() {
            if (timedOut) return "Shell read timed out";
            try {
                return ShizukuShell.describeFailure(process.exitValue(), err.toString());
            } catch (Throwable t) {
                return "Shell read failed";
            }
        }

        @Override
        public void close() {
            try {
                in.close();
            } catch (Throwable ignored) {
            }
            try {
                process.destroy();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Starts {@code command} over Shizuku with open stdin/stdout/stderr pipes. */
    public static Process startInteractiveProcess(String command) throws IOException {
        return spawnRemoteProcess(command);
    }

    private static ShizukuRemoteProcess spawnRemoteProcess(String command) throws IOException {
        if (!isGranted()) throw new IOException("Shizuku not granted");
        try {
            return (ShizukuRemoteProcess) new ShizukuProcessFactory()
                    .newProcess(new String[]{"sh", "-c", command}, null, "/");
        } catch (Throwable t) {
            throw new IOException(Exceptions.briefMessage(t), t);
        }
    }

    /** Starts {@code command} and exposes its stdout as a stream. */
    public static Stream execStream(String command) throws IOException {
        return new Stream(spawnRemoteProcess(command));
    }

    public static final class Result {
        public final boolean success;
        public final String stdout;
        public final String stderr;
        public final int exitCode;

        Result(boolean success, String stdout, String stderr, int exitCode) {
            this.success = success;
            this.stdout = stdout;
            this.stderr = stderr;
            this.exitCode = exitCode;
        }
    }
}
