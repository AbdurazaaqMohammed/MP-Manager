package io.github.abdu.privilege.internal;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.privilege.internal.MpioServeClient;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.RootManager;

public class MpioServeProtocolTest {

    @Test
    public void parseServeListStreamHandlesEntriesWeirdNamesSymlinksAndEmptyDir() throws Exception {
        String weirdName = "bad\nline\037name with spaces";
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        writeNul(raw, "E 1 0 0 0 1700000000000 755");
        writeNul(raw, "system");
        writeNul(raw, "E 0 1 0 4096 1700000001000 644");
        writeNul(raw, weirdName);
        writeNul(raw, "E 1 0 1 0 1700000002000 755");
        writeNul(raw, "bin");
        writeNul(raw, "E 0 1 1 0 1700000003000 777");
        writeNul(raw, "broken");
        writeNul(raw, "OK");

        File[] files = MpioServeClient.parseServeListStream(
                new ByteArrayInputStream(raw.toByteArray()), "/", new ByteArrayOutputStream());
        assertNotNull(files);
        assertEquals(4, files.length);

        RootFile sys = (RootFile) files[0];
        assertEquals(new File("/system").getAbsolutePath(), sys.getAbsolutePath());
        assertTrue(sys.isDirectory());
        assertFalse(sys.isFile());
        assertFalse(sys.isLink());
        assertEquals("755", sys.getRootMode());
        assertEquals(1700000000000L, sys.lastModified());

        RootFile weird = (RootFile) files[1];
        assertEquals(weirdName, weird.getName());
        assertFalse(weird.isDirectory());
        assertTrue(weird.isFile());
        assertEquals(4096L, weird.length());

        RootFile bin = (RootFile) files[2];
        assertEquals("bin", bin.getName());
        assertTrue(bin.isDirectory());
        assertTrue(bin.isLink());

        RootFile broken = (RootFile) files[3];
        assertEquals("broken", broken.getName());
        assertFalse(broken.isDirectory());
        assertTrue(broken.isFile());
        assertTrue(broken.isLink());

        // Valid empty directory returns zero-length array, not null.
        ByteArrayOutputStream emptyRaw = new ByteArrayOutputStream();
        writeNul(emptyRaw, "OK");
        File[] empty = MpioServeClient.parseServeListStream(
                new ByteArrayInputStream(emptyRaw.toByteArray()), "/empty", new ByteArrayOutputStream());
        assertNotNull(empty);
        assertEquals(0, empty.length);
    }

    @Test
    public void parseServeListStreamReturnsNullOnErrAndKeepsStreamAligned() throws Exception {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        writeNul(raw, "ERR");
        writeNul(raw, "13");
        writeNul(raw, "OK");

        ByteArrayInputStream in = new ByteArrayInputStream(raw.toByteArray());
        ByteArrayOutputStream scratch = new ByteArrayOutputStream();
        assertNull(MpioServeClient.parseServeListStream(in, "/forbidden", scratch));
        File[] next = MpioServeClient.parseServeListStream(in, "/ok_empty", scratch);
        assertNotNull(next);
        assertEquals(0, next.length);
    }

    @Test
    public void parseServeStatDistinguishesEnoentFromPermissionError() throws Exception {
        ByteArrayOutputStream okRaw = new ByteArrayOutputStream();
        writeNul(okRaw, "S 1 0 1 1 512 1700000005000 644");
        RootManager.RootEntry entry = MpioServeClient.parseServeStatResponse(
                new ByteArrayInputStream(okRaw.toByteArray()), "/system/foo", new ByteArrayOutputStream());
        assertNotNull(entry);
        assertTrue(entry.exists());
        assertFalse(entry.isDirectory());
        assertTrue(entry.isFile());
        assertEquals(512L, entry.length());
        assertEquals(1700000005000L, entry.lastModified());
        assertEquals("644", entry.mode());

        ByteArrayOutputStream enoentRaw = new ByteArrayOutputStream();
        writeNul(enoentRaw, "ERR");
        writeNul(enoentRaw, "2");
        RootManager.RootEntry missing = MpioServeClient.parseServeStatResponse(
                new ByteArrayInputStream(enoentRaw.toByteArray()), "/missing", new ByteArrayOutputStream());
        assertNotNull(missing);
        assertFalse(missing.exists());

        ByteArrayOutputStream eaccesRaw = new ByteArrayOutputStream();
        writeNul(eaccesRaw, "ERR");
        writeNul(eaccesRaw, "13");
        assertNull(MpioServeClient.parseServeStatResponse(
                new ByteArrayInputStream(eaccesRaw.toByteArray()), "/restricted", new ByteArrayOutputStream()));
    }

