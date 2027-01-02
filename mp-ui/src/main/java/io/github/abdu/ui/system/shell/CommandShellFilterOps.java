package io.github.abdu.ui.system.shell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Locale;

// CommandShellActivity output filtering, rendering and clipboard copy. Bodies move verbatim from CommandShellActivity.
public final class CommandShellFilterOps {

    private CommandShellFilterOps() {
    }

    static void copyAllOutput(CommandShellActivity host) {
        if (host.filteredLines.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < host.filteredLines.size(); i++) {
            sb.append(host.filteredLines.get(i));
            if (i < host.filteredLines.size() - 1) {
                sb.append('\n');
            }
        }
        ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Shell Output", sb.toString()));
            CommandShellModeOps.feedback(host,  R.string.copied);
        }
    }

    static void clearOutput(CommandShellActivity host) {
        synchronized (host.outputBufferLock) {
            host.pendingOutputQueue.clear();
            host.outputFlushScheduled = false;
        }
        host.mainHandler.removeCallbacks(host.flushOutputRunnable);
        if (host.outputVerticalScroll != null) {
            host.outputVerticalScroll.removeCallbacks(host.scrollToBottomRunnable);
        }
        host.outputLines.clear();
        host.filteredLines.clear();
        host.hasPartialLine = false;
        host.lastCharWasCr = false;
        host.autoFollowOutput = true;
        host.terminalOutputTv.setText("");
        CommandShellScrollOps.scrollOutputToTop(host);
        CommandShellInputOps.updateQuickButtonsState(host);
    }

    static void hideSearchCard(CommandShellActivity host) {
        host.searchWordEdit.setText("");
        host.searchCard.setVisibility(View.GONE);
        filterOutput(host, "");
    }

    static void filterOutput(CommandShellActivity host, String query) {
        host.filteredLines.clear();
        if (TextUtils.isEmpty(query)) {
            host.filteredLines.addAll(host.outputLines);
        } else {
            String lower = query.toLowerCase(Locale.ROOT);
            for (String line : host.outputLines) {
                if (line.toLowerCase(Locale.ROOT).contains(lower)) {
                    host.filteredLines.add(line);
                }
            }
        }
        renderTerminalText(host);
    }

    static void renderTerminalText(CommandShellActivity host) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < host.filteredLines.size(); i++) {
            sb.append(host.filteredLines.get(i));
            if (i < host.filteredLines.size() - 1) {
                sb.append('\n');
            }
        }
        host.terminalOutputTv.setText(sb.toString());
    }
}
