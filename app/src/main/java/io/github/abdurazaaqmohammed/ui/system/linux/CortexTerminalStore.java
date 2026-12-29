package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.Context;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The shell of the Cortex screen, kept for the process instead of for one screen.
 *
 * <p>A shell that dies whenever the user looks at another app is not a terminal: {@code apt} would
 * have to be started again after every look away. This store is created once and lives on, so the
 * process group, the scrollback, the line being typed and the command history all survive the
 * screen being destroyed. {@link CortexShellActivity} is only a view of it: it attaches when it
 * comes to the front, draws what is here, and detaches when it leaves, after which output keeps
 * folding into the line model without asking any view to draw it.
 *
 * <p>Every field but {@link #session} is read and written on the main thread. Opening a shell,
 * writing to it and closing it go to {@link AppExecutors#dedicatedWorker()}, a single thread, so a
 * key pressed while a command is being written can never overtake it.
 */
public final class CortexTerminalStore {

    /** Output is folded into the line model at most this often. */
    private static final long FLUSH_DELAY_MS = 60L;

    /** A shell flooding the screen is folded less often, which caps the layout cost. */
    private static final long FLUSH_BUSY_MS = 180L;

    /** Pending characters above this mean the shell is flooding. */
    private static final int BUSY_CHARS = 4000;

    /** How long a submitted line may stay unanswered before the transcript says so. */
    private static final long SILENCE_MS = 1500L;

    /** The screen that is showing this terminal, which is what draws it. */
    public interface Host {

        /** Draws the line model; called on the main thread whenever it has grown. */
        void renderTranscript();

        /** The shell opened, ended, or started opening: the status line says which one it is. */
        void onTerminalStateChanged();
    }

    @Nullable
    private static CortexTerminalStore instance;

    /** The terminal of the process: the same store for every screen that shows it. */
    public static synchronized CortexTerminalStore shared() {
        if (instance == null) {
            instance = new CortexTerminalStore();
        }
        return instance;
    }

    /** Finished lines, oldest first, bounded by the {@link CortexShellUiHelper} line cap. */
    final ArrayDeque<String> lines = new ArrayDeque<>();

    /** The line the shell is still writing; a carriage return rewrites it in place. */
    final StringBuilder currentLine = new StringBuilder();

    /** Where the next character lands inside {@link #currentLine}. */
    int cursor;

    /** Lines typed here, oldest first, recalled by the history keys. */
    final List<String> history = new ArrayList<>();

    /** Where the history keys sit: {@code history.size()} means the line being typed. */
    int historyCursor;

    /** Output that was read but has not been folded into the line model yet. */
    private final StringBuilder pending = new StringBuilder();

    /** Lines typed while no shell was live yet; they go out as soon as there is one. */
    private final StringBuilder queuedInput = new StringBuilder();

    @Nullable
    private Context context;

    @Nullable
    private Host host;

    /** The live shell, or null while one is opening and after it has ended. */
    private volatile CortexPtySession session;

    private boolean opening;
    private boolean flushScheduled;

    /** Why the last attempt to open a shell failed, or null if it did not. */
    @Nullable
    private String openError;

    /** True while the last submitted line has produced no output yet. */
    private boolean awaitingReply;

    /** Bumped per submitted line, so a stale silence report cannot fire. */
    private int watchdogToken;

    /** Bumped whenever a shell is replaced, so the exit of an ended one changes nothing. */
    private int generation;

    /** The line in the command row, kept so leaving the screen does not lose what was typed. */
    private String draft = "";

    private final Runnable flushNow = () -> {
        flushScheduled = false;
        flushPending();
        Host attached = host;
        if (attached != null) {
            attached.renderTranscript();
        }
    };

    private CortexTerminalStore() {
    }

    // --- the screen -------------------------------------------------------------------------

    /**
     * Takes this terminal over for one screen. Attaching twice is what happens when a screen is
     * recreated, so it is also what redraws a transcript that grew while nothing was looking.
     */
    void attach(Context screen, Host attached) {
        context = screen.getApplicationContext();
        host = attached;
        AppExecutors.mainHandler().removeCallbacks(flushNow);
        flushScheduled = false;
        flushPending();
        attached.renderTranscript();
        attached.onTerminalStateChanged();
    }

    /** Lets go of a screen that is leaving, leaving the shell and its transcript here. */
    void detach(Host leaving) {
        if (host != leaving) {
            return;
        }
        host = null;
        AppExecutors.mainHandler().removeCallbacks(flushNow);
        flushScheduled = false;
        // Nothing is drawing the transcript now, so what arrived since the last frame folds into
        // the line model: that is the only place it can wait for the next screen to come back.
        flushPending();
    }

    /** Keeps the line being typed, which belongs to the terminal and not to the screen. */
    void saveDraft(@Nullable String line) {
        draft = line == null ? "" : line;
    }

    String draft() {
        return draft;
    }

    boolean hasTranscript() {
        return !lines.isEmpty() || currentLine.length() > 0;
    }

    /** Adds text to the transcript from outside the shell: a hint, a failure, an exit code. */
    void append(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        awaitingReply = false;
        pending.append(text);
        scheduleFlush();
    }

    /**
     * Asks for the transcript to be drawn. With no screen attached the output is folded here and
     * now instead: a shell writing to a terminal nobody is watching must not grow a queue that
     * the next screen would then have to walk through in one frame.
     */
    private void scheduleFlush() {
        if (host == null) {
            flushPending();
            return;
        }
        if (flushScheduled) {
            return;
        }
        flushScheduled = true;
        long delay = pending.length() >= BUSY_CHARS ? FLUSH_BUSY_MS : FLUSH_DELAY_MS;
        AppExecutors.mainHandler().postDelayed(flushNow, delay);
    }

    private void flushPending() {
        if (pending.length() == 0) {
            return;
        }
        cursor = CortexShellUiHelper.writePending(lines, currentLine, cursor, pending);
    }

    /** Empties the transcript, leaving the shell and the history alone. */
    void clear() {
        AppExecutors.mainHandler().removeCallbacks(flushNow);
        flushScheduled = false;
        pending.setLength(0);
        lines.clear();
        currentLine.setLength(0);
        cursor = 0;
        Host attached = host;
        if (attached != null) {
            attached.renderTranscript();
        }
    }

    /** Puts back the tail a killed process saved, for the screen that follows a restart. */
    void restore(String saved) {
        cursor = CortexShellUiHelper.restoreTranscript(lines, currentLine, saved);
    }

    // --- the shell --------------------------------------------------------------------------

    boolean isLive() {
        return session != null;
    }

    boolean isOpening() {
        return opening;
    }

    /** The reason the shell could not be started, shown by the status line until it works. */
    @Nullable
    String openError() {
        return openError;
    }

    /**
     * Starts a shell in the rootfs, once: a shell that is opening, or one that is running, is
     * left alone. Opening touches the file system, so it happens off the main thread.
     */
    void open(int[] size) {
        final Context app = context;
        if (session != null || opening || app == null) {
            return;
        }
        opening = true;
        openError = null;
        final int generation = ++this.generation;
        notifyState();
        AppExecutors.dedicatedWorker().execute(() -> {
            try {
                final CortexPtySession opened = CortexPtySession.open(
                        app, size[0], size[1], size[2], size[3], listener(generation));
                AppExecutors.mainHandler().post(() -> onOpened(opened, generation));
            } catch (Throwable error) {
                final String message = error.getMessage() == null
                        ? error.toString() : error.getMessage();
                AppExecutors.mainHandler().post(() -> onOpenFailed(generation, message));
            }
        });
    }

    /** The listener of one shell. Output and the exit are reported on the read thread. */
    private CortexPtySession.Listener listener(final int generation) {
        return new CortexPtySession.Listener() {
            @Override
            public void onOutput(String text) {
                AppExecutors.mainHandler().post(() -> append(text));
            }

            @Override
            public void onExit(final int code) {
                AppExecutors.mainHandler().post(() -> onExited(generation, code));
            }
        };
    }

    private void onOpened(CortexPtySession opened, int generation) {
        opening = false;
        if (generation != this.generation) {
            // A new session was asked for while this one opened: it goes before it is shown, and
            // the read still has to run once for the terminal to be released.
            opened.start();
            opened.close();
            return;
        }
        session = opened;
        openError = null;
        // Started once this field points at it: a shell that ends at once reports its exit from
        // the read thread, and that report has to find the field already set.
        opened.start();
        sendQueued();
        notifyState();
    }

    private void onOpenFailed(int generation, String message) {
        if (generation != this.generation) {
            return;
        }
        opening = false;
        // Kept as well as written: the status line has to say why the shell is not there, and
        // the transcript alone is easy to miss when the shell never drew a prompt.
        openError = message;
        append("\n" + message + "\n");
        notifyState();
    }

    /**
     * Takes the report of a shell that ended. A shell that was replaced still reports the exit it
     * was closed with; that report belongs to a shell nobody drives any more, and taking it for
     * the end of the live one would leave the screen waiting on a shell that is running.
     */
    private void onExited(int generation, int code) {
        if (generation != this.generation) {
            return;
        }
        session = null;
        append("\n[" + text(R.string.cortex_exit_code, code) + "]\n");
        notifyState();
    }

    private void notifyState() {
        Host attached = host;
        if (attached != null) {
            attached.onTerminalStateChanged();
        }
    }

    /** Sends a typed line, or one key of the bar. The write blocks on a full buffer, so not here. */
    void send(String data, boolean expectReply) {
        final CortexPtySession current = session;
        if (current == null) {
            return;
        }
        awaitingReply = expectReply;
        if (expectReply) {
            armSilenceReport();
        }
        AppExecutors.dedicatedWorker().execute(() -> {
            if (!current.write(data)) {
                AppExecutors.mainHandler().post(() -> {
                    awaitingReply = false;
                    append("\n[" + text(R.string.cortex_term_write_failed) + "]\n");
                });
            }
        });
    }

    void interrupt() {
        final CortexPtySession current = session;
        if (current != null) {
            AppExecutors.dedicatedWorker().execute(current::interrupt);
        }
    }

    void resize(int[] size) {
        final CortexPtySession current = session;
        if (current != null) {
            current.resize(size[0], size[1], size[2], size[3]);
        }
    }

    /** Keeps a line typed before the shell was live: it goes out the moment there is one. */
    void queue(String data) {
        queuedInput.append(data);
    }

    private void sendQueued() {
        if (queuedInput.length() == 0) {
            return;
        }
        final String block = queuedInput.toString();
        queuedInput.setLength(0);
        final CortexPtySession target = session;
        if (target != null) {
            AppExecutors.dedicatedWorker().execute(() -> target.write(block));
        }
    }

    /** Ends the shell and starts a new one: the transcript of the old one goes with it. */
    void restart(int[] size) {
        if (opening) {
            // A shell that is still opening has not run a line yet: there is nothing to restart.
            return;
        }
        clear();
        // The shell being left must not report its exit as the end of the one that replaces it.
        generation++;
        final CortexPtySession current = session;
        session = null;
        if (current != null) {
            // Off the main thread: closing a terminal waits for the read it is blocked in.
            AppExecutors.dedicatedWorker().execute(current::close);
        }
        open(size);
        notifyState();
    }

    /**
     * Reports a line that produced no output at all. Without this a terminal that took the bytes
     * but never answered looks exactly like one that ignored them.
     */
    private void armSilenceReport() {
        final int token = ++watchdogToken;
        AppExecutors.mainHandler().postDelayed(() -> {
            if (token != watchdogToken || !awaitingReply) {
                return;
            }
            awaitingReply = false;
            append("\n[" + text(R.string.cortex_term_silent) + "]\n");
        }, SILENCE_MS);
    }

    private String text(int id, Object... args) {
        Context app = context;
        return app == null ? "" : app.getString(id, args);
    }
}