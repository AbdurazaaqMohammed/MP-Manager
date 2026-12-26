package io.github.abdurazaaqmohammed.util.misc;

import io.github.abdurazaaqmohammed.feature.files.RemoteCloudBackupHelper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.files.network.RemoteClient;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteEntry;

public class RemoteCloudBackupHelperTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void uploadReplacesExistingRemoteBackupAndDownloadRestoresIt() throws Exception {
        FakeRemoteClient client = new FakeRemoteClient();
        client.files.put("/mp_manager_cloud_backup.mpb", "old".getBytes(StandardCharsets.UTF_8));

        File localSrc = tmp.newFile("src.mpb");
        byte[] payload = "{\"bookmarks\":[\"a\"]}".getBytes(StandardCharsets.UTF_8);
        Files.write(localSrc.toPath(), payload);

        RemoteCloudBackupHelper.uploadBackupFile(
                client, localSrc, RemoteCloudBackupHelper.normalizeRemotePath(null));
        // The previous backup is replaced by rename, and no temporary
        // ".uploading" entry may be left behind.
        assertTrue(!client.files.containsKey("/mp_manager_cloud_backup.mpb.uploading"));

        File localDst = tmp.newFile("dst.mpb");
        RemoteCloudBackupHelper.downloadBackupFile(
                client, "/mp_manager_cloud_backup.mpb", localDst);
        assertEquals(new String(payload, StandardCharsets.UTF_8),
                new String(Files.readAllBytes(localDst.toPath()), StandardCharsets.UTF_8));
    }

    private static final class FakeRemoteClient implements RemoteClient {
        final Map<String, byte[]> files = new HashMap<>();
        boolean deletedBeforeUpload;

        @Override public List<RemoteEntry> list(String directory) { return Collections.emptyList(); }

        @Override
        public RemoteEntry stat(String path) {
            byte[] b = files.get(path);
            return b == null ? null : new RemoteEntry(path, false, b.length, 0L);
        }

        @Override
        public void download(String path, OutputStream destination) throws IOException {
            byte[] b = files.get(path);
            if (b == null) throw new IOException("Not found: " + path);
            destination.write(b);
        }

        @Override
        public void upload(String path, InputStream source, long size) throws IOException {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = source.read(buf)) >= 0) baos.write(buf, 0, n);
            files.put(path, baos.toByteArray());
        }

        @Override public void mkdir(String path) {}
        @Override public void rename(String path, String destination) throws IOException {
            byte[] b = files.remove(path);
            if (b == null) throw new IOException("Not found: " + path);
            files.put(destination, b);
        }

        @Override
        public void delete(String path, boolean directory) {
            if (files.remove(path) != null) deletedBeforeUpload = true;
        }

        @Override public void close() {}
    }
}
