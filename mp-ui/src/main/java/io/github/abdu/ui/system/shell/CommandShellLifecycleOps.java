package io.github.abdu.ui.system.shell;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;

import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

// CommandShellActivity creation flow and child process teardown. Bodies move verbatim from CommandShellActivity.
public final class CommandShellLifecycleOps {

    private CommandShellLifecycleOps() {
    }

    static void closeActiveProcessQuietly(CommandShellActivity host) {
        CommandShellStdinOps.clearAutoPromptState(host);
        OutputStream os = host.activeStdin;
        host.activeStdin = null;
        Process p = host.activeProcess;
        host.activeProcess = null;
        closeProcessQuietly(p, os);
    }

    static void closeProcessQuietly(Process p, OutputStream os) {
        if (os != null) {
            try { os.close(); } catch (Throwable ignored) {}
        }
        if (p != null) {
            try { p.getInputStream().close(); } catch (Throwable ignored) {}
            try { p.getErrorStream().close(); } catch (Throwable ignored) {}
            try {
                p.destroy();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !p.waitFor(250, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try { p.destroyForcibly(); } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try { p.destroyForcibly(); } catch (Throwable ignored2) {}
                }
            }
        }
    }

    static void onCreate(CommandShellActivity host, Bundle savedInstanceState) {
        host.setContentView(R.layout.activity_command_shell);

        host.prefs = UiPortsPrefs.uiStore().open(host.PREF_NAME);
        host.wordWrap = host.prefs.getBoolean(host.KEY_WORD_WRAP, false);
        host.runAsRootOverride = host.prefs.contains(host.KEY_RUN_AS_ROOT)
                ? host.prefs.getBoolean(host.KEY_RUN_AS_ROOT, false)
                : null;
        CommandShellStoreOps.loadBookmarksAndHistory(host);

        CommandShellViewInitOps.initViews(host);
        CommandShellExtToolbarOps.setupExtendedTerminalToolbar(host);
        CommandShellViewInitOps.setupTabs(host);
        CommandShellInputOps.setupShellActions(host);
        CommandShellFilesOps.setupFilesTab(host);

        Intent intent = host.getIntent();
        if (intent != null) {
            if (intent.hasExtra("run_as_root")) {
                host.intentRunAsRoot = intent.getBooleanExtra("run_as_root", false);
            }
            if (intent.hasExtra("script_path")) {
                String scriptPath = intent.getStringExtra("script_path");
                if (scriptPath != null && !scriptPath.trim().isEmpty()) {
                    host.commandEdit.setText("sh " + host.shellCommandPort.quoteShellArg(scriptPath.trim()));
                    host.commandEdit.setSelection(host.commandEdit.getText().length());
                }
            }
        }

        host.getOnBackPressedDispatcher().addCallback(host, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (host.searchCard.getVisibility() == View.VISIBLE) {
                    CommandShellFilterOps.hideSearchCard(host);
                    return;
                }
                if (host.isProcessRunning) {
                    final boolean alreadyStopped = host.userStopped;
                    DialogUtil.showStyled(BaseDialog.builder(host)
                            .setTitle(R.string.command_shell)
                            .setMessage(R.string.shell_stop_confirm)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.yes, (d, w) -> {
                                if (alreadyStopped) {
                                    CommandShellStdinOps.forceDetachRun(host, host.activeRunId);
                                    host.finish();
                                } else {
                                    CommandShellStdinOps.stopActiveProcess(host);
                                }
                            }));
                    return;
                }
                host.finish();
            }
        });
    }
}
