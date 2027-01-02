package io.github.abdu.ui.system.shell;

// CommandShellActivity stdin, auto-prompt dispatch and run stop or detach control. Bodies move verbatim from CommandShellActivity.

import android.text.TextUtils;
import android.view.View;

import io.github.abdu.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdu.domain.tools.shell.ShellScriptMode;
import io.github.abdu.feature.system.shell.TerminalRunState;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.misc.AppExecutors;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.ExecutorService;

public final class CommandShellStdinOps {

    private CommandShellStdinOps() {}

    static void configureAutoPromptState(CommandShellActivity host, long runId, ShellScriptLaunchPlan plan) {
        synchronized (host.autoPromptLock) {
            cancelPendingAutoPromptLocked(host);
            host.autoOptionQueue.clear();
            host.autoPromptBuffer.setLength(0);
            host.autoOutputSeq++;
            if (host.activeRunId != runId || plan == null || !plan.hasQueuedOptions) {
                host.activeScriptMode = ShellScriptMode.NONE;
                return;
            }
            host.activeScriptMode = plan.mode;
            host.autoOptionQueue.addAll(plan.queuedOptions);
        }
    }

    static void clearAutoPromptState(CommandShellActivity host) {
        synchronized (host.autoPromptLock) {
            cancelPendingAutoPromptLocked(host);
            host.autoOptionQueue.clear();
            host.autoPromptBuffer.setLength(0);
            host.activeScriptMode = ShellScriptMode.NONE;
            host.autoOutputSeq++;
        }
    }

    static void cancelPendingAutoPromptLocked(CommandShellActivity host) {
        if (host.pendingAutoPromptRunnable != null) {
            host.mainHandler.removeCallbacks(host.pendingAutoPromptRunnable);
            host.pendingAutoPromptRunnable = null;
        }
    }

    static void onProcessOutputChunk(CommandShellActivity host, long runId, String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        synchronized (host.autoPromptLock) {
            if (host.activeRunId != runId || host.userStopped
                    || host.activeScriptMode == ShellScriptMode.NONE
                    || host.activeScriptMode == ShellScriptMode.CLI_ARGS
                    || host.autoOptionQueue.isEmpty()) {
                return;
            }
            String clean = host.shellCommandPort.stripAnsi(chunk);
            if (!clean.isEmpty()) {
                host.autoPromptBuffer.append(clean);
                if (host.autoPromptBuffer.length() > 512) {
                    host.autoPromptBuffer.delete(0, host.autoPromptBuffer.length() - 512);
                }
            }
            cancelPendingAutoPromptLocked(host);
            final long token = ++host.autoOutputSeq;
            long delayMs = host.shellCommandPort.computePromptDelayMs(host.autoPromptBuffer.toString(), host.activeScriptMode);
            if (delayMs >= 0L) {
                Runnable check = () -> dispatchPendingOptionIfSettled(host, runId, token);
                host.pendingAutoPromptRunnable = check;
                host.mainHandler.postDelayed(check, delayMs);
            }
        }
    }

    static void dispatchPendingOptionIfSettled(CommandShellActivity host, long runId, long expectedToken) {
        final String nextOption;
        synchronized (host.autoPromptLock) {
            if (host.activeRunId != runId || host.userStopped || host.autoOutputSeq != expectedToken || host.autoOptionQueue.isEmpty()) {
                return;
            }
            Process p = host.activeProcess;
            OutputStream os = host.activeStdin;
            if (!host.isProcessRunning || p == null || os == null) {
                return;
            }
            try {
                p.exitValue();
                return;
            } catch (IllegalThreadStateException stillRunning) {
                // Process.isAlive() is only available from Android API 26.
            }
            nextOption = host.autoOptionQueue.poll();
            host.autoPromptBuffer.setLength(0);
            host.autoOutputSeq++;
            host.pendingAutoPromptRunnable = null;
        }
        if (nextOption != null) {
            sendStdinLine(host, nextOption, true);
        }
    }

    static void sendInteractiveInput(CommandShellActivity host, String input) {
        clearAutoPromptState(host);
        sendStdinLine(host, input, false);
    }

    static void sendStdinLine(CommandShellActivity host, String input, boolean autoSelected) {
        final long runId = host.activeRunId;
        final OutputStream os = host.activeStdin;
        if (!host.runState.shouldRun(runId) || os == null) {
            return;
        }
        final String line = input != null ? input : "";
        CommandShellOutputOps.appendOutputLine(host, (autoSelected ? "> [auto] " : "> ") + line);
        host.stdinExecutor.execute(() -> {
            if (!host.runState.shouldRun(runId)) return;
            try {
                os.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                os.flush();
            } catch (IOException e) {
                if (host.isProcessRunning && !host.userStopped) {
                    CommandShellOutputOps.appendOutputLine(host, "[stdin error: " + e.getMessage() + "]");
                }
            }
        });
    }

    static void stopActiveProcess(CommandShellActivity host) {
        final long runId = host.activeRunId;
        if (host.userStopped && host.isProcessRunning) {
            forceDetachRun(host, runId);
            return;
        }
        if (!host.runState.cancel(runId)) {
            if (host.isProcessRunning) forceDetachRun(host, runId);
            return;
        }
        host.userStopped = true;
        clearAutoPromptState(host);
        final Process process = host.activeProcess;
        final OutputStream stdin = host.activeStdin;
        host.stdinExecutor.execute(() -> CommandShellLifecycleOps.closeProcessQuietly(process, stdin));
        host.exitBadgeView.setText(R.string.shell_exit_stopping);
        CommandShellOutputOps.appendOutputLine(host, "[Stop requested by user]");
        host.commandsRv.setVisibility(View.GONE);
        host.suggestionAdapter.setItems(Collections.emptyList());
        CommandShellInputOps.updateCommandBoxState(host, CommandShellInputOps.getEnteredCommand(host));
        host.stopBtn.setEnabled(true);
        CommandShellInputOps.updateQuickButtonsState(host);
        host.mainHandler.postDelayed(() -> {
            if (host.activeRunId == runId && host.isProcessRunning && host.userStopped) {
                forceDetachRun(host, runId);
            }
        }, 1500L);
    }

    static void forceDetachRun(CommandShellActivity host, long runId) {
        if (host.activeRunId != runId || !host.isProcessRunning) return;
        host.userStopped = true;
        clearAutoPromptState(host);
        final OutputStream os = host.activeStdin;
        host.activeStdin = null;
        final Process p = host.activeProcess;
        host.activeProcess = null;
        host.stdinExecutor.execute(() -> CommandShellLifecycleOps.closeProcessQuietly(p, os));
        Integer code = host.runState.finish(runId, TerminalRunState.CANCELLED);
        host.isProcessRunning = false;
        host.ctrlSticky = false;
        host.altSticky = false;
        CommandShellExtToolbarOps.refreshModifierButtons(host);
        host.stopBtn.setEnabled(true);
        ExecutorService oldExecutor = host.executor;
        host.executor = AppExecutors.dedicatedWorker();
        oldExecutor.shutdownNow();
        CommandShellRunBadgeOps.updateExitBadge(host, runId, code != null ? code : TerminalRunState.CANCELLED);
        CommandShellOutputOps.appendOutputLine(host, host.getString(R.string.shell_detached_timeout));
        host.commandsRv.setVisibility(View.GONE);
        host.suggestionAdapter.setItems(Collections.emptyList());
        CommandShellInputOps.updateCommandBoxState(host, CommandShellInputOps.getEnteredCommand(host));
        CommandShellInputOps.updateQuickButtonsState(host);
    }
}
