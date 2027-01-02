package io.github.abdu.ui.system.shell;

// CommandShellActivity output buffering, filtering, batch rendering and log export. Bodies move verbatim from CommandShellActivity.

import android.os.Environment;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class CommandShellOutputOps {

    private CommandShellOutputOps() {}

    static void appendOutputLine(CommandShellActivity host, String line) {
        enqueueOutput(host, CommandShellActivity.OutputKind.LINE, line == null ? "" : line);
    }

    static void appendStderrChunk(CommandShellActivity host, String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        enqueueOutput(host, CommandShellActivity.OutputKind.STDERR_CHUNK, chunk);
    }

    static void appendOutputChunk(CommandShellActivity host, String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        enqueueOutput(host, CommandShellActivity.OutputKind.STDOUT_CHUNK, chunk);
    }

    static void enqueueOutput(CommandShellActivity host, CommandShellActivity.OutputKind kind, String text) {
        if (host.isFinishing() || host.isDestroyed()) return;
        synchronized (host.outputBufferLock) {
            host.pendingOutputQueue.addLast(new CommandShellActivity.PendingOutput(kind, text));
            if (!host.outputFlushScheduled) {
                host.outputFlushScheduled = true;
                long elapsed = SystemClock.uptimeMillis() - host.lastOutputFlushUptimeMs;
                long delay = elapsed >= host.OUTPUT_FLUSH_INTERVAL_MS ? 0L : (host.OUTPUT_FLUSH_INTERVAL_MS - elapsed);
                if (delay == 0L) {
                    host.mainHandler.post(host.flushOutputRunnable);
                } else {
                    host.mainHandler.postDelayed(host.flushOutputRunnable, delay);
                }
            }
        }
    }

    static void flushPendingOutputOnUi(CommandShellActivity host) {
        List<CommandShellActivity.PendingOutput> batch;
        synchronized (host.outputBufferLock) {
            host.outputFlushScheduled = false;
            host.mainHandler.removeCallbacks(host.flushOutputRunnable);
            host.lastOutputFlushUptimeMs = SystemClock.uptimeMillis();
            if (host.pendingOutputQueue.isEmpty()) return;
            batch = new ArrayList<>(host.pendingOutputQueue);
            host.pendingOutputQueue.clear();
        }
        if (host.isFinishing() || host.isDestroyed() || host.terminalOutputTv == null) return;

        // Clear stale TextView focus before appending so NestedScrollView won't snap back to cursor offset 0.
        if (host.terminalOutputTv.isFocused() && !host.terminalOutputTv.hasSelection()) {
            host.terminalOutputTv.clearFocus();
        }

        boolean hadRenderedLines = !host.filteredLines.isEmpty();
        String query = currentSearchQuery(host);
        StringBuilder batchAppend = new StringBuilder();
        boolean[] needFullRender = {false};

        for (CommandShellActivity.PendingOutput item : batch) {
            switch (item.kind) {
                case LINE -> {
                    host.hasPartialLine = false;
                    host.lastCharWasCr = false;
                    appendNewLineToBatch(host, item.text, query, batchAppend);
                }
                case STDERR_CHUNK -> {
                    host.hasPartialLine = false;
                    host.lastCharWasCr = false;
                    String normalized = item.text.replace("\r\n", "\n").replace('\r', '\n');
                    String[] parts = normalized.split("\n", -1);
                    for (int i = 0; i < parts.length; i++) {
                        if (i == parts.length - 1 && parts[i].isEmpty()) break;
                        appendNewLineToBatch(host, "[stderr] " + parts[i], query, batchAppend);
                    }
                }
                case STDOUT_CHUNK -> {
                    String chunk = item.text;
                    int start = 0;
                    for (int i = 0; i < chunk.length(); i++) {
                        char ch = chunk.charAt(i);
                        if (ch == '\r') {
                            if (i > start) {
                                appendSegmentToBatch(host, chunk.substring(start, i), query, batchAppend, needFullRender);
                            }
                            flushPartialLineToBatch(host, query, batchAppend);
                            host.lastCharWasCr = true;
                            start = i + 1;
                        } else if (ch == '\n') {
                            if (host.lastCharWasCr && i == start) {
                                host.lastCharWasCr = false;
                                start = i + 1;
                                continue;
                            }
                            host.lastCharWasCr = false;
                            if (i > start) {
                                appendSegmentToBatch(host, chunk.substring(start, i), query, batchAppend, needFullRender);
                            }
                            flushPartialLineToBatch(host, query, batchAppend);
                            start = i + 1;
                        } else {
                            host.lastCharWasCr = false;
                        }
                    }
                    if (start < chunk.length()) {
                        appendSegmentToBatch(host, chunk.substring(start), query, batchAppend, needFullRender);
                    }
                }
            }
        }

        if (needFullRender[0]) {
            CommandShellFilterOps.filterOutput(host, query);
        } else if (batchAppend.length() > 0) {
            if (!hadRenderedLines) {
                host.terminalOutputTv.setText(batchAppend);
            } else {
                host.terminalOutputTv.append(batchAppend);
            }
        }

        CommandShellInputOps.updateQuickButtonsState(host);
        if (host.autoFollowOutput && host.outputVerticalScroll != null) {
            host.outputVerticalScroll.removeCallbacks(host.scrollToBottomRunnable);
            host.outputVerticalScroll.post(host.scrollToBottomRunnable);
        }
    }

    static String currentSearchQuery(CommandShellActivity host) {
        if (host.searchCard.getVisibility() != View.VISIBLE || host.searchWordEdit.getText() == null) return "";
        return host.searchWordEdit.getText().toString().trim();
    }

    static boolean matchesCurrentFilter(CommandShellActivity host, String line, String query) {
        return TextUtils.isEmpty(query)
                || line.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    static void appendNewLineToBatch(CommandShellActivity host, String line, String query, StringBuilder batchAppend) {
        host.outputLines.add(line);
        if (matchesCurrentFilter(host, line, query)) {
            boolean isFirst = host.filteredLines.isEmpty();
            host.filteredLines.add(line);
            if (!isFirst) batchAppend.append('\n');
            batchAppend.append(line);
        }
    }

    static void appendSegmentToBatch(CommandShellActivity host, String seg, String query, StringBuilder batchAppend, boolean[] needFullRender) {
        if (!host.hasPartialLine) {
            appendNewLineToBatch(host, seg, query, batchAppend);
            host.hasPartialLine = true;
            return;
        }
        int lastIdx = host.outputLines.size() - 1;
        String updated = (lastIdx >= 0 ? host.outputLines.get(lastIdx) : "") + seg;
        if (lastIdx >= 0) {
            host.outputLines.set(lastIdx, updated);
        } else {
            host.outputLines.add(updated);
        }
        if (TextUtils.isEmpty(query)) {
            if (!host.filteredLines.isEmpty()) {
                host.filteredLines.set(host.filteredLines.size() - 1, updated);
            } else {
                host.filteredLines.add(updated);
            }
            batchAppend.append(seg);
        } else {
            needFullRender[0] = true;
        }
    }

    static void flushPartialLineToBatch(CommandShellActivity host, String query, StringBuilder batchAppend) {
        if (!host.hasPartialLine) {
            appendNewLineToBatch(host, "", query, batchAppend);
        } else {
            host.hasPartialLine = false;
        }
    }

    static void saveOutputLog(CommandShellActivity host) {
        try {
            File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            String time = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File logFile = new File(downloadDir, "shell_output_" + time + ".txt");
            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                for (String line : host.outputLines) {
                    fos.write((line + "\n").getBytes());
                }
            }
            CommandShellModeOps.feedback(host, host.getString(R.string.logcat_saved_to, logFile.getAbsolutePath()));
        } catch (Exception e) {
            CommandShellModeOps.feedback(host, host.getString(R.string.shell_log_save_failed, e.getMessage()));
        }
    }
}
