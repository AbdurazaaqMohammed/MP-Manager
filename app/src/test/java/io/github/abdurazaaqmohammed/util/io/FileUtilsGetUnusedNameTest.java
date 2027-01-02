package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import io.github.abdu.util.io.FileUtils;

/** Conflict naming styles for duplicate file operations. */
public class FileUtilsGetUnusedNameTest {

    /** Exists only for the exact base name, like a fresh conflict. */
    private static final Predicate<String> ONLY_ORIGINAL =
            name -> name.equals("report.xlsx");

    @Test
    public void underscoreUsesSequentialSuffix() {
        assertEquals("report_1.xlsx",
                FileUtils.getUnusedName("report.xlsx", FileUtils.ConflictStyle.UNDERSCORE,
                        ONLY_ORIGINAL));
    }

    @Test
    public void parenMatchesLegacyLook() {
        assertEquals("report (1).xlsx",
                FileUtils.getUnusedName("report.xlsx", FileUtils.ConflictStyle.PAREN,
                        ONLY_ORIGINAL));
    }

    @Test
    public void timestampAppendsDateStamp() {
        String name = FileUtils.getUnusedName("report.xlsx",
                FileUtils.ConflictStyle.TIMESTAMP, ONLY_ORIGINAL);
        assertTrue(name.startsWith("report_"));
        assertTrue(name.endsWith(".xlsx"));
        assertFalse(name.equals("report.xlsx"));
    }

    @Test
    public void underscoreWalksPastExistingSiblings() {
        Set<String> taken = new HashSet<>();
        taken.add("report.xlsx");
        taken.add("report_1.xlsx");
        taken.add("report_2.xlsx");
        assertEquals("report_3.xlsx",
                FileUtils.getUnusedName("report.xlsx", FileUtils.ConflictStyle.UNDERSCORE,
                        taken::contains));
    }

    @Test
    public void noExtensionKeepsBareBase() {
        assertEquals("notes_1",
                FileUtils.getUnusedName("notes", FileUtils.ConflictStyle.UNDERSCORE,
                        name -> name.equals("notes")));
    }

    @Test
    public void dotfileExtensionIsPreserved() {
        assertEquals(".gitignore_1",
                FileUtils.getUnusedName(".gitignore", FileUtils.ConflictStyle.UNDERSCORE,
                        name -> name.equals(".gitignore")));
    }

    @Test
    public void freeNameIsReturnedUnchanged() {
        assertEquals("fresh.xlsx",
                FileUtils.getUnusedName("fresh.xlsx", FileUtils.ConflictStyle.UNDERSCORE,
                        name -> false));
    }
}
