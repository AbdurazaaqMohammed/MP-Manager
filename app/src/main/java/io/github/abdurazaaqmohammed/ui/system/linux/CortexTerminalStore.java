package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.Context;
import android.os.Handler;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistory;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistoryRepository;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalInputGate;
import io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripper;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.List;
import java.util.concurrent.ExecutorService;

/** Retains one terminal and translates runtime events into screen notifications. */
final class CortexTerminalStore {
    interface Observer {
        void onOutputReady();
        void onActiveChanged();
    }

    static final int DEFAULT_ROWS = 24;
    static final int DEFAULT_COLS = 80;
    /** Minimum gap between two output frames, in milliseconds. */
    private static final long FRAME_MS = 60L;
    /**
     * Minimum gap when the output only redraws the line it is on, as progress bars and spinners do
     * with a carriage return: no new row appears, the whole screen is redrawn for a few cells, and
     * the eye cannot follow it faster than this anyway.
     */
    private static final long QUIET_FRAME_MS = 200L;
    /** Pending characters that force an early move into the transcript. */
    private static final int PENDING_LIMIT = 8192;
    private static final CortexTerminalStore INSTANCE = new CortexTerminalStore();
    static CortexTerminalStore get() { return INSTANCE; }

    private final CortexTerminalSession terminal = new CortexTerminalSession(DEFAULT_ROWS, DEFAULT_COLS);
    private final TerminalHistory history = new TerminalHistory();
    private final TerminalInputGate queuedWrites = new TerminalInputGate();
    private final ExecutorService writes = AppExecutors.dedicatedWorker();
    private final ExecutorService historyIo = AppExecutors.dedicatedWorker();
    private final Handler main = AppExecutors.mainHandler();
    private volatile int generation;
    private boolean historyLoading;
    private boolean historyLoaded;
    private TerminalHistoryRepository historyRepository;
    private Context context;
    private Observer observer;

    private CortexTerminalStore() { }

    void attach(Context source, Observer target) {
        context = source.getApplicationContext();
        observer = target;
        loadHistoryOnce();
    }

    private void loadHistoryOnce() {
        if (historyLoading || historyLoaded) return;
        historyLoading = true;
        historyRepository = ServiceLocator.get().terminalHistoryRepository();
        historyIo.execute(() -> {
            List<String> read = historyRepository.load();
            main.post(() -> {
                history.mergeLoaded(read);
                historyLoaded = true;
                historyLoading = false;
                saveHistory();
                notifyActive();
            });
        });
    }

    void detach(@Nullable Observer target) {
        if (target == null || observer == target) {
            consume();
            observer = null;
        }
    }

    CortexTerminalSession terminal() { return terminal; }

    boolean available() {
        return context != null && CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(context) && CortexRuntime.isRootfsInstalled(context);
    }

    void open() {
        if (terminal.pty != null || terminal.opening || !available()) return;
        terminal.opening = true;
        final int mine = ++generation;
        final Context source = context;
        final int rows = terminal.rows, cols = terminal.cols;
        notifyActive();
        writes.execute(() -> {
            CortexPtySession opened = null;
            String failure = null;
            try {
                opened = CortexPtySession.open(source, rows, cols, 0, 0, listenerFor(mine));
            } catch (Throwable error) {
                failure = error.getMessage() == null ? error.toString() : error.getMessage();
            }
            final CortexPtySession session = opened;
            final String reason = failure;
            main.post(() -> opened(mine, session, reason));
        });
    }

    private void opened(int mine, @Nullable CortexPtySession opened, @Nullable String failure) {
        if (mine != generation) {
            if (opened != null) AppExecutors.io().execute(opened::close);
            return;
        }
        terminal.opening = false;
        if (opened == null) {
            append("\n[" + (failure == null ? "" : failure) + "]\n");
            rejectQueued();
            notifyActive();
            return;
        }
        terminal.pty = opened;
        opened.resize(terminal.rows, terminal.cols, terminal.widthPx, terminal.heightPx);
        opened.start();
        if (terminal.queuedInput.length() > 0) {
            String queued = terminal.queuedInput.toString();
            terminal.queuedInput.setLength(0);
            enqueueWrite(queued);
        }
        notifyActive();
    }

    void submit(String command) {
        if (history.remember(command)) saveHistory();
        send(command + "\r");
    }

    void sendKey(String sequence) {
        if (terminal.pty == null && !terminal.opening) return;
        send(sequence);
    }

    private void send(String text) {
        if (text.isEmpty()) return;
        if (terminal.pty == null) {
            terminal.queuedInput.append(text);
            return;
        }
        enqueueWrite(text);
    }

    void sendBlock(String block) { send(block); }

    void interrupt() {
        queuedWrites.invalidate();
        terminal.queuedInput.setLength(0);
        final CortexPtySession pty = terminal.pty;
        final int mine = generation;
        if (pty != null) AppExecutors.io().execute(() -> {
            if (mine == generation) pty.interrupt();
        });
    }

    void resize(int rows, int cols, int widthPx, int heightPx) {
        if (rows <= 0 || cols <= 0) return;
        terminal.rows = rows;
        terminal.cols = cols;
        terminal.widthPx = widthPx;
        terminal.heightPx = heightPx;
        final CortexPtySession pty = terminal.pty;
        final int mine = generation;
        if (pty != null) AppExecutors.io().execute(() -> {
            if (mine == generation) pty.resize(rows, cols, widthPx, heightPx);
        });
    }

