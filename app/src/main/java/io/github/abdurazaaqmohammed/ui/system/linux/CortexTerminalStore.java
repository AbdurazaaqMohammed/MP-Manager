package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.Context;
import android.os.Handler;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripper;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * The terminal sessions of the app, kept for the life of the process.
 *
 * <p>A shell belongs to the terminal, not to the screen that shows it: the screen is destroyed
 * whenever the user returns to the main app or rotates the device, and a shell that died with it
 * lost everything that was running. This store holds the sessions, their shells and their
 * scrollback, so the screen can attach, show them and let go of them without ending anything.
 *
 * <p>Only one screen is attached at a time. Nothing is rendered while none is: the output keeps
 * being folded into the line model, so a session that was away comes back with its transcript
 * up to date and no work was spent on a view nobody was looking at.
 *
 * <p>Writes go through a single thread: a tab, an Escape and a pasted line all write to the same
 * terminal, and a shared pool would let them overtake each other and garble the line the shell
 * receives. Opening a shell goes through that thread as well, so two terminals cannot set the
 * runtime up at the same time.
 */
final class CortexTerminalStore {

    /** Told when the screen has something new to show; both are called on the main thread. */
    interface Observer {

        /** A terminal was opened, closed, switched to, or its shell ended. */
        void onActiveChanged();

        /** Output was folded into the line model of the shown terminal. */
        void onOutputReady();
    }

    /** Terminals the tab bar may hold: beyond this a chip row stops being usable. */
    static final int MAX_SESSIONS = 4;

    /** Lines kept per terminal; a command that floods output must not exhaust memory. */
    static final int MAX_LINES = 4000;

    /** Lines a terminal remembers for its history buttons. */
    static final int MAX_HISTORY = 100;

    /** The size a new terminal starts at, until the screen that shows it has been measured. */
    static final int DEFAULT_ROWS = 24;
    static final int DEFAULT_COLS = 80;

    /** Output is folded into the line model at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 60L;

    /** A shell flooding the screen is folded less often, which caps the work per second. */
    private static final long FLUSH_BUSY_MS = 180L;

    /** Pending characters above this mean the shell is flooding. */
    private static final int BUSY_CHARS = 4000;

    /** How long a submitted line may stay unanswered before the screen says so. */
    private static final long SILENCE_MS = 1500L;

    /** Where a tab stops, in characters, which is the width the terminal itself uses. */
    private static final int TAB_WIDTH = 8;

    /**
     * Longest single line held: a binary file read without a newline must not grow in memory for
     * ever, and nothing a terminal can show is that long.
     */
    private static final int MAX_CELL_CHARS = 4000;

    private static final CortexTerminalStore INSTANCE = new CortexTerminalStore();

    static CortexTerminalStore get() {
        return INSTANCE;
    }

    private final List<CortexTerminalSession> sessions = new ArrayList<>();

    /** One thread for everything written to a terminal, and for opening them. */
    private final ExecutorService writes = AppExecutors.dedicatedWorker();

    private final Handler main = AppExecutors.mainHandler();

    /** The terminal whose transcript the attached screen shows. */
    private int activeIndex = -1;

    /** Number given to the next terminal, so tabs are told apart for the life of the process. */
    private int nextId = 1;

    /** The application context, held so a session can be opened with no screen attached. */
    @Nullable
    private Context context;

    @Nullable
    private Observer observer;

    private CortexTerminalStore() {
    }

    /** Binds the screen that shows the terminals; its context is what a shell is opened with. */
    void attach(Context source, Observer target) {
        context = source.getApplicationContext();
        observer = target;
    }

    /** Lets go of a screen that is going away; the sessions and their shells stay. */
    void detach(@Nullable Observer target) {
        if (target == null || observer == target) {
            observer = null;
        }
    }

    List<CortexTerminalSession> sessions() {
        return new ArrayList<>(sessions);
    }

    int sessionCount() {
        return sessions.size();
    }

    @Nullable
    CortexTerminalSession active() {
        return activeIndex >= 0 && activeIndex < sessions.size() ? sessions.get(activeIndex) : null;
    }

    /** True when a shell can exist at all: the device, the libraries and the rootfs are there. */
    boolean available() {
        Context source = context;
        return source != null
                && CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(source)
                && CortexRuntime.isRootfsInstalled(source);
    }

    /** Adds a terminal and selects it; null when the tab bar is full. */
    @Nullable
    CortexTerminalSession newSession() {
        if (sessions.size() >= MAX_SESSIONS) {
            return null;
        }
        CortexTerminalSession created =
                new CortexTerminalSession(nextId++, DEFAULT_ROWS, DEFAULT_COLS);
        sessions.add(created);
        activeIndex = sessions.size() - 1;
        notifyActive();
        return created;
    }

