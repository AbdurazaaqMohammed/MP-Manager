package io.github.abdu.privilege.internal;

import android.content.Context;

import io.github.abdu.privilege.api.ShellProgress;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.text.ShellQuote;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

// RootManager elevated command execution and namespace probing. Bodies move verbatim from RootManager.
public final class RootExecOps {

    private RootExecOps() {
    }

    public static ShellResult execute(RootManager host, String command) {
        return execute(host, command, 30);
    }

    public static ShellResult execute(RootManager host, String command, int timeoutSeconds) {
        if (!RootAccessOps.isRootUsable(host)) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        return spawnSu(host, command, timeoutSeconds);
    }

    static ShellResult spawnSu(RootManager host, String command, int timeoutSeconds) {
        return spawnSu(host, command, timeoutSeconds, null);
    }

    /**
     * Runs {@code command} as root, forwarding {@link ShellProgress} markers from
     * its stdout to {@code progress} as they arrive.
     *
     * <p>The drain thread is the only place that sees output while the process
     * is alive, so it is also the only place that can turn a long batch into
     * live numbers. Marker lines are consumed here and never reach the returned
     * output, so callers that parse stdout (cat, ls, stat) are unaffected.
     */
    static ShellResult spawnSu(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return spawnSu(host, command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command, honouring a pause / cancel token while it runs.
     *
     * <p>The batch reports its own process id, and every signal is sent
     * through a second privileged shell: the batch runs as root, so the app
     * itself is not allowed to signal it. Pausing suspends the batch so it
     * continues exactly where it stopped; cancelling kills it and everything
     * it started, so no work continues in the background.
     */
    static ShellResult spawnSu(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress,
                               TransferControl control) {
        synchronized (host.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{RootAccessOps.suBinary(host), "-c", command});
                ShellBatchControl batchControl = null;
                ShellProgress.Listener drainListener = progress;
                if (control != null) {
                    batchControl = new ShellBatchControl(control, cmd -> runSignalCommand(host, cmd));
                    // The batch's own progress markers still reach the caller.
                    drainListener = batchControl.wrap(progress);
                }
                // The batch reports its own pid first (ShellProgress.reportPid);
                // capture it so a timeout can stop the root work, not just the
                // su client this JVM spawned.
                final long[] batchPid = {-1L};
                ShellProgress.Listener delegate = drainListener;
                drainListener = new ShellProgress.Listener() {
                    @Override public void onProgress(int filesDone, long bytesDone) {
                        if (delegate != null) delegate.onProgress(filesDone, bytesDone);
                    }
                    @Override public void onFailure() {
                        if (delegate != null) delegate.onFailure();
                    }
                    @Override public void onPid(int pid) {
                        batchPid[0] = pid;
                        if (delegate != null) delegate.onPid(pid);
                    }
                };
                final ShellProgress.Listener listener = drainListener;
                try {
                    BufferedReader stdout = new BufferedReader(new InputStreamReader(process.getInputStream()));
                    BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));

                    StringBuilder output = new StringBuilder();
                    StringBuilder error = new StringBuilder();
                    Thread drainOut = new Thread(() -> {
                        String line;
                        try {
                            while ((line = stdout.readLine()) != null) {
                                if (ShellProgress.consume(line, listener)) continue;
                                if (output.length() > 0) output.append("\n");
                                output.append(line);
                            }
                        } catch (Exception ignored) {
                        }
                    });
                    Thread drainErr = new Thread(() -> {
                        String line;
                        try {
                            while ((line = stderr.readLine()) != null) {
                                if (error.length() > 0) error.append("\n");
                                error.append(line);
                            }
                        } catch (Exception ignored) {
                        }
                    });
                    drainOut.start();
                    drainErr.start();

                    boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
                    if (!finished) {
                        process.destroyForcibly();
                        // destroyForcibly only kills the su client; the root
                        // child it spawned (cp/mv/rm of a long transfer) is
                        // reparented to init and would keep streaming bytes in
                        // the background — work the caller believes is dead.
                        // The batch reported its own pid first, so the whole
                        // tree can be signalled through the elevated backend.
                        if (batchPid[0] > 0) {
                            ShellProcess.kill(batchPid[0], cmd -> runSignalCommand(host, cmd));
                        }
                    }
                    try {
                        drainOut.join(2000);
                        drainErr.join(2000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    if (batchControl != null && batchControl.wasCancelled()) {
                        throw new TransferCancelledException();
                    }
                    if (!finished) {
                        return new ShellResult(-1, output.toString(), error.toString().isEmpty() ? "Command timed out" : error.toString());
                    }
                    return new ShellResult(process.exitValue(), output.toString(), error.toString());
                } finally {
                    if (batchControl != null) batchControl.detach();
                }
            } catch (TransferCancelledException e) {
                throw e;
            } catch (Exception e) {
                return new ShellResult(-1, "", e.getMessage());
            }
        }
    }

    /**
     * Runs a signal command with root rights.
     *
     * <p>It deliberately bypasses the shared lock: the batch that is being
     * signalled still holds it, and waiting for it would defeat the purpose.
     */
    static void runSignalCommand(RootManager host, String command) {
        try {
            Process signal = Runtime.getRuntime().exec(new String[]{RootAccessOps.suBinary(host), "-c", command});
            signal.waitFor(10, TimeUnit.SECONDS);
            signal.destroyForcibly();
        } catch (Throwable ignored) {
            // Signalling is best effort.
        }
    }

