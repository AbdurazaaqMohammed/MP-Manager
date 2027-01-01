package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.internal.ShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.LruCache;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootPathRules;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootShellRules;

/** W-13 pass 2 (R06-R09): shell execute/spawn/ns-probe/executeFs extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical; static builders verbatim. */
final class RootShellRunner {
    private final RootManager rm;

    RootShellRunner(RootManager manager) {
        this.rm = manager;
    }

    public ShellResult execute(String command) {
        return execute(command, 30);
    }

    public ShellResult execute(String command, int timeoutSeconds) {
        if (!rm.isRootUsable()) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        return spawnSu(command, timeoutSeconds);
    }

    private ShellResult spawnSu(String command, int timeoutSeconds) {
        return spawnSu(command, timeoutSeconds, null);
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
    private ShellResult spawnSu(String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return spawnSu(command, timeoutSeconds, progress, null);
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
    ShellResult spawnSu(String command, int timeoutSeconds, ShellProgress.Listener progress,
                        TransferControl control) {
        synchronized (rm.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{rm.suBinary(), "-c", command});
                ShellBatchControl batchControl = null;
                ShellProgress.Listener drainListener = progress;
                if (control != null) {
                    batchControl = new ShellBatchControl(control, this::runSignalCommand);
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
                            ShellProcess.kill(batchPid[0], this::runSignalCommand);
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
     * <p>It deliberately bypasses the shared rm.lock: the batch that is being
     * signalled still holds it, and waiting for it would defeat the purpose.
     */
    private void runSignalCommand(String command) {
        try {
            Process signal = Runtime.getRuntime().exec(new String[]{rm.suBinary(), "-c", command});
            signal.waitFor(10, TimeUnit.SECONDS);
            signal.destroyForcibly();
        } catch (Throwable ignored) {
            // Signalling is best effort.
        }
    }

    public static String[] suCommandForFs(Context context, String shellCommand) {
        boolean global = false;
        try {
            global = RootManager.getInstance(context).prefersGlobalNs();
        } catch (Exception ignored) {
        }
        return suCommandForNs(context, shellCommand, global);
    }

    static String[] suCommandForNs(Context context, String shellCommand, boolean global) {
        String su = RootManager.getInstance(context).suBinary();
        if (global) {
            return new String[]{su, "-c",
                    "nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh(shellCommand)};
        }
        return new String[]{su, "-c", shellCommand};
    }



    public ShellResult executeGlobalNs(String command, int timeoutSeconds) {
        return executeGlobalNs(command, timeoutSeconds, null);
    }

    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return executeGlobalNs(command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command in the global mount namespace with a pause / cancel token.
     */
    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                        TransferControl control) {
        if (!rm.isRootUsable()) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        if (progress == null && control == null) {
            return rm.queryShell.exec(command, timeoutSeconds, true);
        }
        String wrapped = "nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh(command);
        return spawnSu(wrapped, timeoutSeconds, progress, control);
    }


    public void kickNsProbe() {
        boolean start = false;
        synchronized (this) {
            if (rm.nsWinner == 0 && !rm.nsProbing) {
                rm.nsProbing = true;
                start = true;
            }
        }
        if (!start) return;
        AppExecutors.io().execute(() -> {
            boolean global = false;
            try {
                global = probeNamespaces();
            } catch (Exception ignored) {
            }
            synchronized (rm) {
                rm.nsWinner = global ? 2 : 1;
                rm.nsProbing = false;
            }
        });
    }

    public boolean prefersGlobalNs() {
        if (!rm.isRootMode()) return false;
        if (rm.nsWinner == 2) return true;
        kickNsProbe();
        return false;
    }

    private boolean probeNamespaces() {
        try {
            ShellResult plain = spawnSu("ls -1A -- /data/data 2>/dev/null | wc -l", 10);
            int plainCount = ShellMarkerOps.parseCount(plain);
            ShellResult global = spawnSu("nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + ShellQuote.quoteForSh("ls -1A -- /data/data 2>/dev/null | wc -l"), 10);
            int globalCount = ShellMarkerOps.parseCount(global);
            if (globalCount > plainCount && globalCount > 1) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    public ShellResult executeFs(String command, int timeoutSeconds) {
        return executeFs(command, timeoutSeconds, null);
    }

    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return executeFs(command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command with a pause / cancel token attached.
     */
    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                 TransferControl control) {
        if (!rm.isRootUsable()) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        boolean global = false;
        try {
            global = prefersGlobalNs();
        } catch (Exception ignored) {
        }
        if (progress == null && control == null) {
            return rm.queryShell.exec(command, timeoutSeconds, global);
        }
        if (global) return executeGlobalNs(command, timeoutSeconds, progress, control);
        return spawnSu(command, timeoutSeconds, progress, control);
    }

    public ShellResult executeWithInput(String command, String input) {
        if (!rm.isRootUsable()) {
            return new ShellResult(-1, "", "Root mode is disabled");
        }
        synchronized (rm.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{rm.suBinary()});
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
