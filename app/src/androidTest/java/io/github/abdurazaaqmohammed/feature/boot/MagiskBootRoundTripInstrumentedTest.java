package io.github.abdurazaaqmohammed.feature.boot;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.system.Os;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

@SdkSuppress(minSdkVersion = 26)
public class MagiskBootRoundTripInstrumentedTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    @Rule public final TemporaryFolder folder = new TemporaryFolder(context.getCacheDir());

    @Test public void sameTimestampEditAndHiddenLinkSurviveRepeatedRepack() throws Exception {
        File workspace = folder.newFolder("work");
        BootImageEngine.unpack(context, bootImage(), workspace, false, null);
        File entry = new File(workspace, "ramdisk/init.rc");
        assertFalse(Files.isSymbolicLink(new File(workspace, "ramdisk/link").toPath()));
        long stamp = entry.lastModified();
        byte[] edit = {4, 5, 6};
        Files.write(entry.toPath(), edit);
        assertTrue(entry.setLastModified(stamp));
        File first = new File(folder.getRoot(), "first.img");
        BootImageEngine.repack(context, workspace, first, null);
        File second = new File(folder.getRoot(), "second.img");
        BootImageEngine.repack(context, workspace, second, null);
        File check = folder.newFolder("check");
        BootImageEngine.unpack(context, second, check, true, null);
        assertArrayEquals(edit, Files.readAllBytes(new File(check, "ramdisk/init.rc").toPath()));
        assertEquals("init.rc", Os.readlink(new File(check, "ramdisk/link").getAbsolutePath()));
    }

    @Test public void missingRamdiskAbortsWithoutChangingArchive() throws Exception {
        File workspace = folder.newFolder("work");
        BootImageEngine.unpack(context, bootImage(), workspace, false, null);
        File archive = new File(workspace, "ramdisk.cpio");
        byte[] original = Files.readAllBytes(archive.toPath());
        assertTrue(new File(workspace, "ramdisk").renameTo(new File(workspace, "moved")));
        File output = new File(folder.getRoot(), "out.img");
        try {
            BootImageEngine.repack(context, workspace, output, null);
            fail("Expected a missing ramdisk error");
        } catch (IOException expected) {
            assertFalse(output.exists());
            assertArrayEquals(original, Files.readAllBytes(archive.toPath()));
        }
    }

    @Test public void standaloneCommitUpdatesDistinctReferenceAndKeepsBackup() throws Exception {
        File target = folder.newFile("target.img");
        File reference = folder.newFile("reference.img");
        File repacked = folder.newFile("repacked.img");
        byte[] original = {1, 2, 3};
        byte[] edit = {4, 5, 6};
        Files.write(target.toPath(), original);
        Files.write(reference.toPath(), original);
        Files.write(repacked.toPath(), edit);
        File work = folder.newFolder("work");
        BootInspectManager.Session session = new BootInspectManager.Session(reference, work,
                new File(work, "ramdisk"), null, null, null, null, target);
        Method commit = Class.forName("io.github.abdurazaaqmohammed.ui.boot.BootRepackWriter")
                .getDeclaredMethod("commit", MainActivity.class, BootInspectManager.Session.class, File.class);
        commit.setAccessible(true);
        commit.invoke(null, null, session, repacked);
        assertArrayEquals(edit, Files.readAllBytes(target.toPath()));
        assertArrayEquals(edit, Files.readAllBytes(reference.toPath()));
        assertArrayEquals(original, Files.readAllBytes(new File(folder.getRoot(), "target.img.bak").toPath()));
    }

    private File bootImage() throws Exception {
        File binary = new File(context.getApplicationInfo().nativeLibraryDir, MagiskBootRunner.LIB_NAME);
        Files.write(folder.newFile("seed").toPath(), new byte[]{1, 2, 3});
        MagiskBootRunner.ExecResult result = MagiskBootRunner.run(binary, folder.getRoot(),
                List.of(binary.getAbsolutePath(), "cpio", "seed.cpio", "add 0644 init.rc seed",
                        "ln init.rc link"), null);
        assertEquals(result.summary(), 0, result.exitCode);
        byte[] archive = Files.readAllBytes(new File(folder.getRoot(), "seed.cpio").toPath());
        // Use a v0 header, one kernel page and one ramdisk page.
        int page = 4096;
        ByteBuffer image = ByteBuffer.allocate(3 * page).order(ByteOrder.LITTLE_ENDIAN);
        image.put("ANDROID!".getBytes(StandardCharsets.US_ASCII));
        image.putInt(8, page);
        image.putInt(16, archive.length);
        image.putInt(36, page);
        image.position(2 * page);
        image.put(archive);
        File file = folder.newFile("boot.img");
        Files.write(file.toPath(), image.array());
        return file;
    }
}
