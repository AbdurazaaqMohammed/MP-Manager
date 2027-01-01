package io.github.abdurazaaqmohammed.privilege.adb;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * A remote command over the ADB "shell,v2" protocol, seen as a {@link Process}.
 * The protocol keeps stdout and stderr apart and reports the exit code. Each
 * packet is one id byte, a little-endian 32-bit length, then the payload.
 */
public final class AdbShellProcess extends Process {

    public static final String SERVICE = "shell,v2,raw:";
    /** Exit value when the stream ended before the daemon sent one. */
    public static final int CONNECTION_LOST = -1;

    static final int STDIN = 0;
    static final int STDOUT = 1;
    static final int STDERR = 2;
    static final int EXIT = 3;
    static final int CLOSE_STDIN = 4;

    private static final int MAX_CHUNK = 32 * 1024;
    private static final int MAX_PACKET = 1 << 20;

    private final AdbChannel channel;
    private final ByteQueueStream stdout = new ByteQueueStream(4 << 20, false);
    private final ByteQueueStream stderr = new ByteQueueStream(256 << 10, true);
    private final CountDownLatch done = new CountDownLatch(1);
    // One thread for writes keeps socket I/O off the caller, which may be the main thread.
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mp-adb-write");
        t.setDaemon(true);
        return t;
    });
    private final OutputStream stdin = new Stdin();
    private volatile int exitCode = CONNECTION_LOST;

    public AdbShellProcess(AdbChannel channel, Runnable onLost) {
        this.channel = channel;
        Thread pump = new Thread(() -> pump(onLost), "mp-adb-read");
        pump.setDaemon(true);
        pump.start();
    }

    private void pump(Runnable onLost) {
        boolean exited = false;
        try {
            byte[] header = new byte[5];
            while (readFully(header)) {
                int length = (header[1] & 0xff) | (header[2] & 0xff) << 8
                        | (header[3] & 0xff) << 16 | (header[4] & 0xff) << 24;
                if (length < 0 || length > MAX_PACKET) break;
                byte[] payload = new byte[length];
                if (length > 0 && !readFully(payload)) break;
                if (header[0] == STDOUT) {
                    stdout.put(payload);
                } else if (header[0] == STDERR) {
                    stderr.put(payload);
                } else if (header[0] == EXIT && length > 0) {
                    exitCode = payload[0] & 0xff;
                    exited = true;
                    break;
                }
            }
        } catch (IOException ignored) {
            // Reported below through the exit code.
        } finally {
            stdout.end();
            stderr.end();
            done.countDown();
            closeChannel();
            if (!exited && !writer.isShutdown() && onLost != null) onLost.run();
            writer.shutdown();
        }
    }

    private boolean readFully(byte[] target) throws IOException {
        int at = 0;
        while (at < target.length) {
            int n = channel.read(target, at, target.length - at);
            if (n < 0) return false;
            at += n;
        }
        return true;
    }

    private void send(int id, byte[] data, int offset, int length) throws IOException {
        byte[] packet = new byte[5 + length];
        packet[0] = (byte) id;
        for (int i = 0; i < 4; i++) packet[1 + i] = (byte) (length >>> (8 * i));
        System.arraycopy(data, offset, packet, 5, length);
        try {
            Future<?> sent = writer.submit(() -> {
                channel.write(packet);
                return null;
            });
            sent.get(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        } catch (ExecutionException e) {
            throw new IOException("ADB write failed", e.getCause());
        } catch (Exception e) {
            throw new IOException("ADB write failed", e);
        }
    }

    private final class Stdin extends OutputStream {
        private boolean closed;

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public synchronized void write(byte[] data, int offset, int length) throws IOException {
            if (closed) throw new IOException("Stream closed");
            while (length > 0) {
                int chunk = Math.min(length, MAX_CHUNK);
                send(STDIN, data, offset, chunk);
                offset += chunk;
                length -= chunk;
            }
        }

        @Override
        public synchronized void close() throws IOException {
            if (closed) return;
            closed = true;
            if (done.getCount() > 0) send(CLOSE_STDIN, new byte[0], 0, 0);
        }
    }

    @Override
    public OutputStream getOutputStream() {
        return stdin;
    }

    @Override
    public InputStream getInputStream() {
        return stdout;
    }

    @Override
    public InputStream getErrorStream() {
        return stderr;
    }

    @Override
    public int waitFor() throws InterruptedException {
        done.await();
        return exitCode;
    }

    /** Same contract as {@code Process.waitFor(long, TimeUnit)}, which needs API 26. */
    public boolean waitForTimeout(long timeout, TimeUnit unit) throws InterruptedException {
        return done.await(timeout, unit);
    }

    @Override
    public int exitValue() {
        if (done.getCount() > 0) throw new IllegalThreadStateException("process has not exited");
        return exitCode;
    }

    @Override
    public void destroy() {
        writer.shutdown();
        stdout.close();
        stderr.close();
        closeChannel();
        done.countDown();
    }

    private void closeChannel() {
        try {
            channel.close();
        } catch (IOException ignored) {
        }
    }
}
