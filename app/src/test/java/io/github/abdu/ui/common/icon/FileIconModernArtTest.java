package io.github.abdu.ui.common.icon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdu.ui.common.util.FileIconSpec;

import org.junit.Test;
import io.github.abdu.ui.common.icon.FileIconModernArt;

/** Unit tests for {@link FileIconModernArt} recipes and automatic extension strip labels. */
public class FileIconModernArtTest {

    @Test
    public void resolvesKnownSemanticTypeBadges() {
        assertEquals("PDF", FileIconModernArt.badgeFor(FileIconSpec.PDF, ".pdf"));
        assertEquals("KT", FileIconModernArt.badgeFor(FileIconSpec.KOTLIN, ".kt"));
        assertEquals("JAVA", FileIconModernArt.badgeFor(FileIconSpec.JAVA, ".java"));
        assertEquals("JAR", FileIconModernArt.badgeFor(FileIconSpec.JAVA, ".jar"));
        assertEquals("SML", FileIconModernArt.badgeFor(FileIconSpec.SMALI, ".smali"));
        assertEquals("SQL", FileIconModernArt.badgeFor(FileIconSpec.DATABASE, ".sqlite3"));
        assertEquals("7Z", FileIconModernArt.badgeFor(FileIconSpec.ARCHIVE, ".7z"));
        assertEquals("ZIP", FileIconModernArt.badgeFor(FileIconSpec.ARCHIVE, ".zip"));
        assertEquals("RAR", FileIconModernArt.badgeFor(FileIconSpec.ARCHIVE, ".rar"));
        assertEquals("MD", FileIconModernArt.badgeFor(FileIconSpec.TEXT, ".md"));
        assertEquals("LOG", FileIconModernArt.badgeFor(FileIconSpec.TEXT, ".log"));
        assertEquals("CSS", FileIconModernArt.badgeFor(FileIconSpec.TEXT, ".css"));
        assertEquals("RS", FileIconModernArt.badgeFor(FileIconSpec.SCRIPT, ".rs"));
        assertEquals("SH", FileIconModernArt.badgeFor(FileIconSpec.SCRIPT, ".sh"));
        assertEquals("JPG", FileIconModernArt.badgeFor(FileIconSpec.IMAGE, ".jpeg"));
    }

    @Test
    public void resolvesUnknownExtensionsAutomaticallyOnGenericFileSpec() {
        assertEquals("EXE", FileIconModernArt.badgeFor(FileIconSpec.FILE, ".exe"));
        assertEquals("DMG", FileIconModernArt.badgeFor(FileIconSpec.FILE, ".dmg"));
        assertEquals("AAB", FileIconModernArt.badgeFor(FileIconSpec.FILE, ".aab"));
        assertEquals("GGUF", FileIconModernArt.badgeFor(FileIconSpec.FILE, ".gguf"));
        assertEquals("TOR", FileIconModernArt.badgeFor(FileIconSpec.FILE, ".torrent"));
    }

    @Test
    public void enforcesLegibilityGuardForMissingLongOrFolderExtensions() {
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FOLDER, null));
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FOLDER, ".zip"));
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FILE, null));
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FILE, ""));
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FILE, ".myweirdext"));
        assertNull(FileIconModernArt.badgeFor(FileIconSpec.FILE, ".a$b"));
    }

    @Test
    public void coversEveryFileIconSpecIncludingFolderAndRive() {
        for (FileIconSpec spec : FileIconSpec.all()) {
            FileIconModernArt.Recipe recipe = FileIconModernArt.recipeFor(spec);
            assertNotNull("Recipe missing for " + spec.iconKey(), recipe);
            assertNotNull("Hue missing for " + spec.iconKey(), recipe.hue());
            assertTrue("Glyph missing for " + spec.iconKey(), recipe.glyphRes() != 0);
        }
        assertEquals("RIV", FileIconModernArt.badgeFor(FileIconSpec.RIVE, ".riv"));
    }
}