    public static String[] suCommandForFs(RootManager host, Context context, String shellCommand) {
        boolean global = false;
        try {
            global = prefersGlobalNs(RootManager.getInstance(context));
        } catch (Exception ignored) {
        }
        return suCommandForNs(host, context, shellCommand, global);
    }

    static String[] suCommandForNs(RootManager host, Context context, String shellCommand, boolean global) {
        String su = RootAccessOps.suBinary(RootManager.getInstance(context));
        if (global) {
            return new String[]{su, "-c",
                    "nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh(shellCommand)};
        }
        return new String[]{su, "-c", shellCommand};
    }

    static String[] suCommandForFs(RootManager host, String shellCommand) {
        return suCommandForFs(host, host.context, shellCommand);
    }

    public static ShellResult executeGlobalNs(RootManager host, String command, int timeoutSeconds) {
        return executeGlobalNs(host, command, timeoutSeconds, null);
    }

    public static ShellResult executeGlobalNs(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return executeGlobalNs(host, command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command in the global mount namespace with a pause / cancel token.
     */
    public static ShellResult executeGlobalNs(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress,
                                              TransferControl control) {
        if (!RootAccessOps.isRootUsable(host)) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        if (progress == null && control == null) {
            return host.queryShell.exec(command, timeoutSeconds, true);
        }
        String wrapped = "nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh(command);
        return spawnSu(host, wrapped, timeoutSeconds, progress, control);
    }

    public static void kickNsProbe(RootManager host) {
        boolean start = false;
        synchronized (host) {
            if (host.nsWinner == 0 && !host.nsProbing) {
                host.nsProbing = true;
                start = true;
            }
        }
        if (!start) return;
        AppExecutors.io().execute(() -> {
            boolean global = false;
            try {
                global = probeNamespaces(host);
            } catch (Exception ignored) {
            }
            synchronized (host) {
                host.nsWinner = global ? 2 : 1;
                host.nsProbing = false;
            }
        });
    }

    public static boolean prefersGlobalNs(RootManager host) {
        if (!RootAccessOps.isRootMode(host)) return false;
        if (host.nsWinner == 2) return true;
        kickNsProbe(host);
        return false;
    }

    static boolean probeNamespaces(RootManager host) {
        try {
            ShellResult plain = spawnSu(host, "ls -1A -- /data/data 2>/dev/null | wc -l", 10);
            int plainCount = parseCount(host, plain);
            ShellResult global = spawnSu(host, "nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh("ls -1A -- /data/data 2>/dev/null | wc -l"), 10);
            int globalCount = parseCount(host, global);
            if (globalCount > plainCount && globalCount > 1) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    static int parseCount(RootManager host, ShellResult r) {
        try {
            if (r != null && r.isSuccess() && r.output() != null) return Integer.parseInt(r.output().trim());
        } catch (Exception ignored) {
        }
        return -1;
    }

    public static ShellResult executeFs(RootManager host, String command, int timeoutSeconds) {
        return executeFs(host, command, timeoutSeconds, null);
    }

    public static ShellResult executeFs(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return executeFs(host, command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command with a pause / cancel token attached.
     */
    public static ShellResult executeFs(RootManager host, String command, int timeoutSeconds, ShellProgress.Listener progress,
                                        TransferControl control) {
        if (!RootAccessOps.isRootUsable(host)) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        boolean global = false;
        try {
            global = prefersGlobalNs(host);
        } catch (Exception ignored) {
        }
        if (progress == null && control == null) {
            return host.queryShell.exec(command, timeoutSeconds, global);
        }
        if (global) return executeGlobalNs(host, command, timeoutSeconds, progress, control);
        return spawnSu(host, command, timeoutSeconds, progress, control);
    }

    public static ShellResult executeWithInput(RootManager host, String command, String input) {
        if (!RootAccessOps.isRootUsable(host)) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        synchronized (host.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{RootAccessOps.suBinary(host)});
                DataOutputStream stdin = new DataOutputStream(process.getOutputStream());
                // writeBytes only keeps the low 8 bits of each char, which turns
                // non-ASCII paths (e.g. Chinese APK names) into garbage before
                // they reach su. The UTF-8 bytes must be written directly.
                stdin.write((command + "\n").getBytes(StandardCharsets.UTF_8));
                if (input != null) {
                    stdin.write((input + "\n").getBytes(StandardCharsets.UTF_8));
                }
                stdin.write("exit\n".getBytes(StandardCharsets.UTF_8));
                stdin.flush();

                BufferedReader stdout = new BufferedReader(new InputStreamReader(process.getInputStream()));
                BufferedReader stderrReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                StringBuilder output = new StringBuilder();
                StringBuilder error = new StringBuilder();
                Thread drainOut = new Thread(() -> {
                    String line;
                    try {
                        while ((line = stdout.readLine()) != null) {
                            if (output.length() > 0) output.append("\n");
                            output.append(line);
                        }
                    } catch (Exception ignored) {
                    }
                });
                Thread drainErr = new Thread(() -> {
                    String line;
                    try {
                        while ((line = stderrReader.readLine()) != null) {
                            if (error.length() > 0) error.append("\n");
                            error.append(line);
                        }
                    } catch (Exception ignored) {
                    }
                });
                drainOut.start();
                drainErr.start();

                boolean finished = process.waitFor(30, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                }
                try {
                    drainOut.join(2000);
                    drainErr.join(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (!finished) {
                    return new ShellResult(-1, output.toString(), error.toString().isEmpty() ? "Command timed out" : error.toString());
                }
                return new ShellResult(process.exitValue(), output.toString(), error.toString());
            } catch (Exception e) {
                return new ShellResult(-1, "", e.getMessage());
            }
        }
    }
}
