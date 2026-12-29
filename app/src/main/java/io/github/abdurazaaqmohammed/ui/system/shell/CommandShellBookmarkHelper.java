package io.github.abdurazaaqmohammed.ui.system.shell;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.Collections;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Same-package extraction target for CommandShellActivity bodies.
 * Methods keep the original bodies; members arrive through the host.
 */
final class CommandShellBookmarkHelper {

    private CommandShellBookmarkHelper() {
    }

    static void launchCommandAfterGuard(final CommandShellActivity host, String cmd, String nativeCmd, String executionCwd) {
        if (host.isProcessRunning) {
            return;
        }
        if (!host.historyList.contains(cmd)) {
            host.historyList.add(cmd);
            host.saveHistory();
        }
        host.historyBrowseIdx = -1;
        host.ctrlSticky = false;
        host.altSticky = false;
        host.refreshModifierButtons();
        host.suppressingTextWatch = true;
        host.commandEdit.setText("");
        host.suppressingTextWatch = false;
        host.updateQuickButtonsState();

        host.autoFollowOutput = true;
        host.appendOutputLine("$ " + cmd);
        if (!nativeCmd.equals(cmd)) {
            host.appendOutputLine("[Auto-translated] > " + nativeCmd);
        }

        host.userStopped = false;
        host.isProcessRunning = true;
        final long runId = host.runState.start();
        host.activeRunId = runId;
        host.stopBtn.setEnabled(true);
        host.exitBadgeView.setText(R.string.shell_exit_running);
        host.exitBadgeView.setTextColor(MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurface, 0xFF888888));
        host.updateCommandBoxState(host.getEnteredCommand());

        host.executor.execute(() -> {
            Integer processExitCode = null;
            try {
                if (!host.runState.shouldRun(runId)) return;
                ShellScriptLaunchPlan plan = host.shellCommandPort.planCommand(nativeCmd);
                host.configureAutoPromptState(runId, plan);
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
                boolean dhizukuReady = host.isDhizukuChannelEnabled()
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
                    host.appendOutputLine(host.getString(R.string.sh_root_unavailable));
                    return;
                }
                if (useRoot) {
                    if (!rootAvailable && !rootMode) {
                        host.appendOutputLine(host.getString(R.string.sh_root_unavailable));
                        return;
                    }
                    processExitCode = host.executeRootProcess(execCmd);
                } else if (useDhizuku) {
                    // Dhizuku session: exec-only (no interactive process
                    // pipes over the device-owner binder), so run through
                    // the Dhizuku-backed shell session with a non-streaming
                    // execute; long-running interactive programs are not
                    // supported in this channel.
                    processExitCode = host.executeDhizukuCommand(execCmd);
                } else if (useShizuku) {
                    processExitCode = host.executeShizukuCommand(execCmd);
                } else {
                    processExitCode = host.executeStandardProcess(execCmd);
                }
            } catch (Exception e) {
                if (!host.userStopped && host.activeRunId == runId) {
                    host.appendOutputLine("Error: " + e.getMessage());
                }
            } finally {
                host.clearAutoPromptState();
                host.closeActiveProcessQuietly();
                final Integer exitCode = host.runState.finish(runId, processExitCode);
                host.mainHandler.post(() -> {
                    if (host.activeRunId != runId) return;
                    host.isProcessRunning = false;
                    host.ctrlSticky = false;
                    host.altSticky = false;
                    host.refreshModifierButtons();
                    host.stopBtn.setEnabled(true);
                    if (exitCode != null) host.updateExitBadge(runId, exitCode);
                    host.commandsRv.setVisibility(View.GONE);
                    host.suggestionAdapter.setItems(Collections.emptyList());
                    host.updateCommandBoxState(host.getEnteredCommand());
                    host.commandsRv.setVisibility(View.GONE);
                    host.flushPendingOutputOnUi();
                    host.updateQuickButtonsState();
                    if (host.autoFollowOutput && host.outputVerticalScroll != null) {
                        host.outputVerticalScroll.removeCallbacks(host.scrollToBottomRunnable);
                        host.outputVerticalScroll.post(host.scrollToBottomRunnable);
                    }
                });
            }
        });
    }

    static void showModeDialog(final CommandShellActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        int padH = host.dp(24);
        int padTop = host.dp(16);
        int padBottom = host.dp(4);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padTop, padH, padBottom);

        TextView statusTv = new TextView(dialogContext);
        statusTv.setText(host.buildStatusMessage());
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        container.addView(statusTv);

        MaterialSwitch rootSwitch = new MaterialSwitch(dialogContext);
        rootSwitch.setText(R.string.shell_run_as_root);
        rootSwitch.setChecked(Boolean.TRUE.equals(host.runAsRootOverride)
                || (host.runAsRootOverride == null && PrivilegeManager.Root.isRootMode(host)));
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rootLp.topMargin = host.dp(12);
        rootSwitch.setLayoutParams(rootLp);
        rootSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            host.runAsRootOverride = isChecked;
            host.prefs.edit().putBoolean(CommandShellActivity.KEY_RUN_AS_ROOT, isChecked).apply();
            statusTv.setText(host.buildStatusMessage());
        });
        container.addView(rootSwitch);

        MaterialSwitch wrapSwitch = new MaterialSwitch(dialogContext);
        wrapSwitch.setText(R.string.word_wrap);
        wrapSwitch.setChecked(host.wordWrap);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.topMargin = host.dp(12);
        wrapSwitch.setLayoutParams(switchLp);
        wrapSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            host.wordWrap = isChecked;
            host.prefs.edit().putBoolean(CommandShellActivity.KEY_WORD_WRAP, host.wordWrap).apply();
            host.applyWordWrap();
        });
        container.addView(wrapSwitch);

        DialogUtil.showHorizontal(builder
                .setTitle(R.string.command_shell)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null));
    }
}
