package io.github.abdurazaaqmohammed.ui.system.linux;

import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * One terminal of the terminal screen: its shell, its scrollback and what was typed in it.
 *
 * <p>The state lives here instead of in the screen because the screen may go away and come back:
 * returning to the main app destroys the activity, and a terminal that lived in it lost its shell,
 * its output and the lines its history buttons recall. A session outlives the screen that shows
 * it, so coming back finds the same shell and the same transcript.
 *
 * <p>Every field is touched on the main thread, except {@link #pty} and {@link #opening}, which the
 * opening thread writes before it hands the shell over.
 */
final class CortexTerminalSession {

    /** {@link #exitCode} until the shell ends; a session that is still open has no exit code. */
    static final int NO_EXIT = Integer.MIN_VALUE;

    /** Shown on the tab: the number the terminal was given when it was opened. */
    final int id;

    /** The live shell, or null while it is opening and after it has ended. */
    volatile CortexPtySession pty;

    /** True while a shell is being started, so a second start cannot ask for a second one. */
    volatile boolean opening;

    /** How the shell ended, or {@link #NO_EXIT} while it is still there. */
    volatile int exitCode = NO_EXIT;

    /** Finished lines, oldest first, bounded by {@link CortexTerminalStore#MAX_LINES}. */
    final ArrayDeque<String> lines = new ArrayDeque<>();

    /** The line the shell is still writing; a {@code \r} rewrites it in place. */
    final StringBuilder currentLine = new StringBuilder();

    /** Where the next character lands inside {@link #currentLine}; a carriage return sets it to 0. */
    int cursor;

    /** Lines typed in this terminal, oldest first, recalled by the history buttons. */
    final List<String> history = new ArrayList<>();

    /** Where the history buttons sit: {@code history.size()} means the line being typed. */
    int historyCursor;

    /** Typed lines and keys that arrived before the shell did; they go out in this order. */
    final StringBuilder queuedInput = new StringBuilder();

    /** Output that was read but is not part of the line model yet; folded in on the main thread. */
    final StringBuilder pending = new StringBuilder();

    /** True while a fold is scheduled, so a flooding shell cannot queue one per read. */
    boolean flushPosted;

    /** True while the last submitted line has produced no output yet. */
    boolean awaitingReply;

    /** Bumped per submitted line, so a stale silence report cannot fire. */
    int watchdogToken;

    /** What was typed but not submitted, kept when another tab is selected. */
    String draft = "";

    /** The size this terminal was told it has; a new tab starts at the defaults. */
    int rows;

    int cols;

    CortexTerminalSession(int id, int rows, int cols) {
        this.id = id;
        this.rows = rows;
        this.cols = cols;
    }

    /** True when this terminal has something on screen; used to decide about the first-run hint. */
    boolean hasContent() {
        return !lines.isEmpty() || currentLine.length() > 0;
    }
}
