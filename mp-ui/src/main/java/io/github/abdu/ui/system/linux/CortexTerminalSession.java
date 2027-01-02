package io.github.abdu.ui.system.linux;

import io.github.abdu.domain.system.linux.TerminalTranscript;
import io.github.abdu.feature.system.linux.CortexPtySession;

/** Process-retained terminal binding and screen state. */
final class CortexTerminalSession extends TerminalTranscript {
    volatile CortexPtySession pty;
    boolean opening;
    final StringBuilder queuedInput = new StringBuilder();
    final StringBuilder pending = new StringBuilder();
    boolean flushPosted;
    String draft = "";
    int rows;
    int cols;
    int widthPx;
    int heightPx;

    CortexTerminalSession(int rows, int cols) {
        this.rows = rows;
        this.cols = cols;
    }
}
