package io.github.abdurazaaqmohammed.feature.system.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Locks in the archive contract a device restore depends on: the metadata entries are present,
 * the rootfs tree keeps its layout and symbolic links, and absolute link targets are rewritten
 * relative so the native extractor's guard accepts them again.
 */
public final class CortexBackupArchiveTest {

    /** Test attributes: real symlink detection, fixed permissions, no OS calls. */
    private static final CortexBackupArchive.FileAttributes ATTRIBUTES =
            new CortexBackupArchive.FileAttributes() {
                @Override
                public String symlinkTarget(File file) {
                    try {
                        if (!Files.isSymbolicLink(file.toPath())) return null;
                        return Files.readSymbolicLink(file.toPath()).toString();
                    } catch (IOException error) {
                        return null;
                    }
                }

                @Override
                public int permissions(File file) {
                    return file.isDirectory() ? 0755 : 0644;
                }
            };

    @Test
    public void manifestAndPrefsSurviveTheRoundTrip() throws IOException {
        File rootfs = sampleRootfs();
        File history = new File(rootfs.getParentFile(), "history");
        write(history, "ls -l\nuname -a\n");

        ByteArrayOutputStream gzipped = new ByteArrayOutputStream();
        CortexBackupArchive.build(rootfs, history, "format=1\nabi=arm64-v8a\n", "font_size=13",
                ATTRIBUTES, gzipped, 0, null, new AtomicBoolean(false));

        File tar = gunzipToTar(gzipped.toByteArray());
        assertEquals("format=1\nabi=arm64-v8a\n",
                CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.MANIFEST_ENTRY));
        assertEquals("font_size=13\n",
                CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.PREFS_ENTRY));
        assertEquals("ls -l\nuname -a\n",
                CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.HISTORY_ENTRY));
        assertNull(CortexBackupArchive.readMetaEntry(tar, "meta/missing"));
    }

    @Test
    public void rootfsLayoutAndSymlinksAreKept() throws IOException {
        File rootfs = sampleRootfs();

        ByteArrayOutputStream gzipped = new ByteArrayOutputStream();
        CortexBackupArchive.build(rootfs, null, "format=1", null,
                ATTRIBUTES, gzipped, 0, null, new AtomicBoolean(false));

        List<String> names = new ArrayList<>();
        List<String> links = new ArrayList<>();
        TarArchiveEntry entry;
        try (TarArchiveInputStream entries = new TarArchiveInputStream(
                new GZIPInputStream(new ByteArrayInputStream(gzipped.toByteArray())))) {
            while ((entry = entries.getNextEntry()) != null) {
                names.add(entry.getName());
                links.add(entry.isSymbolicLink() ? entry.getLinkName() : null);
            }
        }
        assertTrue(names.contains("rootfs/etc/os-release"));
        assertTrue(names.contains("rootfs/usr/bin/apt"));
        assertTrue(names.contains("rootfs/bin/sh/")); // Directories end with a slash.
        int linkIndex = names.indexOf("rootfs/bin/sh_link");
        assertTrue(linkIndex >= 0);
        assertEquals("sh", links.get(linkIndex)); // Relative targets stay untouched.
        int absoluteIndex = names.indexOf("rootfs/absolute");
        assertTrue(absoluteIndex >= 0);
        // /etc/passwd seen from rootfs/absolute must become a relative path inside the tree.
        assertEquals("../../etc/passwd", links.get(absoluteIndex));
    }

    @Test
    public void progressTracksUncompressedBytes() throws IOException {
        File rootfs = sampleRootfs();
        long[] seen = new long[1];
        CortexBackupArchive.build(rootfs, null, "format=1", null, ATTRIBUTES,
                new ByteArrayOutputStream(),
                0, (bytes, total) -> seen[0] = bytes, new AtomicBoolean(false));
        assertTrue(seen[0] > 0);
    }

    /** A small rootfs stand-in: etc/os-release, usr/bin/apt, a directory link and two links. */
    private static File sampleRootfs() throws IOException {
        File root = Files.createTempDirectory("cortex-backup-test").toFile();
        File etc = new File(root, "etc");
        File bin = new File(root, "bin");
        File apt = new File(root, "usr/bin");
        assertTrue(etc.mkdirs() && bin.mkdirs() && apt.mkdirs());
        write(new File(etc, "os-release"), "ID=ubuntu\n");
        write(new File(apt, "apt"), "#!/bin/sh\n");
        write(new File(bin, "sh"), "#!/bin/sh\n");
        Files.createSymbolicLink(new File(bin, "sh_link").toPath(),
                java.nio.file.Path.of("sh"));
        Files.createSymbolicLink(new File(root, "absolute").toPath(),
                java.nio.file.Path.of("/etc/passwd"));
        return root;
    }

    private static void write(File file, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static File gunzipToTar(byte[] gzipped) throws IOException {
        File tar = File.createTempFile("cortex-backup-test", ".tar");
        try (GZIPInputStream in = new GZIPInputStream(
                new BufferedInputStream(new ByteArrayInputStream(gzipped)));
             FileOutputStream out = new FileOutputStream(tar)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
        return tar;
    }
}
