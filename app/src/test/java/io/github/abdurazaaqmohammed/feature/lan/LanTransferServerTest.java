package io.github.abdurazaaqmohammed.feature.lan;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** End-to-end request handling for {@link LanTransferServer} over loopback. */
public class LanTransferServerTest {

    private static final String PIN = "482913";
    private static final String HOST = "127.0.0.1";

    private final LanTransferClient client = new LanTransferClient();
    private File root;
    private File incoming;
    private LanTransferServer server;

    @Before
    public void setUp() throws Exception {
        root = File.createTempFile("lan-transfer", ".dir");
        assertTrue(root.delete());
        assertTrue(root.mkdirs());
        incoming = new File(root, "incoming");
        server = new LanTransferServer(incoming, "Test peer", PIN, 0);
        server.start();
        assertTrue("server must bind", server.port() > 0);
    }

    @After
    public void tearDown() {
        if (server != null) server.close();
        deleteRecursively(root);
    }

    @Test
    public void infoIsPublicAndReportsProtocolRevision() throws Exception {
        LanTransferClient.Info info = client.info(HOST, server.port());

        assertEquals("Test peer", info.name());
        assertEquals(LanTransferProtocol.VERSION, info.version());
    }

    @Test
    public void sharesAreHiddenWithoutTheSessionPin() throws Exception {
        server.share(write("shared.bin", 256));
        try {
            client.shares(HOST, server.port(), "000000");
            fail("wrong PIN must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("401"));
        }
        try {
            client.shares(HOST, server.port(), null);
            fail("missing PIN must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("401"));
        }
        assertEquals(1, client.shares(HOST, server.port(), PIN).size());
    }

    @Test
    public void uploadStoresExactBytesAndReportsTheSavedName() throws Exception {
        File source = write("payload.bin", 96 * 1024);

        LanTransferClient.UploadResult result =
                client.upload(HOST, server.port(), PIN, source, null);

        assertEquals("payload.bin", result.name());
        assertEquals(source.length(), result.bytes());
        File saved = new File(incoming, "payload.bin");
        assertTrue(saved.isFile());
        assertArrayEquals(Files.readAllBytes(source.toPath()),
                Files.readAllBytes(saved.toPath()));
    }

    @Test
    public void uploadNamesStripPathComponents() {
        assertEquals("outside.bin", LanTransferServer.safeName("../../outside.bin"));
        assertEquals("evil.bin", LanTransferServer.safeName("..\\..\\evil.bin"));
        assertEquals("received.bin", LanTransferServer.safeName("../"));
        assertEquals("received.bin", LanTransferServer.safeName(""));
        assertTrue(LanTransferServer.safeName("a".repeat(200)).length() <= 128);
    }

    @Test
    public void repeatedNameIsStoredBesideTheExistingFile() throws Exception {
        File source = write("same.bin", 64);

        assertEquals("same.bin",
                client.upload(HOST, server.port(), PIN, source, null).name());
        assertEquals("same (1).bin",
                client.upload(HOST, server.port(), PIN, source, null).name());
        assertTrue(new File(incoming, "same.bin").isFile());
        assertTrue(new File(incoming, "same (1).bin").isFile());
    }

    @Test
    public void sharedFileDownloadsBackWithMatchingBytes() throws Exception {
        File shared = write("remote.bin", 200 * 1024);
        server.share(shared);
        LanTransferClient.Share listed =
                client.shares(HOST, server.port(), PIN).get(0);
        File destination = new File(root, "downloaded.bin");

        client.download(HOST, server.port(), PIN, listed, destination, (done, total) -> {
            assertTrue(done <= total || total < 0);
        });

        assertArrayEquals(Files.readAllBytes(shared.toPath()),
                Files.readAllBytes(destination.toPath()));
    }

    @Test
    public void textUploadUsesAUTF8Payload() throws Exception {
        String text = "line one\nline two — ünïcode\n";

        LanTransferClient.UploadResult result = client.uploadText(
                HOST, server.port(), PIN, "note.txt", text, null);

        assertEquals("note.txt", result.name());
        assertEquals(text, new String(
                Files.readAllBytes(new File(incoming, "note.txt").toPath()),
                StandardCharsets.UTF_8));
    }

    @Test
    public void unshareRemovesTheDownload() throws Exception {
        File shared = write("gone.bin", 128);
        LanTransferServer.Share token = server.share(shared);
        server.unshare(token.token());

        assertTrue(client.shares(HOST, server.port(), PIN).isEmpty());
        try {
            client.download(HOST, server.port(), PIN,
                    new LanTransferClient.Share(token.token(), "gone.bin", shared.length()),
                    new File(root, "gone-download.bin"), null);
            fail("removed share must not download");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("404"));
        }
    }

    @Test
    public void needsPinWithAtLeastFourCharacters() {
        try {
            new LanTransferServer(incoming, "x", "123", 0);
            fail("short PIN must be refused");
        } catch (IllegalArgumentException expected) {
            assertNotEquals("", expected.getMessage());
        }
    }

    @Test
    public void closingTheServerReleasesThePort() throws Exception {
        int port = server.port();
        server.close();
        assertFalse(server.isRunning());
        LanTransferServer restarted = new LanTransferServer(incoming, "Test peer", PIN, port);
        restarted.start();
        try {
            assertTrue(restarted.isRunning());
            assertEquals(LanTransferProtocol.VERSION,
                    client.info(HOST, restarted.port()).version());
        } finally {
            restarted.close();
        }
    }

    private File write(String name, int bytes) throws IOException {
        File file = new File(root, name);
        try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
            byte[] chunk = new byte[1024];
            for (int i = 0; i < chunk.length; i++) chunk[i] = (byte) (i * 31);
            int remaining = bytes;
            while (remaining > 0) {
                int size = Math.min(remaining, chunk.length);
                out.write(chunk, 0, size);
                remaining -= size;
            }
        }
        return file;
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
