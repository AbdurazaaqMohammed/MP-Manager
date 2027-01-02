package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.enums.CompressionMethod;
import io.github.abdu.domain.apk.ArchiveStoreMethodRules;

public class ArchiveStoreMethodRulesTest {

    // --- shouldStore (original: ApkResultHandler#offerModifiedFileResult, lines 264-269) ---

    @Test
    public void shouldStoreNullHeaderStoresManifestAndArscOnly() {
        assertTrue(ArchiveStoreMethodRules.shouldStore(null, "AndroidManifest.xml"));
        assertTrue(ArchiveStoreMethodRules.shouldStore(null, "resources.arsc"));
    }

    @Test
    public void shouldStoreNullHeaderDoesNotStoreOtherEntries() {
        assertFalse(ArchiveStoreMethodRules.shouldStore(null, "classes.dex"));
        assertFalse(ArchiveStoreMethodRules.shouldStore(null, "res/layout/main.xml"));
    }

    @Test
    public void shouldStoreStoreHeaderKeepsMethodForAnyName() {
        FileHeader header = new FileHeader();
        header.setCompressionMethod(CompressionMethod.STORE);
        assertTrue(ArchiveStoreMethodRules.shouldStore(header, "classes.dex"));
    }

    @Test
    public void shouldStoreDeflateHeaderOverridesManifestName() {
        FileHeader header = new FileHeader();
        header.setCompressionMethod(CompressionMethod.DEFLATE);
        assertFalse(ArchiveStoreMethodRules.shouldStore(header, "AndroidManifest.xml"));
    }
}