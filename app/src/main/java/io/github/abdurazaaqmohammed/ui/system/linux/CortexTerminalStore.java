package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.Context;
import android.os.Handler;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripper;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * The terminal of the app, kept for the life of the process.
 *
 * <p>A shell belongs to the terminal, not to the screen that shows it: the screen is destroyed
 * whenever the user returns to the main app or rotates the device, and a shell that died with it
 * lost everything that was running. This store holds that one terminal, its shell and its
 * scrollback, so the screen can attach, show it and let go of it without ending anything.
 *
 * <p>Only one screen is attached at a time. Nothing is rendered while none is: the output keeps
 * being folded into the line model, so a terminal that was away comes back with its transcript
 * up to date and no work was spent on a view nobody was looking at.
 *
 * <p>Writes go through a single thread: a key, an Escape and a pasted line all write to the same
 * terminal, and a shared pool would let them overtake each other and garble the line the shell
 * receives. Opening the shell goes through that thread as well.
 */
final class CortexTerminalStore {

    /** Told when the screen has something new to show; called on the main thread. */
    interface Observer {

        /** Output was folded into the line model, or the transcript was put in place. */
        void onOutputReady();

        /** The terminal itself changed: a shell began opening, or one ended. */
        void onActiveChanged();
    }

    /** Lines kept; a command that floods output must not exhaust memory. */
    static final int MAX_LINES = 4000;

    /** Lines the app remembers for its history buttons. */
    static final int MAX_HISTORY = 100;

    /** Where the history is kept, so it is still there after the process is killed. */
    private static final String HISTORY_FILE = "cortex_terminal_history";

    /** The size the terminal starts at, until the screen that shows it has been measured. */
    static final int DEFAULT_ROWS = 24;
    static final int DEFAULT_COLS = 80;

    /** Output is folded into the line model at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 60L;

    /** A shell flooding the screen is folded less often, which caps the work per second. */
    private static final long FLUSH_BUSY_MS = 180L;

    /** Pending characters above this mean the shell is flooding. */
    private static final int BUSY_CHARS = 4000;

    /** A flood larger than this is folded even less often: the tail of it is on screen either way. */
    private static final long FLUSH_HEAVY_MS = 300L;

    private static final int HEAVY_CHARS = 8192;

    /** How long a submitted line may stay unanswered before the screen says so. */
    private static final long SILENCE_MS = 1500L;

    /** Where a tab stops, in characters, which is the width the terminal itself uses. */
    private static final int TAB_WIDTH = 8;

    /**
     * Longest single line held: a binary file read without a newline must not grow in memory for
     * ever, and nothing a terminal can show is that long.
     */
    private static final int MAX_CELL_CHARS = 4000;

    /**
     * Lines a frame may take past what the screen holds before its start moves again. Laying a
     * frame out is the expensive part of showing output, and a frame that only ever grows at its
     * end can be appended to the view instead, so the few extra lines are worth carrying.
     */
    private static final int VIEW_SLACK = 60;

    private static final CortexTerminalStore INSTANCE = new CortexTerminalStore();

    static CortexTerminalStore get() {
        return INSTANCE;
    }

    /**
     * The one terminal of the screen: its shell, its scrollback and what is typed in it. It is
     * made with the process rather than with the screen, so the shell it holds outlives the screen
     * that shows it and no screen has to decide when the terminal should exist.
     */
    private final CortexTerminalSession terminal =
            new CortexTerminalSession(DEFAULT_ROWS, DEFAULT_COLS);

    /**
     * The lines typed into the terminal, oldest first. A command belongs to the person who typed
     * it, not to the session it was sent to, so it is quietly written to a file and is still there
     * the next time the app is started.
     */
    private final List<String> history = new ArrayList<>();

    /** True once the history file has been read; it is read once per process, not per screen. */
    private boolean historyLoaded;

    /** One thread for everything written to the terminal, and for opening it. */
    private final ExecutorService writes = AppExecutors.dedicatedWorker();

    private final Handler main = AppExecutors.mainHandler();

    /**
     * Counts the shells this store has opened. A listener carries the number it was opened with,
     * so the end of an old shell cannot close the new one that replaced it.
     */
    private int generation;

    /** The application context, held so the shell can be opened with no screen attached. */
    @Nullable
    private Context context;

    @Nullable
    private Observer observer;

