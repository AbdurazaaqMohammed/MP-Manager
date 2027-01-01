package io.github.abdurazaaqmohammed.privilege.adb;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class AdbShellProcessTest {

    /** A daemon side that sends scripted bytes a few at a time. */
    private static final class FakeChannel implements AdbChannel {
        private final ByteQueueStream incoming = new ByteQueueStream(8 << 20, false);
        final ByteArrayOutputStream sent = new ByteArrayOutputStream();

        void daemon(int id, byte[] payload) throws IOException {
            incoming.put(packet(id, payload));
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            return incoming.read(buffer, offset, Math.min(length, 3));
        }

        @Override
        public synchronized void write(byte[] data) {
            sent.write(data, 0, data.length);
        }

        @Override
        public void close() {
            incoming.end();
        }
    }

    private static byte[] packet(int id, byte[] payload) {
        byte[] out = new byte[5 + payload.length];
        out[0] = (byte) id;
        for (int i = 0; i < 4; i++) out[1 + i] = (byte) (payload.length >>> (8 * i));
        System.arraycopy(payload, 0, out, 5, payload.length);
        return out;
    }

    private static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[64];
        for (int n; (n = in.read(buffer)) >= 0; ) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    private static byte[] text(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void separatesStreamsAndReportsTheExitCode() throws Exception {
        FakeChannel channel = new FakeChannel();
        CountDownLatch lost = new CountDownLatch(1);
        AdbShellProcess process = new AdbShellProcess(channel, lost::countDown);
        channel.daemon(AdbShellProcess.STDOUT, text("listing"));
        channel.daemon(AdbShellProcess.STDERR, text("denied"));
        channel.daemon(AdbShellProcess.EXIT, new byte[]{2});
        assertEquals(2, process.waitFor());
        assertArrayEquals(text("listing"), drain(process.getInputStream()));
        assertArrayEquals(text("denied"), drain(process.getErrorStream()));
        assertEquals(1, lost.getCount());
    }

    @Test
    public void cutConnectionIsNotASuccess() throws Exception {
        FakeChannel channel = new FakeChannel();
        CountDownLatch lost = new CountDownLatch(1);
        AdbShellProcess process = new AdbShellProcess(channel, lost::countDown);
        channel.daemon(AdbShellProcess.STDOUT, text("half"));
        channel.close();
        assertEquals(AdbShellProcess.CONNECTION_LOST, process.waitFor());
        assertTrue(lost.await(5, TimeUnit.SECONDS));
    }

    @Test
    public void runningProcessHasNoExitValue() throws Exception {
        AdbShellProcess process = new AdbShellProcess(new FakeChannel(), null);
        assertThrows(IllegalThreadStateException.class, process::exitValue);
        assertEquals(false, process.waitForTimeout(10, TimeUnit.MILLISECONDS));
        process.destroy();
    }

    @Test
    public void stdinIsFramedInChunksAndClosed() throws Exception {
        FakeChannel channel = new FakeChannel();
        AdbShellProcess process = new AdbShellProcess(channel, null);
        byte[] data = new byte[70_000];
        try (OutputStream out = process.getOutputStream()) {
            out.write(data);
        }
        // Three data packets plus the close packet, five header bytes each.
        assertEquals(data.length + 4 * 5, channel.sent.size());
        byte[] sent = channel.sent.toByteArray();
        assertEquals(AdbShellProcess.CLOSE_STDIN, sent[sent.length - 5]);
        process.destroy();
    }
}
