// CommandShellActivity Termux dispatch flow. Bodies move verbatim from CommandShellActivity.
package io.github.abdu.ui.system.shell;

import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class CommandShellTermuxOps {
    private CommandShellTermuxOps() {}

    public static void openTermuxWithCommand(CommandShellActivity host) {
        try {
            host.getPackageManager().getPackageInfo(host.shellCommandPort.termuxPackageName(), 0);
        } catch (Exception e) {
            CommandShellModeOps.feedback(host, R.string.shell_termux_not_installed);
            return;
        }
        String cmd = CommandShellInputOps.getEnteredCommand(host);
        ShellSafetyGateDialog.confirmExecution(host, cmd, host.currentDirectoryPath,
                () -> checkPermAndDispatchTermux(host, cmd));
    }

    public static void checkPermAndDispatchTermux(CommandShellActivity host, String cmd) {
        if (ContextCompat.checkSelfPermission(host, "com.termux.permission.RUN_COMMAND")
                != PackageManager.PERMISSION_GRANTED) {
            host.pendingTermuxCommand = cmd;
            ActivityCompat.requestPermissions(host,
                    new String[]{"com.termux.permission.RUN_COMMAND"},
                    host.REQUEST_CODE_TERMUX_PERMISSION);
            CommandShellModeOps.feedback(host, R.string.shell_termux_permission_requested);
            return;
        }
        dispatchTermuxCommand(host, cmd);
    }

    public static void dispatchTermuxCommand(CommandShellActivity host, String cmd) {
        String workdir = "/data/data/com.termux/files/home";
        if (host.currentDirectoryPath != null
                && (host.currentDirectoryPath.equals("/sdcard")
                || host.currentDirectoryPath.startsWith("/sdcard/")
                || host.currentDirectoryPath.startsWith("/storage/"))) {
            workdir = host.currentDirectoryPath;
        }
        Intent intent = new Intent(host.shellCommandPort.termuxRunCommandAction());
        intent.setClassName(host.shellCommandPort.termuxPackageName(), host.shellCommandPort.termuxRunCommandService());
        intent.putExtra("com.termux.RUN_COMMAND_PATH", host.shellCommandPort.termuxBashPath());
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", host.shellCommandPort.buildTermuxArguments(cmd));
        intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", workdir);
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", false);
        try {
            ContextCompat.startForegroundService(host, intent);
            CommandShellModeOps.feedback(host, R.string.shell_termux_dispatched);
        } catch (Exception ex) {
            CommandShellModeOps.feedback(host, host.getString(R.string.shell_termux_error, ex.getMessage()));
        }
    }
}