    /** Shows another terminal's transcript. */
    void activate(CortexTerminalSession target) {
        int index = sessions.indexOf(target);
        if (index < 0 || index == activeIndex) {
            return;
        }
        activeIndex = index;
        notifyActive();
    }

    /**
     * Ends a terminal: its process group is killed, which is what closing its tab means.
     *
     * @return true while terminals are left, false when the screen has nothing left to show
     */
    boolean closeSession(CortexTerminalSession target) {
        int index = sessions.indexOf(target);
        if (index < 0) {
            return !sessions.isEmpty();
        }
        sessions.remove(index);
        terminate(target);
        if (sessions.isEmpty()) {
            activeIndex = -1;
            notifyActive();
            return false;
        }
        if (index < activeIndex) {
            activeIndex--;
        }
        if (activeIndex >= sessions.size()) {
            activeIndex = sessions.size() - 1;
        }
        notifyActive();
        return true;
    }

    /** Starts the shell of a terminal, unless it already has one or cannot have one yet. */
    void open(CortexTerminalSession target) {
        if (target.pty != null || target.opening || !sessions.contains(target)) {
            return;
        }
        final Context source = context;
        if (source == null || !available()) {
            return;
        }
        target.opening = true;
        notifyActive();
        // Starting a program in the rootfs touches the file system: never on the main thread.
        writes.execute(() -> {
            CortexPtySession opened = null;
            String failure = null;
            try {
                opened = CortexPtySession.open(
                        source, target.rows, target.cols, 0, 0, listenerFor(target));
            } catch (Throwable error) {
                // Not only IOException: a missing library fails as an Error, and an uncaught one
                // left the terminal opening forever.
                failure = error.getMessage() == null ? error.toString() : error.getMessage();
            }
            final CortexPtySession session = opened;
            final String reason = failure;
            main.post(() -> opened(target, session, reason));
        });
    }

    /**
     * Takes what a shell was opened into. Runs on the main thread so that the shell cannot report
     * its exit before the terminal points at it.
     */
    private void opened(
            CortexTerminalSession target, @Nullable CortexPtySession opened, @Nullable String failure) {
        target.opening = false;
        if (!sessions.contains(target)) {
            // Closed while it was opening: the read has to run once for the terminal to release.
            if (opened != null) {
                writes.execute(() -> {
                    opened.start();
                    opened.close();
                });
            }
            notifyActive();
            return;
        }
        if (opened == null) {
            append(target, "\n[" + (failure == null ? "" : failure) + "]\n");
            notifyActive();
            return;
        }
        target.pty = opened;
        target.exitCode = CortexTerminalSession.NO_EXIT;
        // Started once this field points at it: the exit it reports clears the field.
        opened.start();
        flushQueued(target);
        notifyActive();
    }

    /** Sends what was typed while the shell was still opening, instead of dropping it. */
    private void flushQueued(CortexTerminalSession target) {
        if (target.queuedInput.length() == 0) {
            return;
        }
        final String queued = target.queuedInput.toString();
        target.queuedInput.setLength(0);
        if (queued.indexOf('\r') >= 0) {
            // A line waited in the queue, so the silence report applies to it as well.
            target.awaitingReply = true;
            armSilence(target);
        }
        enqueueWrite(target, queued);
    }

    /** Sends the typed line to the shell; with no shell it waits, so the line is not lost. */
    void submit(CortexTerminalSession target, String command) {
        remember(target, command);
        final String line = command + "\r";
        if (target.pty == null) {
            target.queuedInput.append(line);
            return;
        }
        target.awaitingReply = !command.trim().isEmpty();
        armSilence(target);
        enqueueWrite(target, line);
    }

    /**
     * Sends one key from the bar under the transcript. The shell echoes what it receives, so
     * nothing is written into the transcript from here.
     */
    void sendKey(CortexTerminalSession target, String sequence) {
        if (target.pty == null) {
            if (target.opening) {
                target.queuedInput.append(sequence);
            }
            return;
        }
        enqueueWrite(target, sequence);
    }

    /** Interrupts whatever runs in the shell, leaving the shell itself alive. */
    void interrupt(CortexTerminalSession target) {
        final CortexPtySession pty = target.pty;
        if (pty != null) {
            writes.execute(pty::interrupt);
        }
    }

    /** Records a size for a terminal, and tells its shell once there is one. */
    void resize(CortexTerminalSession target, int rows, int cols, int widthPx, int heightPx) {
        if (rows <= 0 || cols <= 0) {
            return;
        }
        if (rows == target.rows && cols == target.cols) {
            return;
        }
        target.rows = rows;
        target.cols = cols;
        final CortexPtySession pty = target.pty;
        if (pty != null) {
            writes.execute(() -> pty.resize(rows, cols, widthPx, heightPx));
        }
    }

