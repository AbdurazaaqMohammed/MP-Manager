package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.system.Os;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.domain.editor.text.PagedTextFile;

/**
 * Paged save identity (§8.78 deferral, §8.120): {@code saveTo} preserves the
 * replaced file's POSIX mode, and saving through a symlink writes the
 * destination while keeping the link itself intact. Exercised on-device
 * (host JVMs may lack POSIX/symlink support).
 */
public class PagedSaveIdentityInstrumentedTest {

    private Context context;
    private File dir;
    private File cacheRoot;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        dir = new File(context.getCacheDir(), "paged-identity-test");
        PagedTextFile.deleteRecursively(dir);
        assertTrue(dir.mkdirs());
        cacheRoot = new File(dir, "paged_editor");
    }

    @After public void tearDown() {
        if (dir != null) PagedTextFile.deleteRecursively(dir);
    }

    @Test public void savePreservesModeOnDevice() throws Exception {
        File source = write("src-mode.txt", "new content\n");
        File target = write("target-mode.txt", "old\n");
        Os.chmod(target.getAbsolutePath(), 0600);
        assertEquals(0600, modeOf(target));

        PagedTextFile paged = PagedTextFile.create(source,
                PagedTextFile.newSessionDir(cacheRoot, source),
                PagedTextFile.DEFAULT_PAGE_CHARS);
        paged.saveTo(target);

        assertEquals("new content\n",
                new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8));
        assertEquals("mode preserved across save", 0600, modeOf(target));
    }

    @Test public void saveThroughSymlinkKeepsLinkAndDestinationMode() throws Exception {
        File real = write("real.txt", "old real\n");
        Os.chmod(real.getAbsolutePath(), 0640);
        File link = new File(dir, "link.txt");
        Os.symlink(real.getAbsolutePath(), link.getAbsolutePath());
        assertEquals("link created", 0xA000, typeOf(link));

        File source = write("src-link.txt", "new real\n");
        PagedTextFile paged = PagedTextFile.create(source,
                PagedTextFile.newSessionDir(cacheRoot, source),
                PagedTextFile.DEFAULT_PAGE_CHARS);
        paged.saveTo(link);

        assertEquals("link still a symlink", 0xA000, typeOf(link));
        assertEquals("link still points at real file",
                real.getAbsolutePath(), Os.readlink(link.getAbsolutePath()));
        assertEquals("new real\n",
                new String(Files.readAllBytes(real.toPath()), StandardCharsets.UTF_8));
        assertEquals("destination mode preserved", 0640, modeOf(real));
        // The path through the link reads the new content too.
        assertEquals("new real\n",
                new String(Files.readAllBytes(link.toPath()), StandardCharsets.UTF_8));
    }

    private File write(String name, String content) throws Exception {
        File file = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    private static int modeOf(File file) throws Exception {
        return Os.lstat(file.getAbsolutePath()).st_mode & 0x1FF;
    }

    private static int typeOf(File file) throws Exception {
        return Os.lstat(file.getAbsolutePath()).st_mode & 0xF000;
    }
}
