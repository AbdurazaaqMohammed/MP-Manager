package io.github.abdurazaaqmohammed.testkit;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ZipFixturesTest {

    @Test
    public void buildsReadableArchives() throws Exception {
        byte[] zip = ZipFixtures.builder()
                .addText("AndroidManifest.xml", "<manifest/>")
                .add("payload.bin", ByteFixtures.ramp(128, 1))
                .addDirectory("assets")
                .bytes();

        List<String> names = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                names.add(entry.getName());
                if (entry.getName().equals("AndroidManifest.xml")) {
                    byte[] data = in.readAllBytes();
                    assertEquals("<manifest/>", new String(data, StandardCharsets.UTF_8));
                }
                if (entry.getName().equals("payload.bin")) {
                    byte[] data = in.readAllBytes();
                    assertArrayEquals(ByteFixtures.ramp(128, 1), data);
                }
            }
        }
        assertEquals(List.of("AndroidManifest.xml", "payload.bin", "assets/"), names);
    }

    @Test
    public void storedAndDeflatedProduceDifferentBytes() throws Exception {
        byte[] stored = ZipFixtures.builder()
                .add("a.txt", ByteFixtures.utf8("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
                .stored().bytes();
        byte[] deflated = ZipFixtures.builder()
                .add("a.txt", ByteFixtures.utf8("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
                .deflated().bytes();
        assertTrue(deflated.length < stored.length);
        assertNotEquals(stored.length, deflated.length);
    }

    @Test
    public void outputIsByteIdenticalAcrossBuilds() throws Exception {
        byte[] first = ZipFixtures.builder()
                .addText("a.txt", "alpha")
                .addText("b.txt", "beta")
                .bytes();
        byte[] second = ZipFixtures.builder()
                .addText("a.txt", "alpha")
                .addText("b.txt", "beta")
                .bytes();
        assertArrayEquals(first, second);
    }

    @Test
    public void rejectsDuplicateAndEmptyNames() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> ZipFixtures.builder().addText("same.txt", "a").addText("same.txt", "b"));
        assertThrows(IllegalArgumentException.class,
                () -> ZipFixtures.builder().addText("", "a"));
    }

    @Test
    public void writesToWorkspaceFile() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File zip = ZipFixtures.builder().addText("a.txt", "x").writeTo(workspace.file("out/a.zip"));
            assertTrue(zip.isFile());
            assertEquals(zip.length(), Files.size(zip.toPath()));
            try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip.toPath()))) {
                ZipEntry entry = in.getNextEntry();
                assertEquals("a.txt", entry.getName());
                assertEquals("x", new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }

    @Test
    public void directoryEntriesAlwaysEndWithSlash() throws Exception {
        byte[] zip = ZipFixtures.builder().addDirectory("empty").bytes();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            assertEquals("empty/", in.getNextEntry().getName());
        }
    }
}
