package io.github.abdu.ui.system.shell;

// CommandShellActivity root, Shizuku, Dhizuku and standard process execution with output streaming. Bodies move verbatim from CommandShellActivity.

import android.text.TextUtils;

import io.github.abdu.feature.system.shell.TerminalRunState;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.api.ShellSession;
import io.github.abdu.privilege.backend.DhizukuBackend;
import io.github.abdu.util.misc.AppExecutors;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class CommandShellProcessOps {

    private CommandShellProcessOps() {}

    static int executeRootProcess(CommandShellActivity host, String cmd) throws Exception {
        // The backend always returns a validated non-empty binary path.
        String suBinary = PrivilegeManager.Root.suBinary(host);
        String payload = "export MP_SHELL_INTERACTIVE=1; " + cmd;
        String quotedPayload = host.shellCommandPort.quoteForShell(payload);
        // Enter PID 1's global mount namespace when nsenter is available so root commands
        // can access /data/user/0/* and /storage/emulated/0/Android/data/* outside Android 11+
        // app data isolation, falling back cleanly on older/restricted environments.
        String wrapped =
                "if command -v nsenter >/dev/null 2>&1 && nsenter --mount=/proc/1/ns/mnt -- /system/bin/true 2>/dev/null; then "
                        + "exec nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + quotedPayload + "; "
                        + "elif command -v nsenter >/dev/null 2>&1 && nsenter -t 1 -m -- /system/bin/true 2>/dev/null; then "
                        + "exec nsenter -t 1 -m -- /system/bin/sh -c " + quotedPayload + "; "
                        + "else exec /system/bin/sh -c " + quotedPayload + "; fi";
        ProcessBuilder pb = new ProcessBuilder(suBinary, "-c", wrapped);
        return runStreamingProcess(host, pb.start(), "Process");
    }

    static int executeShizukuCommand(CommandShellActivity host, String cmd) throws Exception {
        ShellSession session = PrivilegeManager.shizukuExplicit();
        Process proc = session.startProcess("export MP_SHELL_INTERACTIVE=1; " + cmd);
        if (proc != null) {
            return runStreamingProcess(host, proc, "Shizuku");
        }
        if (!host.runState.shouldRun(host.activeRunId)) return TerminalRunState.CANCELLED;
        ShellSession.Result result = session.exec(cmd, 300);
        if (result != null) {
            if (!TextUtils.isEmpty(result.stdout)) {
                CommandShellOutputOps.appendOutputChunk(host, result.stdout);
            }
            if (!TextUtils.isEmpty(result.stderr)) {
                String[] errs = result.stderr.split("\n");
                for (String e : errs) CommandShellOutputOps.appendOutputLine(host, "[stderr] " + e);
            }
            if (!host.userStopped) CommandShellOutputOps.appendOutputLine(host, "[Shizuku completed with exit code " + result.exitCode + "]");
            return result.exitCode;
        } else {
            CommandShellOutputOps.appendOutputLine(host, "[Shizuku returned null result]");
            return TerminalRunState.FAILED_TO_START;
        }
    }

    /**
     * Dhizuku channel: the device-owner session has no interactive process
     * pipes ({@code startProcess} returns null), so commands run through
     * one non-streaming exec. stdin interaction is unavailable here.
     */
    static int executeDhizukuCommand(CommandShellActivity host, String cmd) throws Exception {
        // Directly from the Dhizuku backend: PrivilegeManager.shell() may
        // legitimately resolve to a different channel's session, and
        // relabelling that session as Dhizuku would misreport the channel.
        ShellSession dhizuku = DhizukuBackend.get().openShell();
        ShellSession.Result result = dhizuku.exec(cmd, 300);
        if (result == null) {
            CommandShellOutputOps.appendOutputLine(host, "[Dhizuku returned null result]");
            return TerminalRunState.FAILED_TO_START;
        }
        if (!TextUtils.isEmpty(result.stdout)) {
            CommandShellOutputOps.appendOutputChunk(host, result.stdout);
        }
        if (!TextUtils.isEmpty(result.stderr)) {
            String[] errs = result.stderr.split("\n");
            for (String e : errs) CommandShellOutputOps.appendOutputLine(host, "[stderr] " + e);
        }
        if (!host.userStopped) CommandShellOutputOps.appendOutputLine(host, "[Dhizuku completed with exit code " + result.exitCode + "]");
        return result.exitCode;
    }

    static int executeStandardProcess(CommandShellActivity host, String cmd) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("sh", "-c", cmd);
        pb.environment().put("MP_SHELL_INTERACTIVE", "1");
        return runStreamingProcess(host, pb.start(), "Process");
    }

    static int runStreamingProcess(CommandShellActivity host, Process process, String label) throws Exception {
        final long runId = host.activeRunId;
        host.activeProcess = process;
        host.activeStdin = process.getOutputStream();
        if (!host.runState.shouldRun(runId)) {
            process.destroy();
            return TerminalRunState.CANCELLED;
        }

        Future<?> outPump = startStreamPump(host, process.getInputStream(), false, runId);
        Future<?> errPump = startStreamPump(host, process.getErrorStream(), true, runId);

        int code = process.waitFor();
        awaitPumpTermination(outPump);
        awaitPumpTermination(errPump);

        if (!host.userStopped) {
            CommandShellOutputOps.appendOutputLine(host, "[" + label + " completed with exit code " + code + "]");
        }
        return code;
    }

    /** Bounded wait mirroring the former pump-thread join, interrupt-preserving. */
    static void awaitPumpTermination(Future<?> pump) {
        try {
            pump.get(1500L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            // The pump ends with its stream; keep the shutdown path moving.
        }
    }

    static Future<?> startStreamPump(CommandShellActivity host, InputStream stream, boolean isStderr, long runId) {
        return AppExecutors.io().submit(() -> {
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                char[] buf = new char[1024];
                int n;
                while ((n = reader.read(buf)) != -1) {
                    String chunk = new String(buf, 0, n);
                    if (isStderr) {
                        CommandShellOutputOps.appendStderrChunk(host, chunk);
                    } else {
                        CommandShellOutputOps.appendOutputChunk(host, chunk);
                    }
                    CommandShellStdinOps.onProcessOutputChunk(host, runId, chunk);
                }
            } catch (Exception ignored) {
            }
        });
    }
}