    void clear() {
        terminal.pending.setLength(0);
        terminal.clearTranscript();
        notifyOutput();
    }

    void restart() {
        queuedWrites.invalidate();
        ++generation;
        final CortexPtySession old = terminal.pty;
        terminal.pty = null;
        terminal.opening = false;
        terminal.queuedInput.setLength(0);
        clear();
        // Close independently so a blocked paste cannot prevent cancellation.
        if (old != null) AppExecutors.io().execute(old::close);
        open();
        notifyActive();
    }

    /** Closes the live session without reopening it; used while a backup or restore runs. */
    void shutdownSession() {
        queuedWrites.invalidate();
        ++generation;
        final CortexPtySession old = terminal.pty;
        terminal.pty = null;
        terminal.opening = false;
        terminal.queuedInput.setLength(0);
        if (old != null) AppExecutors.io().execute(old::close);
        notifyActive();
    }

    void appendText(String text) { append(text); }
    @Nullable String recall(int delta) { return history.recall(delta); }
    String render(int viewLines) { return terminal.render(viewLines); }
    @Nullable String renderDelta(int viewLines) { return terminal.renderDelta(viewLines); }
    void markFrame() { terminal.markFrame(); }

    String dumpTranscript(int maxChars) {
        consume();
        return terminal.dumpTranscript(maxChars);
    }

    boolean restoreTranscript(@Nullable String saved, @Nullable String draft) {
        if (terminal.pty != null || terminal.opening || terminal.hasContent()
                || terminal.pending.length() > 0) return false;
        if (draft != null) terminal.draft = draft;
        if (saved != null && !saved.isEmpty()) {
            terminal.clearTranscript();
            terminal.consume(saved, AnsiStripper.CLEAR_TO_END);
        }
        return true;
    }

    private CortexPtySession.Listener listenerFor(final int mine) {
        return new CortexPtySession.Listener() {
            @Override public void onOutput(String text) {
                if (text == null || text.isEmpty() || mine != generation) return;
                main.post(() -> {
                    if (mine == generation) append(text);
                });
            }

            @Override public void onExit(int code) {
                main.post(() -> {
                    if (mine != generation) return;
                    ++generation;
                    terminal.pty = null;
                    if (context != null) {
                        append("\n[" + context.getString(R.string.cortex_exit_code, code) + "]\n\n["
                                + context.getString(R.string.cortex_term_closed) + "]\n");
                    }
                    notifyActive();
                });
            }
        };
    }

    private void enqueueWrite(String text) {
        final CortexPtySession target = terminal.pty;
        final int mine = generation;
        final int inputEpoch = queuedWrites.snapshot();
        writes.execute(() -> {
            if (mine != generation || target == null || !queuedWrites.permits(inputEpoch, false)) return;
            boolean success;
            try { success = target.write(text); }
            catch (RuntimeException error) { success = false; }
            if (!success) main.post(() -> {
                if (mine != generation || !queuedWrites.permits(inputEpoch, false)) return;
                writeFailed();
            });
        });
    }

    private void rejectQueued() {
        if (terminal.queuedInput.length() == 0) return;
        terminal.queuedInput.setLength(0);
        writeFailed();
    }

    private void writeFailed() {
        // Do not replay partially written commands into another shell.
        if (context != null) append("\n[" + context.getString(R.string.cortex_term_write_failed) + "]\n");
    }

    private void saveHistory() {
        if (!historyLoaded) return;
        final List<String> snapshot = history.snapshot();
        historyIo.execute(() -> historyRepository.save(snapshot));
    }

    private void append(String text) {
        if (text == null || text.isEmpty()) return;
        terminal.pending.append(text);
        if (terminal.pending.length() >= PENDING_LIMIT) {
            // Move burst text into the transcript early so pending stays bounded.
            // Drawing still waits for the frame timer below, so the frame rate cannot rise.
            consume();
        }
        if (terminal.flushPosted) return;
        terminal.flushPosted = true;
        // A frame that adds a row is worth drawing at once; a frame that only rewrites the row it
        // is on replaces what the screen already shows, so the slower gap applies to it.
        final long gap = text.indexOf('\n') >= 0 ? FRAME_MS : QUIET_FRAME_MS;
        main.postDelayed(() -> {
            terminal.flushPosted = false;
            consume();
            notifyOutput();
        }, gap);
    }

    private void consume() {
        terminal.consume(terminal.pending, AnsiStripper.CLEAR_TO_END, AnsiStripper.CLEAR_SCREEN,
                AnsiStripper.CURSOR_UP);
        terminal.pending.setLength(0);
    }

    private void notifyOutput() {
        if (observer != null) observer.onOutputReady();
    }

    private void notifyActive() {
        if (observer != null) observer.onActiveChanged();
        syncSessionService();
    }

    /** A live shell has to keep running after the screen that opened it is gone. */
    private void syncSessionService() {
        if (context == null) return;
        if (terminal.pty != null || terminal.opening) TerminalSessionService.acquire(context);
        else TerminalSessionService.release(context);
    }
}
