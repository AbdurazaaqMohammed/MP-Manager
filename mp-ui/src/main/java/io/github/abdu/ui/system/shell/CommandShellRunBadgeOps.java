// CommandShellActivity run exit badge display. Bodies move verbatim from CommandShellActivity.
package io.github.abdu.ui.system.shell;

import com.google.android.material.color.MaterialColors;

public final class CommandShellRunBadgeOps {
    private CommandShellRunBadgeOps() {}

    public static void updateExitBadge(CommandShellActivity host, long runId, int code) {
        host.mainHandler.post(() -> {
            if (host.exitBadgeView == null || host.activeRunId != runId) return;
            host.exitBadgeView.setText(host.shellCommandPort.formatExitBadge(code));
            int color = code == 0
                    ? MaterialColors.getColor(host, com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32)
                    : MaterialColors.getColor(host, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
            host.exitBadgeView.setTextColor(color);
        });
    }
}