    /** Drops what a terminal has on screen, leaving its history and its shell alone. */
    void clear(CortexTerminalSession target) {
        target.pending.setLength(0);
        target.lines.clear();
        target.currentLine.setLength(0);
        target.cursor = 0;
        notifyActive();
    }

    /** Adds text to a terminal from outside the output stream, such as the first-run hint. */
    void appendText(CortexTerminalSession target, String text) {
        append(target, text);
    }

    /** Walks a terminal's typed lines: -1 goes back in time, 1 comes forward to the typed line. */
    @Nullable
    String recall(CortexTerminalSession target, int delta) {
        if (target.history.isEmpty()) {
            return null;
        }
        int next = Math.max(0, Math.min(target.history.size(), target.historyCursor + delta));
        if (next == target.historyCursor) {
            return null;
        }
        target.historyCursor = next;
        return next == target.history.size() ? "" : target.history.get(next);
    }

    /** The tail of a terminal's scrollback, for the text view that shows the end of it. */
    String render(CortexTerminalSession target, int viewLines) {
        int skip = Math.max(0, target.lines.size() - viewLines);
        StringBuilder view = new StringBuilder();
        Iterator<String> iterator = target.lines.iterator();
        for (int i = 0; i < skip && iterator.hasNext(); i++) {
            iterator.next();
        }
        while (iterator.hasNext()) {
            view.append(iterator.next()).append('\n');
        }
        view.append(target.currentLine);
        return view.toString();
    }

    /** The whole transcript of a terminal, shortened to what a bundle may hold. */
    String dumpTranscript(CortexTerminalSession target, int maxChars) {
        StringBuilder all = new StringBuilder();
        for (String line : target.lines) {
            all.append(line).append('\n');
        }
        all.append(target.currentLine);
        int overflow = all.length() - maxChars;
        return overflow > 0 ? all.substring(overflow) : all.toString();
    }

    /** Puts a transcript back into a terminal, for the screen recreated in a new process. */
    void restoreTranscript(CortexTerminalSession target, String saved) {
        target.lines.clear();
        target.currentLine.setLength(0);
        int start = 0;
        while (true) {
            int end = saved.indexOf('\n', start);
            if (end < 0) {
                target.currentLine.append(saved, start, saved.length());
                break;
            }
            pushLine(target, saved.substring(start, end));
            start = end + 1;
        }
        target.cursor = target.currentLine.length();
    }

    /** Puts the typed lines back, so the history buttons of a recreated screen still work. */
    void restoreHistory(CortexTerminalSession target, String saved) {
        target.history.clear();
        if (saved.isEmpty()) {
            target.historyCursor = 0;
            return;
        }
        int start = 0;
        while (true) {
            int end = saved.indexOf('\n', start);
            if (end < 0) {
                target.history.add(saved.substring(start));
                break;
            }
            target.history.add(saved.substring(start, end));
            start = end + 1;
        }
        target.historyCursor = target.history.size();
    }