    @Test
    public void serveClientCachesLegacyUnsupportedBinaryHandshakeFailure() {
        AtomicInteger launches = new AtomicInteger();
        MpioServeClient client = new MpioServeClient(globalNs -> {
            launches.incrementAndGet();
            return new Process() {
                @Override public OutputStream getOutputStream() { return new ByteArrayOutputStream(); }
                @Override public InputStream getInputStream() { return new ByteArrayInputStream(new byte[0]); }
                @Override public InputStream getErrorStream() {
                    return new ByteArrayInputStream("Unknown command: serve\n".getBytes(StandardCharsets.UTF_8));
                }
                @Override public int waitFor() { return 1; }
                @Override public int exitValue() { return 1; }
                @Override public void destroy() {}
            };
        });

        assertNull(client.listDir("/system", false));
        assertTrue(client.isUnsupported());
        assertNull(client.listDir("/vendor", false));
        assertEquals(1, launches.get());
    }

    @Test
    public void serveClientReusesDaemonAcrossNamespaceAndRecyclesOnNamespaceChange() throws Exception {
        AtomicInteger launches = new AtomicInteger();
        MpioServeClient client = new MpioServeClient(globalNs -> new FakeServeProcess(launches.incrementAndGet()));

        File[] first = client.listDir("/empty", false);
        File[] second = client.listDir("/empty", false);
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(1, launches.get());

        // Switching mount namespace mode must cleanly recycle the daemon once.
        File[] third = client.listDir("/empty", true);
        assertNotNull(third);
        assertEquals(2, launches.get());
    }

    @Test
    public void parseServeDirStatsAndBatchResponsesAndLegacyFallback() throws Exception {
        ByteArrayOutputStream okRaw = new ByteArrayOutputStream();
        writeNul(okRaw, "D 0 12345 10 3 1 0");
        MpioServeClient.ServeDirStats stats = MpioServeClient.parseServeDirStats(
                new ByteArrayInputStream(okRaw.toByteArray()), new ByteArrayOutputStream());
        assertNotNull(stats);
        assertFalse(stats.timedOut());
        assertTrue(stats.isCompleteMeasure());
        assertEquals(12345L, stats.bytes());
        assertEquals(10L, stats.files());
        assertEquals(3L, stats.dirs());

        ByteArrayOutputStream batchRaw = new ByteArrayOutputStream();
        writeNul(batchRaw, "I 0 0 4096 2 1 0 0");
        writeNul(batchRaw, "I 1 1 512 1 1 0 0");
        writeNul(batchRaw, "I 2 0 0 0 0 0 1");
        writeNul(batchRaw, "OK");
        java.util.List<String> paths = java.util.Arrays.asList("/data/a", "/data/big", "/missing");
        java.util.Map<String, MpioServeClient.ServeDirStats> batch =
                MpioServeClient.parseServeBatchDirStats(
                        new ByteArrayInputStream(batchRaw.toByteArray()),
                        paths,
                        new ByteArrayOutputStream());
        assertNotNull(batch);
        assertEquals(3, batch.size());
        assertTrue(batch.get("/data/a").isCompleteMeasure());
        assertEquals(4096L, batch.get("/data/a").bytes());
        assertTrue(batch.get("/data/big").timedOut());
        assertFalse(batch.get("/data/big").isCompleteMeasure());
        assertFalse(batch.get("/missing").isCompleteMeasure());

        // Legacy v1 daemon must cleanly decline D/B without sending desynchronizing commands.
        MpioServeClient v1Client = new MpioServeClient(globalNs -> new FakeServeProcess(99, 1));
        assertNull(v1Client.dirStats("/data/a", false, 1000L));
        assertFalse(v1Client.supportsDirSize());
        assertNull(v1Client.dirSizesBatch(paths, false, 1000L, 2000L));

        // v2 daemon handles both dirStats and dirSizesBatch over persistent stream.
        MpioServeClient v2Client = new MpioServeClient(globalNs -> new FakeServeProcess(100, 2));
        MpioServeClient.ServeDirStats dRes = v2Client.dirStats("/data/a", false, 1500L);
        assertNotNull(dRes);
        assertTrue(v2Client.supportsDirSize());
        assertEquals(8192L, dRes.bytes());
        java.util.Map<String, MpioServeClient.ServeDirStats> bRes =
                v2Client.dirSizesBatch(paths, false, 1000L, 3000L);
        assertNotNull(bRes);
        assertEquals(3, bRes.size());
        assertEquals(1000L, bRes.get("/data/a").bytes());
        assertEquals(1001L, bRes.get("/data/big").bytes());
    }

