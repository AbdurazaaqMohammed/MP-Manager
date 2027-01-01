package io.github.abdurazaaqmohammed.feature.system.linux;

import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import org.cortex.terminal.pty.PtyNative;

import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalInputGate;

/**
 * One interactive shell of the rootfs, on a real terminal.
 *
 * <p>{@link CortexRuntime#start} runs a command and gives back its pipes, which is enough for
 * {@code sh -c}: the command cannot ask anything, and programs that look at a terminal to decide
 * how to behave see a pipe instead. This class starts {@code /bin/sh -i} on the PTY that
 * {@code libcortex-pty.so} creates, so the shell has a controlling terminal, line editing, job
 * control and window size, and the bytes it writes are the terminal's own.
 *
 * <p>The descriptor is read on a thread of its own: a blocking read cannot share the app's
 * executors without pinning one of their threads for as long as the shell lives. Closing is done
 * by that thread too — after the process group is killed the read ends, and only then is the
 * descriptor closed, so the descriptor is never closed under a read that still uses it.
 */
public final class CortexPtySession {

    /** Where the shell's output and its end are reported; both are called off the main thread. */
    public interface Listener {

        /** Text ready for the screen: escape sequences removed, {@code \r} and {@code \b} kept. */
        void onOutput(String text);

        /** The shell is gone; {@code code} is its exit code, or minus the signal that ended it. */
        void onExit(int code);
    }

    /**
     * SIGKILL, for a session that is being torn down: an interrupt is typed into the terminal
     * instead, so that only the foreground program is stopped and the shell survives it.
     */
    private static final int SIGKILL = 9;

    /** Bytes asked for per read; the decoder keeps what it cannot decode yet. */
    private static final int READ_CHUNK = 8192;

    private final Listener listener;

    private final int masterFd;

    private final ParcelFileDescriptor terminal;

    private final int pid;

    private final Object writeLock = new Object();
    private final TerminalInputGate inputGate = new TerminalInputGate();

    private volatile boolean closed;

    private volatile boolean started;

    private volatile boolean finished;

    private volatile int rows;

    private volatile int cols;

    private volatile int widthPx;

    private volatile int heightPx;

    private CortexPtySession(
            int masterFd, int pid, int rows, int cols, int widthPx, int heightPx, Listener listener) {
        this.masterFd = masterFd;
        this.terminal = ParcelFileDescriptor.adoptFd(masterFd);
        this.pid = pid;
        this.rows = rows;
        this.cols = cols;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.listener = listener;
    }

    /**
     * Starts reading, which begins the session. It is called by the owner once it holds this
     * object: a shell that ends at once reports its exit from the read thread, and that report
     * must find the owner already pointing at the session, or the screen is left waiting for a
     * shell that is already gone.
     */
    public void start() {
        if (started) {
            return;
        }
        started = true;
        AppExecutors.startDaemon("cortex-pty", this::readLoop);
    }

    /**
     * Starts a shell in the rootfs on a new terminal.
     *
     * @param rows,cols the size the shell is told it has; {@link #resize} changes it later
     * @throws IOException when the runtime is not there, no rootfs is installed, or no terminal
     *                     could be created
     */
    public static CortexPtySession open(
            Context context, int rows, int cols, int widthPx, int heightPx, Listener listener)
            throws IOException {
        if (!CortexRuntime.isRuntimeShipped(context)) {
            throw new IOException("Cortex runtime libraries are missing from " + CortexRuntime.RUN_SO);
        }
        if (!CortexRuntime.isRootfsInstalled(context)) {
            throw new IOException("No rootfs installed at " + CortexRuntime.rootfsDir(context));
        }
        CortexRuntime.ensureHookLibrary(context);
        CortexRuntime.ensureSudoShim(context);
        int[] created = PtyNative.createPty(
                CortexRuntime.shellFile(context).getAbsolutePath(),
                new String[]{"-l", "-i"},
                CortexRuntime.interactiveEnvironment(context),
                CortexRuntime.homeDir(context).getAbsolutePath(),
                rows, cols, widthPx, heightPx);
        if (created == null || created.length < 2 || created[0] < 0 || created[1] <= 0) {
            throw new IOException("Cannot open a terminal in the rootfs");
        }
        CortexPtySession session = new CortexPtySession(
                created[0], created[1], rows, cols, widthPx, heightPx, listener);
        try {
            FileDescriptor fd = session.terminal.getFileDescriptor();
            int flags = Os.fcntlInt(fd, OsConstants.F_GETFL, 0);
            Os.fcntlInt(fd, OsConstants.F_SETFL, flags | OsConstants.O_NONBLOCK);
        } catch (ErrnoException error) {
            session.close();
            throw new IOException("Cannot configure terminal input", error);
        }
        return session;
    }

    /** True while the shell is still there; a session is used once. */
    public boolean isOpen() {
        return !closed;
    }

    /**
     * Writes to the terminal, as typing would; a command ends with {@code \r}. False when the
     * bytes did not go out, which is how a line typed into a dead terminal is noticed.
     */
    public boolean write(String text) {
        return write(text, inputGate.snapshot(), false);
    }

