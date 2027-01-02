package io.github.abdu.ui.system.shell;

import android.view.View;

import com.google.android.material.color.MaterialColors;

import io.github.abdu.domain.tools.shell.CommandLineRules;
import io.github.abdu.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Collections;

// CommandShellActivity command translation, guard and launch flow. Bodies move verbatim from CommandShellActivity.
public final class CommandShellLaunchOps {

    private CommandShellLaunchOps() {
    }

    static String translateToDeviceShell(String rawCommand) {
        return CommandLineRules.defaultInstance.translateToDeviceShell(rawCommand);
    }

    static void executeCommand(CommandShellActivity host, String cmd) {
        if (!host.singleFlight.beginIfIdle(host.isProcessRunning)) {
            return;
        }
        host.commandsRv.setVisibility(View.GONE);
        host.suggestionAdapter.setItems(Collections.emptyList());

        final String nativeCmd = translateToDeviceShell(cmd);
        final String executionCwd = host.currentDirectoryPath;
        ShellSafetyGateDialog.confirmExecution(host, nativeCmd, executionCwd,
                () -> {
                    host.singleFlight.onConfirmationAccepted();
                    launchCommandAfterGuard(host, cmd, nativeCmd, executionCwd);
                },
                () -> host.singleFlight.onConfirmationRejected());
    }

    static void launchCommandAfterGuard(CommandShellActivity host, String cmd, String nativeCmd, String executionCwd) {
        if (host.isProcessRunning) {
            return;
        }
        if (!host.historyList.contains(cmd)) {
            host.historyList.add(cmd);
            CommandShellStoreOps.saveHistory(host);
        }
        host.historyBrowseIdx = -1;
        host.ctrlSticky = false;
        host.altSticky = false;
        CommandShellExtToolbarOps.refreshModifierButtons(host);
        host.suppressingTextWatch = true;
        host.commandEdit.setText("");
        host.suppressingTextWatch = false;
        CommandShellInputOps.updateQuickButtonsState(host);

        host.autoFollowOutput = true;
        CommandShellOutputOps.appendOutputLine(host, "$ " + cmd);
        if (!nativeCmd.equals(cmd)) {
            CommandShellOutputOps.appendOutputLine(host, "[Auto-translated] > " + nativeCmd);
        }

        host.userStopped = false;
        host.isProcessRunning = true;
        final long runId = host.runState.start();
        host.activeRunId = runId;
        host.stopBtn.setEnabled(true);
        host.exitBadgeView.setText(R.string.shell_exit_running);
        host.exitBadgeView.setTextColor(MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurface, 0xFF888888));
        CommandShellInputOps.updateCommandBoxState(host, CommandShellInputOps.getEnteredCommand(host));