    @Test
    public void serveV3ParsersAndClientRoundTripWorkCleanly() throws Exception {
        // Extended stat parser
        ByteArrayOutputStream rawX = new ByteArrayOutputStream();
        writeNul(rawX, "X 1 0 1 1 512 1700000009000 755 1000 1000");
        writeNul(rawX, "shell");
        writeNul(rawX, "shell");
        writeNul(rawX, "/data/target");
        writeNul(rawX, "u:object_r:app_data_file:s0");
        MpioServeClient.ExtendedStat ext = MpioServeClient.parseServeStatExtResponse(
                new ByteArrayInputStream(rawX.toByteArray()), new ByteArrayOutputStream());
        assertNotNull(ext);
        assertTrue(ext.exists());
        assertTrue(ext.isLink());
        assertEquals(512L, ext.size());
        assertEquals("shell", ext.owner());
        assertEquals("/data/target", ext.linkTarget());
        assertEquals("u:object_r:app_data_file:s0", ext.selinuxContext());

        // Statvfs & hash parsers
        ByteArrayOutputStream rawV = new ByteArrayOutputStream();
        writeNul(rawV, "V 100000 40000 35000");
        MpioServeClient.DiskSpace ds = MpioServeClient.parseServeStatvfsResponse(
                new ByteArrayInputStream(rawV.toByteArray()), new ByteArrayOutputStream());
        assertNotNull(ds);
        assertEquals(100000L, ds.totalBytes());
        assertEquals(35000L, ds.availBytes());

        ByteArrayOutputStream rawH = new ByteArrayOutputStream();
        writeNul(rawH, "H 0d4a1185 md5val sha1val sha256val sha512val");
        MpioServeClient.HashResult hr = MpioServeClient.parseServeHashResponse(
                new ByteArrayInputStream(rawH.toByteArray()), new ByteArrayOutputStream());
        assertNotNull(hr);
        assertEquals("0d4a1185", hr.crc32());
        assertEquals("sha256val", hr.sha256());

        // Find stream parser
        ByteArrayOutputStream rawF = new ByteArrayOutputStream();
        writeNul(rawF, "F 0 1 0 123 1700000000000 644");
        writeNul(rawF, "/data/a.txt");
        writeNul(rawF, "OK");
        List<MpioServeClient.FindEntry> hits = new ArrayList<>();
        assertTrue(MpioServeClient.parseServeFindStream(
                new ByteArrayInputStream(rawF.toByteArray()), new ByteArrayOutputStream(),
                hits::add, () -> false));
        assertEquals(1, hits.size());
        assertEquals("/data/a.txt", hits.get(0).path());
        assertEquals(123L, hits.get(0).size());

        // Read stream parser (exact binary bytes without trailing delimiter)
        ByteArrayOutputStream rawRd = new ByteArrayOutputStream();
        writeNul(rawRd, "DATA 5");
        rawRd.write(new byte[]{1, 0, 2, 0, 3});
        ByteArrayOutputStream rdOut = new ByteArrayOutputStream();
        assertEquals(5L, MpioServeClient.parseServeReadStream(
                new ByteArrayInputStream(rawRd.toByteArray()), rdOut, new ByteArrayOutputStream()));
        assertArrayEquals(new byte[]{1, 0, 2, 0, 3}, rdOut.toByteArray());

        // Full v3 client round-trip via FakeServeProcess(id, 3)
        MpioServeClient v3 = new MpioServeClient(globalNs -> new FakeServeProcess(200, 3));
        assertEquals(0, v3.rename("/a", "/b", false));
        assertTrue(v3.supportsV3());
        assertEquals(0, v3.mkdir("/dir", "755", false));
        assertEquals(0, v3.touch("/file", 1700000000000L, false));
        assertEquals(0, v3.symlink("/tgt", "/lnk", true, false));
        assertEquals(0, v3.chmod("/file", "644", false, false));
        assertEquals(0, v3.chown("/file", "1000", "1000", false, false));
        assertNotNull(v3.statExtended("/a", false));
        assertNotNull(v3.statvfs("/", false));
        assertNotNull(v3.hashFile("/a", false));

        List<MpioServeClient.FindEntry> found = new ArrayList<>();
        assertTrue(v3.find("/", "q", 1, "", -1, -1, 50, false, found::add, () -> false));
        assertEquals(1, found.size());

        ByteArrayOutputStream clientRead = new ByteArrayOutputStream();
        assertEquals(4L, v3.readBytes("/a", clientRead, 1024, false));
        assertArrayEquals(new byte[]{10, 0, 20, 30}, clientRead.toByteArray());

        File temp = File.createTempFile("mpio-wr-", ".bin");
        try {
            java.nio.file.Files.write(temp.toPath(), new byte[]{7, 8, 9});
            assertEquals(0, v3.writeBytes(temp, "/dest", false));
        } finally {
            temp.delete();
        }
    }

