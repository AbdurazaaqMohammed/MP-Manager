package io.github.abdurazaaqmohammed.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Checks that language tags map to the supported language packs. */
public class LanguagePacksTagTest {

    @Test
    public void traditionalChineseTagsUseTheSimplifiedPack() {
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-TW"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-Hant-TW"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-Hant"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-HK"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-rHK"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-MO"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-Hant-MO"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-SG"));
        // Chinese ships as bundled zh-rCN resources; no pack download.
        assertNull(LanguagePacks.packNameForTag("zh-TW"));
        assertNull(LanguagePacks.packNameForTag("zh-Hant-TW"));
    }

    @Test
    public void supportedTagsKeepTheirExistingMapping() {
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-CN"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-Hans-CN"));
        assertEquals("id", LanguagePacks.normalizeTag("in"));
        assertEquals("id", LanguagePacks.normalizeTag("id-ID"));
        assertEquals("ja", LanguagePacks.normalizeTag("ja-JP"));
        // Chinese resolves through the bundled zh-rCN resources, so the
        // pack lookup intentionally returns null.
        assertNull(LanguagePacks.packNameForTag("zh-CN"));
        assertEquals("in", LanguagePacks.packNameForTag("id"));
        assertNull(LanguagePacks.normalizeTag("en"));
        assertNull(LanguagePacks.normalizeTag("en-US"));
        assertNull(LanguagePacks.normalizeTag(null));
        assertNull(LanguagePacks.normalizeTag(""));
        assertNull(LanguagePacks.normalizeTag("xx"));
        assertNull(LanguagePacks.normalizeTag("zhfoo"));
    }
}