    private boolean write(String text, int epoch, boolean control) {
        if (text == null || text.isEmpty()) {
            return true;
        }
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        long deadline = control ? System.nanoTime() + 1000000000L : Long.MAX_VALUE;
        synchronized (writeLock) {
            if (closed) {
                return false;
            }
            FileDescriptor fd = terminal.getFileDescriptor();
            int offset = 0;
            try {
                while (offset < data.length) {
                    if (closed || !inputGate.permits(epoch, control)
                            || (control && System.nanoTime() >= deadline)) return false;
                    int written;
                    try {
                        written = Os.write(fd, data, offset, Math.min(1024, data.length - offset));
                    } catch (ErrnoException error) {
                        if (error.errno != OsConstants.EAGAIN && error.errno != OsConstants.EINTR)
                            return false;
                        // The terminal has no room: wait for it without holding the lock, so an
                        // interrupt typed meanwhile still reaches the shell.
                        waitForRoom();
                        continue;
                    } catch (InterruptedIOException interrupted) {
                        // A signal arrived mid-write; what is left of the buffer still goes out.
                        continue;
                    }
                    if (written <= 0) {
                        return false;
                    }
                    offset += written;
                }
            } catch (RuntimeException error) {
                // Nothing more of the line goes out; the read loop reports why.
                return false;
            }
            return true;
        }
    }

    /**
     * Interrupts whatever runs in the shell by typing the interrupt character: the terminal
     * turns it into SIGINT for the foreground process group, so a running {@code apt} stops and
     * the shell itself survives.
     */
    public void interrupt() {
        int epoch = inputGate.interrupt();
        try {
            write("\u0003", epoch, true);
        } finally {
            inputGate.completeInterrupt();
        }
    }

    /** Tells the shell and its programs their new size, after a rotation or a keyboard. */
    public void resize(int rows, int cols, int widthPx, int heightPx) {
        if (closed || rows <= 0 || cols <= 0) {
            return;
        }
        if (rows == this.rows && cols == this.cols
                && widthPx == this.widthPx && heightPx == this.heightPx) {
            return;
        }
        this.rows = rows;
        this.cols = cols;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        try {
            PtyNative.setPtyWindowSize(masterFd, rows, cols, widthPx, heightPx);
        } catch (RuntimeException ignored) {
            // The terminal was closed in the meantime.
        }
    }

    /**
     * Ends the session: the whole process group is killed, which ends the blocking read, and the
     * read thread closes the descriptor it owns. {@link Listener#onExit} still runs, so a caller
     * does not have to keep track of both paths.
     */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            PtyNative.killProcess(-pid, SIGKILL);
        } catch (RuntimeException ignored) {
            // Already gone.
        }
        if (!started) {
            // Nothing is reading, so nothing else would release the descriptor or reap the group.
            AppExecutors.io().execute(this::finish);
        }
    }

    /**
     * Reads until the terminal reports the shell is gone. The bytes are decoded with a decoder
     * that holds an unfinished multi-byte sequence for the next read: decoding each chunk on its
     * own tears every UTF-8 character that straddles two reads.
     */
    private void readLoop() {
        byte[] chunk = new byte[READ_CHUNK];
        // A character split across two reads is kept here: the decoder leaves its bytes in the
        // buffer and the next read continues them, which is what stops a multi-byte character
        // from being torn in half at a boundary.
        ByteBuffer bytes = ByteBuffer.allocate(READ_CHUNK + 8);
        CharBuffer chars = CharBuffer.allocate(READ_CHUNK);
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE);
        AnsiStripper stripper = new AnsiStripper();
        FileDescriptor fd = terminal.getFileDescriptor();
        try {
            while (!closed) {
                int read;
                try {
                    read = Os.read(fd, chunk, 0, chunk.length);
                } catch (ErrnoException error) {
                    if (error.errno == OsConstants.EINTR) {
                        // A signal cut the read short; the shell is still there.
                        continue;
                    }
                    if (error.errno == OsConstants.EAGAIN) {
                        // The descriptor is not blocking: wait a moment instead of spinning.
                        pauseBriefly();
                        continue;
                    }
                    // EIO once the other side of the terminal closed.
                    break;
                } catch (InterruptedIOException retry) {
                    // A signal interrupted the read, not the shell: ending here is what made the
                    // screen stop after the first prompt, long before the shell itself was gone.
                    continue;
                }
                if (read <= 0) {
                    break;
                }
                bytes.put(chunk, 0, read);
                bytes.flip();
                chars.clear();
                if (decoder.decode(bytes, chars, false).isError()) {
                    // REPLACE is set, so this cannot happen; stop instead of spinning on it.
                    break;
                }
                bytes.compact();
                chars.flip();
                String text = stripper.feed(chars.toString());
                if (!text.isEmpty() && !closed) {
                    listener.onOutput(text);
                }
            }
        } finally {
            finish();
        }
    }

    /** Gives the terminal a moment before it is read again, without holding a lock. */
    private static void pauseBriefly() {
        try {
            Thread.sleep(5L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Waits for the terminal to accept bytes. Called while the write lock is held, so the wait
     * releases it: an interrupt that another thread writes reaches the shell during the wait
     * instead of queueing behind a paste that the terminal is not reading.
     */
    private void waitForRoom() {
        try {
            writeLock.wait(5L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Releases the terminal and reports the exit. Whichever path ends the session calls this, so
     * the descriptor is closed once and the process group is reaped once.
     */
    private void finish() {
        synchronized (writeLock) {
            if (finished) {
                return;
            }
            finished = true;
        }
        closed = true;
        try {
            terminal.close();
        } catch (IOException ignored) {
            // Nothing left to release.
        }
        int code = 0;
        try {
            code = PtyNative.waitForProcess(pid);
        } catch (RuntimeException ignored) {
            // The process was already reaped.
        }
        // Report exits only after the owner starts a successfully opened session.
        if (started) listener.onExit(code);
    }
}