    /** The typed lines of a terminal, joined so a bundle can carry them. */
    String dumpHistory(CortexTerminalSession target) {
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < target.history.size(); i++) {
            if (i > 0) {
                all.append('\n');
            }
            all.append(target.history.get(i));
        }
        return all.toString();
    }

    /** Ends a terminal for good: the whole process group goes, and its output with it. */
    private void terminate(CortexTerminalSession target) {
        target.opening = false;
        final CortexPtySession pty = target.pty;
        target.pty = null;
        if (pty != null) {
            writes.execute(pty::close);
        }
    }

    /** Reports what a shell writes, and its end, on the main thread and per terminal. */
    private CortexPtySession.Listener listenerFor(final CortexTerminalSession target) {
        return new CortexPtySession.Listener() {
            @Override
            public void onOutput(String text) {
                if (text == null || text.isEmpty()) {
                    return;
                }
                main.post(() -> append(target, text));
            }

            @Override
            public void onExit(final int code) {
                main.post(() -> {
                    if (!sessions.contains(target)) {
                        // The tab was closed: the exit is the one this screen asked for.
                        return;
                    }
                    target.pty = null;
                    target.exitCode = code;
                    Context source = context;
                    String report = source == null
                            ? "\n[exit " + code + "]\n"
                            : "\n[" + source.getString(R.string.cortex_exit_code, code) + "]\n";
                    append(target, report);
                    notifyActive();
                });
            }
        };
    }

    /** Writes to one terminal on the single write thread, in the order the calls were made. */
    private void enqueueWrite(final CortexTerminalSession target, final String text) {
        if (text.isEmpty()) {
            return;
        }
        writes.execute(() -> {
            CortexPtySession pty = target.pty;
            if (pty == null) {
                return;
            }
            boolean written;
            try {
                written = pty.write(text);
            } catch (RuntimeException error) {
                written = false;
            }
            if (!written) {
                main.post(() -> {
                    target.awaitingReply = false;
                    Context source = context;
                    if (source != null) {
                        append(target, "\n[" + source.getString(R.string.cortex_term_write_failed)
                                + "]\n");
                    }
                });
            }
        });
    }

    /**
     * Keeps a typed line so the history buttons can bring it back.
     */
    private void remember(CortexTerminalSession target, String command) {
        if (command.trim().isEmpty()) {
            target.historyCursor = target.history.size();
            return;
        }
        if (target.history.isEmpty()
                || !target.history.get(target.history.size() - 1).equals(command)) {
            target.history.add(command);
            if (target.history.size() > MAX_HISTORY) {
                target.history.remove(0);
            }
        }
        target.historyCursor = target.history.size();
    }

    /**
     * Reports a line that produced no output at all. Without this a terminal that took the
     * bytes but never answered looks exactly like one that ignored them.
     */
    private void armSilence(final CortexTerminalSession target) {
        final int token = ++target.watchdogToken;
        main.postDelayed(() -> {
            if (token != target.watchdogToken || !target.awaitingReply) {
                return;
            }
            target.awaitingReply = false;
            Context source = context;
            if (source != null) {
                append(target, "\n[" + source.getString(R.string.cortex_term_silent) + "]\n");
            }
        }, SILENCE_MS);
    }

    /** Queues output for a terminal, and asks the attached screen to show it when there is one. */
    private void append(CortexTerminalSession target, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        target.awaitingReply = false;
        target.pending.append(text);
        if (observer == null) {
            // Nobody is looking: fold it in now, so nothing piles up and nothing is scheduled.
            consume(target);
            return;
        }
        scheduleFlush(target);
    }

    private void scheduleFlush(final CortexTerminalSession target) {
        if (target.flushPosted) {
            return;
        }
        target.flushPosted = true;
        long delay = target.pending.length() >= BUSY_CHARS ? FLUSH_BUSY_MS : FLUSH_DELAY_MS;
        main.postDelayed(() -> {
            target.flushPosted = false;
            consume(target);
            if (target == active()) {
                notifyOutput();
            }
        }, delay);
    }

    /**
     * Turns what the shell wrote into lines. A carriage return only goes back to the start of the
     * line being written and the following characters overwrite what is under the cursor: the
     * echo of a command arrives as {@code ls\r\n}, so wiping the line on every carriage return
     * left the screen with nothing but prompts. A tab stops every {@link #TAB_WIDTH} columns and a
     * backspace steps back over one character.
     */
    private void consume(CortexTerminalSession target) {
        StringBuilder pending = target.pending;
        int length = pending.length();
        for (int i = 0; i < length; i++) {
            char c = pending.charAt(i);
            if (c == '\r') {
                target.cursor = 0;
            } else if (c == '\n') {
                pushLine(target, target.currentLine.toString());
                target.currentLine.setLength(0);
                target.cursor = 0;
            } else if (c == '\b') {
                if (target.cursor > 0) {
                    target.currentLine.deleteCharAt(target.cursor - 1);
                    target.cursor--;
                }
            } else if (c == AnsiStripper.CLEAR_TO_END) {
                if (target.cursor < target.currentLine.length()) {
                    target.currentLine.setLength(target.cursor);
                }
            } else if (c == '\t') {
                int stop = (target.cursor / TAB_WIDTH + 1) * TAB_WIDTH;
                while (target.cursor < stop) {
                    writeChar(target, ' ');
                }
            } else if (c >= ' ') {
                writeChar(target, c);
            }
        }
        pending.setLength(0);
    }

    /** Puts one character at the cursor, over whatever a carriage return left there. */
    private void writeChar(CortexTerminalSession target, char c) {
        if (target.cursor < target.currentLine.length()) {
            target.currentLine.setCharAt(target.cursor, c);
        } else {
            target.currentLine.append(c);
        }
        target.cursor++;
    }

    private void pushLine(CortexTerminalSession target, String line) {
        target.lines.addLast(line);
        while (target.lines.size() > MAX_LINES) {
            target.lines.removeFirst();
        }
    }

    private void notifyActive() {
        Observer current = observer;
        if (current != null) {
            current.onActiveChanged();
        }
    }

    private void notifyOutput() {
        Observer current = observer;
        if (current != null) {
            current.onOutputReady();
        }
    }
}