    private CortexTerminalStore() {
    }

    /** Binds the screen that shows the terminal; its context is what a shell is opened with. */
    void attach(Context source, Observer target) {
        context = source.getApplicationContext();
        observer = target;
        loadHistoryOnce();
    }

    /**
     * Reads the history file the first time a screen attaches. Reading it goes to the write thread
     * because it is file work, and the lines land on the main thread because everything that
     * touches the terminal does.
     */
    private void loadHistoryOnce() {
        if (historyLoaded || context == null) {
            return;
        }
        historyLoaded = true;
        final Context source = context;
        writes.execute(() -> {
            final List<String> read = new ArrayList<>();
            java.io.File file = new java.io.File(source.getFilesDir(), HISTORY_FILE);
            if (file.isFile()) {
                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(
                                new java.io.FileInputStream(file), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.isEmpty() && read.size() < MAX_HISTORY) {
                            read.add(line);
                        }
                    }
                } catch (java.io.IOException | RuntimeException ignored) {
                    // A history that cannot be read is a missing history, never a broken terminal.
                }
            }
            main.post(() -> {
                if (history.isEmpty()) {
                    history.addAll(read);
                } else {
                    // Lines were typed while the file was being read, and the file holds the
                    // older ones: the file goes in front, and a command that is already the last
                    // one in memory is not added twice.
                    List<String> merged = new ArrayList<>(read);
                    merged.addAll(history);
                    history.clear();
                    for (String command : merged) {
                        if (history.isEmpty()
                                || !history.get(history.size() - 1).equals(command)) {
                            history.add(command);
                        }
                    }
                }
                trimHistory();
                historyCursorToEnd();
                notifyActive();
            });
        });
    }

    /** Lets go of a screen that is going away; the terminal and its shell stay. */
    void detach(@Nullable Observer target) {
        if (target == null || observer == target) {
            observer = null;
        }
    }

    /** The terminal this store holds. */
    CortexTerminalSession terminal() {
        return terminal;
    }

    /** True when a shell can exist at all: the device, the libraries and the rootfs are there. */
    boolean available() {
        Context source = context;
        return source != null
                && CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(source)
                && CortexRuntime.isRootfsInstalled(source);
    }

    /** Starts the shell, unless it already has one or cannot have one yet. */
    void open() {
        if (terminal.pty != null || terminal.opening) {
            return;
        }
        final Context source = context;
        if (source == null || !available()) {
            return;
        }
        terminal.opening = true;
        notifyActive();
        final int mine = ++generation;
        // Starting a program in the rootfs touches the file system: never on the main thread.
        writes.execute(() -> {
            CortexPtySession opened = null;
            String failure = null;
            try {
                opened = CortexPtySession.open(
                        source, terminal.rows, terminal.cols, 0, 0, listenerFor(mine));
            } catch (Throwable error) {
                // Not only IOException: a missing library fails as an Error, and an uncaught one
                // left the terminal opening forever.
                failure = error.getMessage() == null ? error.toString() : error.getMessage();
            }
            final CortexPtySession session = opened;
            final String reason = failure;
            main.post(() -> opened(session, reason));
        });
    }

    /**
     * Takes what the shell was opened into. Runs on the main thread so that the shell cannot
     * report its exit before the terminal points at it.
     */
    private void opened(@Nullable CortexPtySession opened, @Nullable String failure) {
        terminal.opening = false;
        if (opened == null) {
            append("\n[" + (failure == null ? "" : failure) + "]\n");
            notifyActive();
            return;
        }
        terminal.pty = opened;
        terminal.exitCode = CortexTerminalSession.NO_EXIT;
        // Started once this field points at it: the exit it reports clears the field.
        opened.start();
        flushQueued();
        notifyActive();
    }

    /** Sends what was typed while the shell was still opening, instead of dropping it. */
    private void flushQueued() {
        if (terminal.queuedInput.length() == 0) {
            return;
        }
        final String queued = terminal.queuedInput.toString();
        terminal.queuedInput.setLength(0);
        if (queued.indexOf('\r') >= 0) {
            // A line waited in the queue, so the silence report applies to it as well.
            terminal.awaitingReply = true;
            armSilence();
        }
        enqueueWrite(queued);
    }

    /** Sends the typed line to the shell; with no shell it waits, so the line is not lost. */
    void submit(String command) {
        remember(command);
        final String line = command + "\r";
        if (terminal.pty == null) {
            terminal.queuedInput.append(line);
            return;
        }
        terminal.awaitingReply = !command.trim().isEmpty();
        armSilence();
        enqueueWrite(line);
    }

    /**
     * Sends one key from the bar under the transcript. The shell echoes what it receives, so
     * nothing is written into the transcript from here.
     */
    void sendKey(String sequence) {
        if (terminal.pty == null) {
            if (terminal.opening) {
                terminal.queuedInput.append(sequence);
            }
            return;
        }
        enqueueWrite(sequence);
    }

    /** Interrupts whatever runs in the shell, leaving the shell itself alive. */
    void interrupt() {
        final CortexPtySession pty = terminal.pty;
        if (pty != null) {
            writes.execute(pty::interrupt);
        }
    }

    /** Records a size for the terminal, and tells its shell once there is one. */
    void resize(int rows, int cols, int widthPx, int heightPx) {
        if (rows <= 0 || cols <= 0) {
            return;
        }
        if (rows == terminal.rows && cols == terminal.cols) {
            return;
        }
        terminal.rows = rows;
        terminal.cols = cols;
        final CortexPtySession pty = terminal.pty;
        if (pty != null) {
            writes.execute(() -> pty.resize(rows, cols, widthPx, heightPx));
        }
    }

    /** Drops what the terminal has on screen, leaving its history and its shell alone. */
    void clear() {
        terminal.pending.setLength(0);
        terminal.lines.clear();
        terminal.currentLine.setLength(0);
        terminal.viewFrom = 0;
        terminal.sentFrom = -1;
        terminal.cursor = 0;
        notifyOutput();
    }


    /**
     * Ends the shell and starts a new one. What the old shell wrote belongs to the shell that
     * wrote it, so a new session starts with an empty transcript instead of appending to it.
     */
    void restart() {
        final CortexTerminalSession active = terminal;
        active.queuedInput.setLength(0);
        active.pending.setLength(0);
        active.awaitingReply = false;
        active.watchdogToken++;
        clear();
        final CortexPtySession live = active.pty;
        if (live == null) {
            open();
            notifyActive();
            return;
        }
        terminal.opening = true;
        notifyActive();
        writes.execute(() -> {
            try {
                live.close();
            } catch (Throwable ignored) {
                // A shell that has already ended needs no closing.
            }
            main.post(() -> {
                active.pty = null;
                active.opening = false;
                active.exitCode = CortexTerminalSession.NO_EXIT;
                // Reported output of the old shell is filtered by the generation above, so the
                // new transcript starts empty.
                open();
                notifyActive();
            });
        });
    }
    /** Adds text from outside the output stream, such as the first-run hint. */
    void appendText(String text) {
        append(text);
    }

    /**
     * Walks the typed lines: -1 goes back in time, 1 comes forward to the line being typed. The
     * place in the history is kept, because what is typed but not sent is kept with it.
     */
    @Nullable
    String recall(int delta) {
        if (history.isEmpty()) {
            return null;
        }
        int next = Math.max(0, Math.min(history.size(), terminal.historyCursor + delta));
        if (next == terminal.historyCursor) {
            return null;
        }
        terminal.historyCursor = next;
        return next == history.size() ? "" : history.get(next);
    }

    /**
     * The tail of the scrollback, for the text view that shows the end of it.
     *
     * <p>A frame keeps the start it had while it grows, and only moves that start once it is
     * {@link #VIEW_SLACK} lines past what the screen holds: the text is the same tail either way,
     * but a frame that only grew can be appended to the view instead of laid out again.
     */
    String render(int viewLines) {
        int from = frameFrom(viewLines);
        StringBuilder view = new StringBuilder();
        Iterator<String> iterator = terminal.lines.iterator();
        for (int i = 0; i < from && iterator.hasNext(); i++) {
            iterator.next();
        }
        while (iterator.hasNext()) {
            view.append(iterator.next()).append('\n');
        }
        view.append(terminal.currentLine);
        return view.toString();
    }

    /**
     * Only what the view has to add to reach the frame, or null when it has to take it whole.
     *
     * <p>A frame keeps its start while it grows, so a fold that only added to its end leaves the
     * text on screen untouched: building the whole tail again for every chunk — three hundred
     * lines of it, many times a second — is the work that makes a flooding shell stutter. The
     * tail is taken whole again when the frame slid forward, when trimming dropped a line out of
     * its front, or when the shell rewrote the line being typed.
     */
    @Nullable
    String renderDelta(int viewLines) {
        int before = terminal.viewFrom;
        int from = frameFrom(viewLines);
        int total = terminal.lines.size();
        if (from != before || terminal.sentFrom != from || terminal.sentLines > total - from
                || !hasPrefix(terminal.currentLine, terminal.sentCurrent)) {
            return null;
        }
        StringBuilder delta = new StringBuilder();
        Iterator<String> iterator = terminal.lines.iterator();
        for (int i = 0; i < from + terminal.sentLines && iterator.hasNext(); i++) {
            iterator.next();
        }
        while (iterator.hasNext()) {
            delta.append(iterator.next()).append('\n');
        }
        delta.append(terminal.currentLine, terminal.sentCurrent.length(),
                terminal.currentLine.length());
        return delta.toString();
    }

    /** Remembers the frame the view now holds, so the next one can be sent as its tail. */
    void markFrame() {
        terminal.sentFrom = terminal.viewFrom;
        terminal.sentLines = Math.max(0, terminal.lines.size() - terminal.viewFrom);
        terminal.sentCurrent = terminal.currentLine.toString();
    }

    /** Moves the frame forward when it slid past what the screen holds, and says where it starts. */
    private int frameFrom(int viewLines) {
        int total = terminal.lines.size();
        if (total - terminal.viewFrom > viewLines + VIEW_SLACK) {
            terminal.viewFrom = Math.max(0, total - viewLines);
        }
        if (terminal.viewFrom > total) {
            terminal.viewFrom = 0;
        }
        return terminal.viewFrom;
    }

    /** True when {@code text} starts with {@code prefix}; compared in place, without building it. */
    private static boolean hasPrefix(CharSequence text, String prefix) {
        if (text.length() < prefix.length()) {
            return false;
        }
        for (int i = 0; i < prefix.length(); i++) {
            if (text.charAt(i) != prefix.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    /** The whole transcript, shortened to what a bundle may hold. */
    String dumpTranscript(int maxChars) {
        ArrayDeque<String> tail = new ArrayDeque<>();
        int length = terminal.currentLine.length();
        Iterator<String> iterator = terminal.lines.descendingIterator();
        while (length < maxChars && iterator.hasNext()) {
            String line = iterator.next();
            tail.addFirst(line);
            length += line.length() + 1;
        }
        StringBuilder kept = new StringBuilder(length + 1);
        for (String line : tail) {
            kept.append(line).append('\n');
        }
        kept.append(terminal.currentLine);
        int overflow = kept.length() - maxChars;
        return overflow > 0 ? kept.substring(overflow) : kept.toString();
    }

    /**
     * Puts back the transcript a killed process left: the lines it had and what was typed but not
     * sent. Its shell ended with that process, so the screen says so and opens a new one.
     *
     * @return true when the transcript was taken, false when a live terminal was already there
     */
    boolean restoreTranscript(@Nullable String saved, @Nullable String draft) {
        if (terminal.pty != null || terminal.opening || terminal.hasContent()) {
            // A screen that was only recreated (a rotation, or coming back from the app) still
            // holds the real terminal, so the bundle is older than what is in it.
            return false;
        }
        if (draft != null) {
            terminal.draft = draft;
        }
        if (saved == null || saved.isEmpty()) {
            return true;
        }
        terminal.lines.clear();
        terminal.currentLine.setLength(0);
        terminal.viewFrom = 0;
        terminal.sentFrom = -1;
        int start = 0;
        while (true) {
            int end = saved.indexOf('\n', start);
            if (end < 0) {
                terminal.currentLine.append(saved, start, saved.length());
                break;
            }
            pushLine(saved.substring(start, end));
            start = end + 1;
        }
        terminal.cursor = terminal.currentLine.length();
        return true;
    }

    /** Ends the terminal for good: the whole process group goes, and its output with it. */
    private void terminate() {
        terminal.opening = false;
        final CortexPtySession pty = terminal.pty;
        terminal.pty = null;
        if (pty != null) {
            writes.execute(pty::close);
        }
    }

    /** Reports what the shell writes, and its end, on the main thread. */
    private CortexPtySession.Listener listenerFor(final int mine) {
        return new CortexPtySession.Listener() {
            @Override
            public void onOutput(String text) {
                if (text == null || text.isEmpty() || mine != generation) {
                    return;
                }
                main.post(() -> {
                    if (mine != generation) {
                        return;
                    }
                    append(text);
                });
            }

            @Override
            public void onExit(final int code) {
                main.post(() -> {
                    if (mine != generation) {
                        // A shell that a new session already replaced says nothing.
                        return;
                    }
                    terminal.pty = null;
                    terminal.exitCode = code;
                    Context source = context;
                    String report = source == null
                            ? "\n[exit " + code + "]\n"
                            : "\n[" + source.getString(R.string.cortex_exit_code, code) + "]\n";
                    if (source != null) {
                        // A shell that ended leaves an empty screen unless the user knows that a
                        // new one is one Enter away; saying so is the whole hint.
                        report = report + "\n[" + source.getString(R.string.cortex_term_closed)
                                + "]\n";
                    }
                    append(report);
                    notifyActive();
                });
            }
        };
    }

    /** Writes to the terminal on the single write thread, in the order the calls were made. */
    private void enqueueWrite(final String text) {
        if (text.isEmpty()) {
            return;
        }
        writes.execute(() -> {
            CortexPtySession pty = terminal.pty;
            if (pty == null) {
                // The shell ended between the queue and the write: the text goes back where the
                // next shell drains it from, and the screen says it never arrived.
                main.post(() -> {
                    terminal.awaitingReply = false;
                    terminal.queuedInput.append(text);
                    Context source = context;
                    if (source != null) {
                        append("\n[" + source.getString(R.string.cortex_term_write_failed)
                                + "]\n");
                    }
                });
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
                    terminal.awaitingReply = false;
                    Context source = context;
                    if (source != null) {
                        append("\n[" + source.getString(R.string.cortex_term_write_failed)
                                + "]\n");
                    }
                });
            }
        });
    }

    /**
     * Sends a pasted block as one piece, the way it was copied.
     *
     * <p>Handing it to {@link #submit} line by line would run each line as it arrived, which
     * breaks every loop, {@code if} and here-document the block is made of. It is not remembered
     * in the history either: a script is not a command that was typed again and again.
     */
    void sendBlock(String block) {
        if (block.isEmpty()) {
            return;
        }
        if (terminal.pty == null) {
            terminal.queuedInput.append(block);
            return;
        }
        terminal.awaitingReply = true;
        armSilence();
        enqueueWrite(block);
    }

    /**
     * Keeps a typed line so the history buttons can bring it back. The line goes into the history
     * and from there into a file, so the lines typed today are still there after the process is
     * gone.
     */
    private void remember(String command) {
        if (command.trim().isEmpty()) {
            terminal.historyCursor = history.size();
            return;
        }
        if (history.isEmpty() || !history.get(history.size() - 1).equals(command)) {
            history.add(command);
            trimHistory();
            saveHistory();
        }
        terminal.historyCursor = history.size();
    }

    /**
     * Keeps the history bounded, dropping the oldest lines first.
     *
     * <p>The history is browsed by position, so a line that leaves takes its position with it:
     * the cursor moves up by the number of lines that went, instead of pointing at whatever slid
     * into the slot it was watching.
     */
    private void trimHistory() {
        int dropped = history.size() - MAX_HISTORY;
        if (dropped <= 0) {
            return;
        }
        history.subList(0, dropped).clear();
        terminal.historyCursor = Math.max(0,
                Math.min(history.size(), terminal.historyCursor - dropped));
    }

    /** Sends the browsing position back to the end, so the newest line comes first. */
    void historyCursorToEnd() {
        terminal.historyCursor = history.size();
    }

    /** Writes the history file on the write thread; a terminal never waits for its own history. */
    private void saveHistory() {
        final Context source = context;
        if (source == null) {
            return;
        }
        final List<String> snapshot = new ArrayList<>(history);
        writes.execute(() -> {
            java.io.File file = new java.io.File(source.getFilesDir(), HISTORY_FILE);
            try (java.io.BufferedWriter writer = new java.io.BufferedWriter(
                    new java.io.OutputStreamWriter(
                            new java.io.FileOutputStream(file), "UTF-8"))) {
                for (String line : snapshot) {
                    if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
                        // A line with a newline in it cannot come back the way it went in, so it
                        // stays in memory instead of returning flattened into something else.
                        continue;
                    }
                    writer.write(line);
                    writer.newLine();
                }
            } catch (java.io.IOException | RuntimeException ignored) {
                // History is a convenience: a file that cannot be written must not break a shell.
            }
        });
    }

    /**
     * Reports a line that produced no output at all. Without this a terminal that took the bytes
     * but never answered looks exactly like one that ignored them.
     */
    private void armSilence() {
        final int token = ++terminal.watchdogToken;
        main.postDelayed(() -> {
            if (token != terminal.watchdogToken || !terminal.awaitingReply) {
                return;
            }
            terminal.awaitingReply = false;
            Context source = context;
            if (source != null) {
                append("\n[" + source.getString(R.string.cortex_term_silent) + "]\n");
            }
        }, SILENCE_MS);
    }

    /** Queues output, and asks the attached screen to show it when there is one. */
    private void append(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        terminal.awaitingReply = false;
        terminal.pending.append(text);
        if (observer == null) {
            // Nobody is looking: fold it in now, so nothing piles up and nothing is scheduled.
            consume();
            return;
        }
        scheduleFlush();
    }

    private void scheduleFlush() {
        if (terminal.flushPosted) {
            return;
        }
        terminal.flushPosted = true;
        int waiting = terminal.pending.length();
        long delay;
        if (waiting >= HEAVY_CHARS) {
            delay = FLUSH_HEAVY_MS;
        } else if (waiting >= BUSY_CHARS) {
            delay = FLUSH_BUSY_MS;
        } else {
            delay = FLUSH_DELAY_MS;
        }
        main.postDelayed(() -> {
            terminal.flushPosted = false;
            consume();
            notifyOutput();
        }, delay);
    }

    /**
     * Turns what the shell wrote into lines. A carriage return only goes back to the start of the
     * line being written and the following characters overwrite what is under the cursor: the
     * echo of a command arrives as {@code ls\r\n}, so wiping the line on every carriage return
     * left the screen with nothing but prompts. A tab stops every {@link #TAB_WIDTH} columns and a
     * backspace steps back over one character.
     */
    private void consume() {
        StringBuilder pending = terminal.pending;
        int length = pending.length();
        for (int i = 0; i < length; i++) {
            char c = pending.charAt(i);
            if (c == '\r') {
                terminal.cursor = 0;
            } else if (c == '\n') {
                pushLine(terminal.currentLine.toString());
                terminal.currentLine.setLength(0);
                terminal.cursor = 0;
            } else if (c == '\b') {
                if (terminal.cursor > 0) {
                    terminal.currentLine.deleteCharAt(terminal.cursor - 1);
                    terminal.cursor--;
                }
            } else if (c == AnsiStripper.CLEAR_TO_END) {
                if (terminal.cursor < terminal.currentLine.length()) {
                    terminal.currentLine.setLength(terminal.cursor);
                }
            } else if (c == '\t') {
                int stop = (terminal.cursor / TAB_WIDTH + 1) * TAB_WIDTH;
                while (terminal.cursor < stop) {
                    writeChar(' ');
                }
            } else if (c >= ' ') {
                writeChar(c);
            }
        }
        pending.setLength(0);
    }

    /** Puts one character at the cursor, over whatever a carriage return left there. */
    private void writeChar(char c) {
        if (terminal.cursor < terminal.currentLine.length()) {
            terminal.currentLine.setCharAt(terminal.cursor, c);
        } else {
            terminal.currentLine.append(c);
        }
        terminal.cursor++;
    }

    private void pushLine(String line) {
        terminal.lines.addLast(line);
        boolean trimmed = false;
        while (terminal.lines.size() > MAX_LINES) {
            terminal.lines.removeFirst();
            trimmed = true;
        }
        if (trimmed) {
            // A line left the front, so the frame no longer starts where the view's text does.
            terminal.sentFrom = -1;
        }
    }

    private void notifyOutput() {
        Observer current = observer;
        if (current != null) {
            current.onOutputReady();
        }
    }

    private void notifyActive() {
        Observer current = observer;
        if (current != null) {
            current.onActiveChanged();
        }
    }
}
