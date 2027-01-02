package io.github.abdu.ui.system.shell;

// CommandShellActivity terminal output scrolling. Bodies move verbatim from CommandShellActivity.

import android.view.View;

public final class CommandShellScrollOps {

    private CommandShellScrollOps() {}

    static int getOutputMaxScrollY(CommandShellActivity host) {
        if (host.outputVerticalScroll == null || host.outputVerticalScroll.getChildCount() == 0) return 0;
        View child = host.outputVerticalScroll.getChildAt(0);
        return Math.max(0, child.getHeight()
                + host.outputVerticalScroll.getPaddingTop()
                + host.outputVerticalScroll.getPaddingBottom()
                - host.outputVerticalScroll.getHeight());
    }

    static boolean isOutputNearBottom(CommandShellActivity host) {
        if (host.outputVerticalScroll == null || host.outputVerticalScroll.getChildCount() == 0) return true;
        return host.outputVerticalScroll.getScrollY() >= getOutputMaxScrollY(host) - CommandShellModeOps.dp(host, 32);
    }

    static void scrollOutputToBottomImmediate(CommandShellActivity host) {
        if (host.outputVerticalScroll == null || host.outputVerticalScroll.getChildCount() == 0) return;
        if (host.terminalOutputTv != null && host.terminalOutputTv.hasSelection()) return;
        // Direct scrollTo avoids NestedScrollView.fullScroll focus-stealing, which jumps to y=0 on relayout.
        int bottom = getOutputMaxScrollY(host);
        host.programmaticScroll = true;
        try {
            host.outputVerticalScroll.scrollTo(0, bottom);
        } finally {
            host.programmaticScroll = false;
        }
    }

    static void scrollOutputToTop(CommandShellActivity host) {
        host.programmaticScroll = true;
        try {
            if (host.outputVerticalScroll != null) host.outputVerticalScroll.scrollTo(0, 0);
            if (host.outputHorizontalScroll != null) host.outputHorizontalScroll.scrollTo(0, 0);
        } finally {
            host.programmaticScroll = false;
        }
    }

    static void scrollOutputByPage(CommandShellActivity host, int direction) {
        if (host.outputVerticalScroll == null) return;
        int step = Math.max(CommandShellModeOps.dp(host, 120), (int) (host.outputVerticalScroll.getHeight() * 0.85f));
        int target = Math.max(0, Math.min(getOutputMaxScrollY(host), host.outputVerticalScroll.getScrollY() + direction * step));
        host.programmaticScroll = true;
        try {
            host.outputVerticalScroll.scrollTo(0, target);
        } finally {
            host.programmaticScroll = false;
        }
        host.autoFollowOutput = isOutputNearBottom(host);
    }
}
