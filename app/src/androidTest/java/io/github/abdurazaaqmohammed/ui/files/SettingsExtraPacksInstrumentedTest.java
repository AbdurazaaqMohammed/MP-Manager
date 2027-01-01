package io.github.abdurazaaqmohammed.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.system.Os;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.settings.InstalledExtraPacksFileAdapter;
import io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks;
import io.github.abdurazaaqmohammed.feature.files.SettingsController;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

public class SettingsExtraPacksInstrumentedTest {
    private Context context;
    private File fixture;
    private File djvu;
    private File nativeRe;
    private InstalledExtraPacks packs;

    @Before public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        fixture = File.createTempFile("extra-packs-", "", context.getCacheDir());
        assertTrue(fixture.delete());
        assertTrue(fixture.mkdir());
        djvu = new File(fixture, "reader-packs/" + DjvuPack.PACK_NAME);
        nativeRe = new File(fixture, "native-re");
        packs = new InstalledExtraPacksFileAdapter(() -> djvu, () -> nativeRe,
                DjvuPack.LIBDJVU_NAME, DjvuPack.JNI_NAME);
    }

    @After public void tearDown() {
        if (fixture != null) FileUtils.deleteTree(fixture, null);
    }

    @Test public void cortexOnlyFixtureHasNoRemovalAction() throws Exception {
        File home = write("cortex/rootfs/root/user-data.txt");
        write("cortex/rootfs/etc/os-release");
        write("cortex/rootfs/bin/sh");
        write("cortex/rootfs/usr/bin/apt");
        List<Runnable> actions = new ArrayList<>();
        SettingsController.addInstalledExtras(context, packs, () -> {},
                (name, size, confirm) -> confirm.run(), (name, ok, refresh) -> {},
                (name, size, delete) -> actions.add(delete));
        assertTrue(actions.isEmpty());
        assertTrue(home.isFile());
    }

    @Test public void engineRowsConfirmBeforeDeletingAndKeepCortexFiles() throws Exception {
        write("reader-packs/" + DjvuPack.PACK_NAME + "/" + DjvuPack.LIBDJVU_NAME);
        write("reader-packs/" + DjvuPack.PACK_NAME + "/" + DjvuPack.JNI_NAME);
        write("native-re/x86_64/library.so");
        File home = write("cortex/rootfs/root/user-data.txt");
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<Runnable> confirmations = new ArrayList<>();
        int[] feedback = {0};
        int[] refreshes = {0};
        SettingsController.addInstalledExtras(context, packs, () -> refreshes[0]++,
                (name, size, confirm) -> confirmations.add(confirm),
                (name, ok, refresh) -> {
                    assertTrue(ok);
                    feedback[0]++;
                    refresh.run();
                }, (name, size, delete) -> {
                    labels.add(name);
                    assertTrue(size > 0L);
                    actions.add(delete);
                });
        assertEquals(2, actions.size());
        assertTrue(labels.contains(context.getString(R.string.packs_item_djvu)));
        assertTrue(labels.contains(context.getString(R.string.packs_item_native_re)));
        for (Runnable action : actions) action.run();
        assertTrue(djvu.isDirectory());
        assertTrue(nativeRe.isDirectory());
        assertEquals(2, confirmations.size());
        for (Runnable confirm : confirmations) confirm.run();
        assertFalse(djvu.exists());
        assertFalse(nativeRe.exists());
        assertTrue(home.isFile());
        assertEquals(2, feedback[0]);
        assertEquals(2, refreshes[0]);
    }

    @Test public void nativeReSizeAndDeleteDoNotFollowSymlinks() throws Exception {
        File sentinel = write("outside/user-data.txt");
        write("native-re/library.so");
        Os.symlink(sentinel.getParent(), new File(nativeRe, "linked-directory").getPath());
        Os.symlink(new File(fixture, "missing").getPath(), new File(nativeRe, "broken-link").getPath());
        List<InstalledExtraPacks.Entry> entries = packs.installed();
        assertEquals(1, entries.size());
        assertEquals(InstalledExtraPacks.Id.NATIVE_RE, entries.get(0).id);
        assertEquals(1L, entries.get(0).size);
        assertTrue(packs.delete(entries.get(0).id));
        assertFalse(nativeRe.exists());
        assertTrue(sentinel.isFile());
    }

    private File write(String relativePath) throws Exception {
        File file = new File(fixture, relativePath);
        File parent = file.getParentFile();
        assertTrue(parent.isDirectory() || parent.mkdirs());
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(1);
        }
        return file;
    }
}
