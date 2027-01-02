package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import io.github.abdu.domain.apk.ModifiedEntryRules;

public class ModifiedEntryRulesTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    // --- entryNameOrNull (original: ApkResultHandler#offerModifiedFileResult, line 152) ---

    @Test
    public void entryNameOrNullNullAndEmptyReturnNull() {
        assertNull(ModifiedEntryRules.entryNameOrNull(null));
        assertNull(ModifiedEntryRules.entryNameOrNull(""));
    }

    @Test
    public void entryNameOrNullValuePassesThrough() {
        assertEquals("res/values/strings.xml",
                ModifiedEntryRules.entryNameOrNull("res/values/strings.xml"));
    }

    // --- fileNameOf (original: ApkResultHandler#offerModifiedFileResult, lines 154-155) ---

    @Test
    public void fileNameOfTakesLastSegment() {
        assertEquals("strings.xml", ModifiedEntryRules.fileNameOf("res/values/strings.xml"));
    }

    @Test
    public void fileNameOfTrailingSlashReturnsEmpty() {
        assertEquals("", ModifiedEntryRules.fileNameOf("dir/"));
    }

    @Test
    public void fileNameOfNoSlashReturnsWholeName() {
        assertEquals("classes.dex", ModifiedEntryRules.fileNameOf("classes.dex"));
    }

    // --- isDexEntryName (original: ApkResultHandler, lines 212 and 361) ---

    @Test
    public void isDexEntryNameClassesVariantsAreTrue() {
        assertTrue(ModifiedEntryRules.isDexEntryName("classes.dex"));
        assertTrue(ModifiedEntryRules.isDexEntryName("classes2.dex"));
    }

    @Test
    public void isDexEntryNameNearMissesAreFalse() {
        assertFalse(ModifiedEntryRules.isDexEntryName("classes.dex0"));
        assertFalse(ModifiedEntryRules.isDexEntryName("main.dex"));
        assertFalse(ModifiedEntryRules.isDexEntryName("classes"));
    }

    // --- preferredExtraArchive (original: ApkResultHandler#offerModifiedFileResult, lines 114-117) ---

    @Test
    public void preferredExtraArchiveNullEmptyOrMissingReturnNull() {
        assertNull(ModifiedEntryRules.preferredExtraArchive(null));
        assertNull(ModifiedEntryRules.preferredExtraArchive(""));
        assertNull(ModifiedEntryRules.preferredExtraArchive(
                new File(tempFolder.getRoot(), "missing.zip").getAbsolutePath()));
    }

    @Test
    public void preferredExtraArchiveExistingFileIsReturned() throws IOException {
        File existing = tempFolder.newFile("extra.zip");
        assertEquals(existing, ModifiedEntryRules.preferredExtraArchive(existing.getAbsolutePath()));
    }
}