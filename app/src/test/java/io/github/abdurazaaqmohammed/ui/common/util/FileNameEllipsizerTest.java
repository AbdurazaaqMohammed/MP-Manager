package io.github.abdurazaaqmohammed.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.ui.common.util.FileNameEllipsizer;

/** Unit tests for {@link FileNameEllipsizer}. */
public class FileNameEllipsizerTest {

    @Test
    public void splitExtensionHandlesSimpleExtensions() {
        FileNameEllipsizer.Split apk = FileNameEllipsizer.splitExtension("KernelSU_v3.2.5-release.apk");
        assertNotNull(apk);
        assertEquals("KernelSU_v3.2.5-release", apk.base());
        assertEquals(".apk", apk.ext());

        FileNameEllipsizer.Split exe = FileNameEllipsizer.splitExtension("DarsUnlocker-installer-V5 (2).exe");
        assertNotNull(exe);
        assertEquals("DarsUnlocker-installer-V5 (2)", exe.base());
        assertEquals(".exe", exe.ext());

        FileNameEllipsizer.Split pdf = FileNameEllipsizer.splitExtension("report.PDF");
        assertNotNull(pdf);
        assertEquals("report", pdf.base());
        assertEquals(".PDF", pdf.ext());
    }

    @Test
    public void splitExtensionHandlesCompoundExtensions() {
        String[] cases = {
                "backup.tar.gz", "backup", ".tar.gz",
                "dump.TAR.ZST", "dump", ".TAR.ZST",
                "src.tar.bz2", "src", ".tar.bz2",
                "novel.fb2.zip", "novel", ".fb2.zip",
                "global.d.ts", "global", ".d.ts",
                "base.apk.bak", "base", ".apk.bak",
                "libfoo.so.bak", "libfoo", ".so.bak"
        };
        for (int i = 0; i < cases.length; i += 3) {
            FileNameEllipsizer.Split s = FileNameEllipsizer.splitExtension(cases[i]);
            assertNotNull("Expected split for " + cases[i], s);
            assertEquals(cases[i + 1], s.base());
            assertEquals(cases[i + 2], s.ext());
        }
    }

    @Test
    public void splitExtensionHandlesHiddenAndInvalidNames() {
        assertNull(FileNameEllipsizer.splitExtension(null));
        assertNull(FileNameEllipsizer.splitExtension(""));
        assertNull(FileNameEllipsizer.splitExtension("."));
        assertNull(FileNameEllipsizer.splitExtension(".."));
        assertNull(FileNameEllipsizer.splitExtension("..foo"));
        assertNull(FileNameEllipsizer.splitExtension(".gitignore"));
        assertNull(FileNameEllipsizer.splitExtension("foo."));
        assertNull(FileNameEllipsizer.splitExtension("a.with space"));
        assertNull(FileNameEllipsizer.splitExtension("a.tooLongExtensionName"));

        FileNameEllipsizer.Split dotConfig = FileNameEllipsizer.splitExtension(".config.json");
        assertNotNull(dotConfig);
        assertEquals(".config", dotConfig.base());
        assertEquals(".json", dotConfig.ext());
    }

    @Test
    public void ellipsizeReturnsFittingOrDisabledNameUnchanged() {
        String name = "short_file.apk";
        assertEquals(name, FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= 30));
        String longName = "very_long_directory_or_file_name.apk";
        assertEquals(longName, FileNameEllipsizer.ellipsize(longName, false, s -> s.length() <= 14));
    }

    @Test
    public void ellipsizePreservesExtensionAndMaximizesPrefix() {
        String name = "com.emeint.android.myservices.zip";
        int limit = 18;
        String out = FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= limit);
        assertTrue("Expected suffix .zip, got: " + out, out.endsWith("\u2026.zip"));
        assertTrue(out.length() <= limit);
        assertEquals("com.emeint.an\u2026.zip", out);
    }

    @Test
    public void ellipsizePreservesCompoundExtension() {
        String name = "archive_snapshot_2026_12_23.tar.gz";
        int limit = 18;
        String out = FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= limit);
        assertTrue("Expected suffix .tar.gz, got: " + out, out.endsWith("\u2026.tar.gz"));
        assertEquals(18, out.length());
        assertEquals("archive_sn\u2026.tar.gz", out);
    }

    @Test
    public void ellipsizeTrimsTrailingSpacesAndDotsBeforeEllipsis() {
        String name = "file name   ...   suffix.exe";
        int limit = 16;
        String out = FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= limit);
        assertTrue("Expected suffix .exe, got: " + out, out.endsWith("\u2026.exe"));
        assertFalse("Should not contain space before ellipsis: " + out, out.contains(" \u2026"));
        assertFalse("Should not contain dot before ellipsis: " + out, out.contains(".\u2026"));
        assertEquals("file name\u2026.exe", out);
    }

    @Test
    public void ellipsizeNeverSplitsSurrogatePairs() {
        String name = "\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80\uD83D\uDE80.apk";
        for (int limit = 7; limit < name.length(); limit++) {
            int max = limit;
            String out = FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= max);
            assertTrue("Expected suffix .apk, got: " + out, out.endsWith("\u2026.apk"));
            for (int i = 0; i < out.length(); i++) {
                char c = out.charAt(i);
                if (Character.isHighSurrogate(c)) {
                    assertTrue("Unpaired high surrogate in " + out,
                            i + 1 < out.length() && Character.isLowSurrogate(out.charAt(i + 1)));
                    i++;
                } else {
                    assertFalse("Unpaired low surrogate in " + out, Character.isLowSurrogate(c));
                }
            }
        }
    }

    @Test
    public void ellipsizeReturnsFullNameWhenBudgetIsTooNarrow() {
        String name = "super_long_filename.tar.gz";
        assertEquals(name, FileNameEllipsizer.ellipsize(name, true, s -> s.length() <= 6));
    }
}
