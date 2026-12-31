package io.github.abdurazaaqmohammed.ui.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkInfoDialogsResGuard;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Guards the staged-commit behaviour of the ResGuard output paths: a failed or
 * refused commit must preserve the previous APK/mapping (the recovery artefacts),
 * and a successful commit must leave no temp/backup files behind.
 */
public class ResGuardFileCommitTest {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static void write(File file, String text) throws IOException {
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static List<String> fileNames(File dir) {
        String[] names = dir.list();
        List<String> result = new ArrayList<>();
        if (names != null) result.addAll(java.util.Arrays.asList(names));
        Collections.sort(result);
        return result;
    }

    @Test
    public void commitPairWithoutForcePreservesExistingApkAndMapping() throws Exception {
        File dir = tmp.newFolder();
        File output = new File(dir, "app-resguard.apk");
        File mapping = new File(dir, "app-resguard.apk.mapping.txt");
        write(output, "old-apk");
        write(mapping, "old-mapping");
        Path apkTemp = dir.toPath().resolve("staged.apk.tmp");
        Path mappingTemp = dir.toPath().resolve("staged.mapping.tmp");
        Files.write(apkTemp, "new-apk".getBytes(StandardCharsets.UTF_8));
        Files.write(mappingTemp, "new-mapping".getBytes(StandardCharsets.UTF_8));

        assertThrows(IOException.class,
                () -> ApkInfoDialogsResGuard.commitResGuardPair(apkTemp, output, mappingTemp, mapping, false));

        assertEquals("old-apk", read(output));
        assertEquals("old-mapping", read(mapping));
        assertFalse(Files.exists(apkTemp));
        assertFalse(Files.exists(mappingTemp));
        assertEquals(List.of("app-resguard.apk", "app-resguard.apk.mapping.txt"), fileNames(dir));
    }

    @Test
    public void commitPairWithForceReplacesBothAndLeavesNoStagingFiles() throws Exception {
        File dir = tmp.newFolder();
        File output = new File(dir, "app-resguard.apk");
        File mapping = new File(dir, "app-resguard.apk.mapping.txt");
        write(output, "old-apk");
        write(mapping, "old-mapping");
        Path apkTemp = dir.toPath().resolve("staged.apk.tmp");
        Path mappingTemp = dir.toPath().resolve("staged.mapping.tmp");
        Files.write(apkTemp, "new-apk".getBytes(StandardCharsets.UTF_8));
        Files.write(mappingTemp, "new-mapping".getBytes(StandardCharsets.UTF_8));

        ApkInfoDialogsResGuard.commitResGuardPair(apkTemp, output, mappingTemp, mapping, true);

        assertEquals("new-apk", read(output));
        assertEquals("new-mapping", read(mapping));
        assertFalse(Files.exists(apkTemp));
        assertFalse(Files.exists(mappingTemp));
        assertEquals(List.of("app-resguard.apk", "app-resguard.apk.mapping.txt"), fileNames(dir));
    }

    @Test
    public void commitPairWithoutExistingFinalsCreatesBoth() throws Exception {
        File dir = tmp.newFolder();
        File output = new File(dir, "app-resguard.apk");
        File mapping = new File(dir, "app-resguard.apk.mapping.txt");
        Path apkTemp = dir.toPath().resolve("staged.apk.tmp");
        Path mappingTemp = dir.toPath().resolve("staged.mapping.tmp");
        Files.write(apkTemp, "new-apk".getBytes(StandardCharsets.UTF_8));
        Files.write(mappingTemp, "new-mapping".getBytes(StandardCharsets.UTF_8));

        ApkInfoDialogsResGuard.commitResGuardPair(apkTemp, output, mappingTemp, mapping, false);

        assertEquals("new-apk", read(output));
        assertEquals("new-mapping", read(mapping));
        assertEquals(List.of("app-resguard.apk", "app-resguard.apk.mapping.txt"), fileNames(dir));
    }

    @Test
    public void commitFileWithoutForcePreservesExistingOutput() throws Exception {
        File dir = tmp.newFolder();
        File output = new File(dir, "app-restored.apk");
        write(output, "old-apk");
        Path temp = dir.toPath().resolve("staged.tmp");
        Files.write(temp, "new-apk".getBytes(StandardCharsets.UTF_8));

        assertThrows(IOException.class,
                () -> ApkInfoDialogsResGuard.commitResGuardFile(temp, output, false));

        assertEquals("old-apk", read(output));
        assertFalse(Files.exists(temp));
    }

    @Test
    public void commitFileWithForceReplacesOutputAndLeavesNoStagingFiles() throws Exception {
        File dir = tmp.newFolder();
        File output = new File(dir, "app-restored.apk");
        write(output, "old-apk");
        Path temp = dir.toPath().resolve("staged.tmp");
        Files.write(temp, "new-apk".getBytes(StandardCharsets.UTF_8));

        ApkInfoDialogsResGuard.commitResGuardFile(temp, output, true);

        assertEquals("new-apk", read(output));
        assertEquals(List.of("app-restored.apk"), fileNames(dir));
    }

    @Test
    public void mappingTempLeavesFinalMappingUntouchedUntilCommit() throws Exception {
        File dir = tmp.newFolder();
        File mapping = new File(dir, "app-resguard.apk.mapping.txt");
        write(mapping, "old-mapping");

        Path temp = ApkInfoDialogsResGuard.writeResGuardMappingTemp(mapping, "new-mapping");

        // Staging alone must not destroy the only copy of the previous mapping.
        assertEquals("old-mapping", read(mapping));
        assertTrue(Files.exists(temp));
        assertEquals("new-mapping", read(temp.toFile()));

        ApkInfoDialogsResGuard.commitResGuardFile(temp, mapping, true);
        assertEquals("new-mapping", read(mapping));
        assertEquals(List.of("app-resguard.apk.mapping.txt"), fileNames(dir));
    }
}