    private static void writeNul(ByteArrayOutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
        out.write(0);
    }

    private static final class FakeServeProcess extends Process {
        private final PipedInputStream clientIn = new PipedInputStream();
        private final PipedOutputStream serverOut;
        private final PipedOutputStream clientOut;
        private final PipedInputStream serverIn = new PipedInputStream();
        private volatile boolean alive = true;

        FakeServeProcess(int id) throws IOException {
            this(id, 1);
        }

        FakeServeProcess(int id, int version) throws IOException {
            this.serverOut = new PipedOutputStream(clientIn);
            this.clientOut = new PipedOutputStream(serverIn);
            Thread worker = new Thread(() -> {
                try {
                    serverOut.write(("MPIO_SERVE " + version + "\n").getBytes(StandardCharsets.UTF_8));
                    serverOut.flush();
                    while (alive) {
                        String op = readToken(serverIn);
                        if (op == null) break;
                        if ("Q".equals(op)) {
                            serverOut.write("BYE\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                            break;
                        }
                        if ("L".equals(op)) {
                            readToken(serverIn);
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("D".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            serverOut.write("D 0 8192 3 1 0 0\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("B".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            int count = Integer.parseInt(readToken(serverIn));
                            for (int i = 0; i < count; i++) {
                                readToken(serverIn);
                                serverOut.write(("I " + i + " 0 " + (1000 + i) + " 1 1 0 0\0")
                                        .getBytes(StandardCharsets.UTF_8));
                            }
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("R".equals(op) || "M".equals(op) || "T".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("K".equals(op) || "CM".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            readToken(serverIn);
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("CO".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            readToken(serverIn);
                            readToken(serverIn);
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("X".equals(op)) {
                            readToken(serverIn);
                            serverOut.write("X 1 0 1 0 11 1700000000000 644 0 0\0root\0root\0\0\0"
                                    .getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("V".equals(op)) {
                            readToken(serverIn);
                            serverOut.write("V 1000 500 400\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("H".equals(op)) {
                            readToken(serverIn);
                            serverOut.write("H 11112222 m s1 s256 s512\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("F".equals(op)) {
                            for (int k = 0; k < 7; k++) readToken(serverIn);
                            serverOut.write("F 0 1 0 9 1700000000000 644\0/hit.txt\0OK\0"
                                    .getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        } else if ("RD".equals(op)) {
                            readToken(serverIn);
                            readToken(serverIn);
                            serverOut.write("DATA 4\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.write(new byte[]{10, 0, 20, 30});
                            serverOut.flush();
                        } else if ("WR".equals(op)) {
                            readToken(serverIn);
                            int len = Integer.parseInt(readToken(serverIn));
                            for (int i = 0; i < len; i++) {
                                if (serverIn.read() < 0) break;
                            }
                            serverOut.write("OK\0".getBytes(StandardCharsets.UTF_8));
                            serverOut.flush();
                        }
                    }
                } catch (IOException ignored) {
                } finally {
                    alive = false;
                }
            }, "fake-mpio-" + id);
            worker.setDaemon(true);
            worker.start();
        }

        private static String readToken(InputStream in) throws IOException {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            for (;;) {
                int b = in.read();
                if (b == -1) return null;
                if (b == 0) return bos.toString(StandardCharsets.UTF_8.name());
                bos.write(b);
            }
        }

        @Override public OutputStream getOutputStream() { return clientOut; }
        @Override public InputStream getInputStream() { return clientIn; }
        @Override public InputStream getErrorStream() { return new ByteArrayInputStream(new byte[0]); }
        @Override public int waitFor() { return 0; }
        @Override public int exitValue() {
            if (alive) throw new IllegalThreadStateException();
            return 0;
        }
        @Override public void destroy() {
            alive = false;
            try { serverOut.close(); } catch (IOException ignored) {}
            try { serverIn.close(); } catch (IOException ignored) {}
        }
    }
}