        host.executor.execute(() -> {
            Integer processExitCode = null;
            try {
                if (!host.runState.shouldRun(runId)) return;
                ShellScriptLaunchPlan plan = host.shellCommandPort.planCommand(nativeCmd);
                CommandShellStdinOps.configureAutoPromptState(host, runId, plan);
                // Fail closed if the audited directory is unavailable in this backend.
                final String execCmd = host.shellCommandPort.inDirectory(plan.commandToRun, executionCwd);

                // Priority resolution (ROOT > DHIZUKU > SHIZUKU > standard),
                // consistent with AppOpsEngine: each channel serves only
                // when enabled AND currently available, and an enabled-but-
                // unavailable channel falls through to the next priority
                // instead of being negated away by every other channel's
                // state. Probes run only for channels that can still win
                // (root su is probed when its channel is on, or when this
                // shell was explicitly opened run-as-root). An explicit
                // run-as-root intent keeps its fail-closed behavior below;
                // an explicit non-root intent skips only root.
                // An explicit intent wins over the saved shell toggle. When no
                // intent was given: an unset toggle follows the global mode;
                // true forces root (failing closed if unavailable); false skips
                // root and falls through Dhizuku -> Shizuku -> standard sh.
                boolean rootMode = PrivilegeManager.Root.isRootMode(host);
                boolean explicitRootToggle = host.intentRunAsRoot == null && Boolean.TRUE.equals(host.runAsRootOverride);
                boolean explicitNonRootToggle = host.intentRunAsRoot == null && Boolean.FALSE.equals(host.runAsRootOverride);
                boolean rootAvailable = (rootMode || Boolean.TRUE.equals(host.intentRunAsRoot) || explicitRootToggle)
                        && PrivilegeManager.Root.isRootAvailable(host);
                boolean shizukuMode = PrivilegeManager.Root.isShizukuMode(host);
                boolean dhizukuReady = CommandShellModeOps.isDhizukuChannelEnabled(host)
                        && PrivilegeManager.Dhizuku.isPermissionGranted(host);
                boolean useRoot;
                boolean useDhizuku = false;
                boolean useShizuku = false;
                boolean rootToggleError = false;
                if (Boolean.TRUE.equals(host.intentRunAsRoot)) {
                    useRoot = true;
                } else if (explicitRootToggle) {
                    useRoot = true;
                    rootToggleError = !rootAvailable;
                } else if (!explicitNonRootToggle && host.intentRunAsRoot == null && rootMode && rootAvailable) {
                    useRoot = true;
                } else if (dhizukuReady) {
                    useRoot = false;
                    useDhizuku = true;
                } else if (shizukuMode && PrivilegeManager.Shizuku.ready()) {
                    useRoot = false;
                    useShizuku = true;
                } else {
                    useRoot = false;
                }
                if (!host.runState.shouldRun(runId)) return;
                if (rootToggleError) {
                    CommandShellOutputOps.appendOutputLine(host, host.getString(R.string.sh_root_unavailable));
                    return;
                }
                if (useRoot) {
                    if (!rootAvailable && !rootMode) {
                        CommandShellOutputOps.appendOutputLine(host, host.getString(R.string.sh_root_unavailable));
                        return;
                    }
                    processExitCode = CommandShellProcessOps.executeRootProcess(host, execCmd);
                } else if (useDhizuku) {
                    // Dhizuku session: exec-only (no interactive process
                    // pipes over the device-owner binder), so run through
                    // the Dhizuku-backed shell session with a non-streaming
                    // execute; long-running interactive programs are not
                    // supported in this channel.
                    processExitCode = CommandShellProcessOps.executeDhizukuCommand(host, execCmd);
                } else if (useShizuku) {
                    processExitCode = CommandShellProcessOps.executeShizukuCommand(host, execCmd);
                } else {
                    processExitCode = CommandShellProcessOps.executeStandardProcess(host, execCmd);
                }
            } catch (Exception e) {
                if (!host.userStopped && host.activeRunId == runId) {
                    CommandShellOutputOps.appendOutputLine(host, "Error: " + e.getMessage());
                }
            } finally {
                CommandShellStdinOps.clearAutoPromptState(host);
                CommandShellLifecycleOps.closeActiveProcessQuietly(host);
                final Integer exitCode = host.runState.finish(runId, processExitCode);
                host.mainHandler.post(() -> {
                    if (host.activeRunId != runId) return;
                    host.isProcessRunning = false;
                    host.ctrlSticky = false;
                    host.altSticky = false;
                    CommandShellExtToolbarOps.refreshModifierButtons(host);
                    host.stopBtn.setEnabled(true);
                    if (exitCode != null) CommandShellRunBadgeOps.updateExitBadge(host, runId, exitCode);
                    host.commandsRv.setVisibility(View.GONE);
                    host.suggestionAdapter.setItems(Collections.emptyList());
                    CommandShellInputOps.updateCommandBoxState(host, CommandShellInputOps.getEnteredCommand(host));
                    host.commandsRv.setVisibility(View.GONE);
                    CommandShellOutputOps.flushPendingOutputOnUi(host);
                    CommandShellInputOps.updateQuickButtonsState(host);
                    if (host.autoFollowOutput && host.outputVerticalScroll != null) {
                        host.outputVerticalScroll.removeCallbacks(host.scrollToBottomRunnable);
                        host.outputVerticalScroll.post(host.scrollToBottomRunnable);
                    }
                });
            }
        });
    }
}
