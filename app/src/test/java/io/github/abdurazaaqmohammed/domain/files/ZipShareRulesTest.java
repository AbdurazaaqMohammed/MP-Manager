package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;
import io.github.abdu.domain.files.ZipShareRules;

public class ZipShareRulesTest {

    // folderZipName: original FileOpener.java L2775

    @Test
    public void folderZipName_normalName_appendsZipSuffix() {
        assertEquals("docs.zip", ZipShareRules.defaultInstance.folderZipName("docs"));
    }

    @Test
    public void folderZipName_emptyName_yieldsBareSuffix() {
        assertEquals(".zip", ZipShareRules.defaultInstance.folderZipName(""));
    }

    @Test
    public void folderZipName_nullName_usesConcatenationLiteral() {
        assertEquals("null.zip", ZipShareRules.defaultInstance.folderZipName(null));
    }

    @Test
    public void folderZipName_nameWithDots_keepsDots() {
        assertEquals("a.b.c.zip", ZipShareRules.defaultInstance.folderZipName("a.b.c"));
    }

    // baseNameOrArchiveZipName: original FileOpener.java L2867 / L2969

    @Test
    public void baseNameOrArchiveZipName_nullBaseName_fallsBackToArchive() {
        assertEquals("archive.zip", ZipShareRules.defaultInstance.baseNameOrArchiveZipName(null));
    }

    @Test
    public void baseNameOrArchiveZipName_emptyBaseName_fallsBackToArchive() {
        assertEquals("archive.zip", ZipShareRules.defaultInstance.baseNameOrArchiveZipName(""));
    }

    @Test
    public void baseNameOrArchiveZipName_normalBaseName_keepsBaseName() {
        assertEquals("Photos.zip", ZipShareRules.defaultInstance.baseNameOrArchiveZipName("Photos"));
    }

    @Test
    public void baseNameOrArchiveZipName_baseNameWithSpace_keepsSpace() {
        assertEquals("my folder.zip", ZipShareRules.defaultInstance.baseNameOrArchiveZipName("my folder"));
    }

    // mixedShareBaseName: original FileOpener.java L2939-2941

    @Test
    public void mixedShareBaseName_singleFolder_keepsName() {
        assertEquals("Videos", ZipShareRules.defaultInstance.mixedShareBaseName("Videos", true));
    }

    @Test
    public void mixedShareBaseName_multipleFolders_appendsSuffix() {
        assertEquals("Videos_and_more", ZipShareRules.defaultInstance.mixedShareBaseName("Videos", false));
    }

    @Test
    public void mixedShareBaseName_nullNameSingle_keepsNull() {
        assertNull(ZipShareRules.defaultInstance.mixedShareBaseName(null, true));
    }

    @Test
    public void mixedShareBaseName_nullNameMultiple_usesConcatenationLiteral() {
        assertEquals("null_and_more", ZipShareRules.defaultInstance.mixedShareBaseName(null, false));
    }

    // sanitizedEntryZipName: original FileOpener.java L3113

    @Test
    public void sanitizedEntryZipName_spaceReplacedWithUnderscore() {
        assertEquals("a_b.zip", ZipShareRules.defaultInstance.sanitizedEntryZipName("a b"));
    }

    @Test
    public void sanitizedEntryZipName_safeCharactersKept() {
        assertEquals("p-q.r_s.xlsx.zip", ZipShareRules.defaultInstance.sanitizedEntryZipName("p-q.r_s.xlsx"));
    }

    @Test
    public void sanitizedEntryZipName_emptyName_yieldsBareSuffix() {
        assertEquals(".zip", ZipShareRules.defaultInstance.sanitizedEntryZipName(""));
    }

    @Test
    public void sanitizedEntryZipName_nullName_throws() {
        try {
            ZipShareRules.defaultInstance.sanitizedEntryZipName(null);
            fail("Expected NullPointerException");
        } catch (NullPointerException expected) {
            // null entry name throws, matching the original expression.
        }
    }

    // withTrailingSlash: original FileOpener.java L3120-3121

    @Test
    public void withTrailingSlash_noSlash_appendsSlash() {
        assertEquals("root/", ZipShareRules.defaultInstance.withTrailingSlash("root"));
    }

    @Test
    public void withTrailingSlash_existingSlash_keptOnce() {
        assertEquals("root/", ZipShareRules.defaultInstance.withTrailingSlash("root/"));
    }

    @Test
    public void withTrailingSlash_emptyString_yieldsSlash() {
        assertEquals("/", ZipShareRules.defaultInstance.withTrailingSlash(""));
    }

    @Test
    public void withTrailingSlash_null_throws() {
        try {
            ZipShareRules.defaultInstance.withTrailingSlash(null);
            fail("Expected NullPointerException");
        } catch (NullPointerException expected) {
            // null prefix throws, matching the original expression.
        }
    }
}
