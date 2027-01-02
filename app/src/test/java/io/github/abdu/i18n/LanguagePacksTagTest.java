package io.github.abdu.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.i18n.LanguagePacks;

/** Checks that language tags map to the supported language packs. */
public class LanguagePacksTagTest {

    @Test
    public void ukrainianTagsResolveToTheDownloadablePack() {
        assertEquals("uk", LanguagePacks.normalizeTag("uk-UA"));
        assertEquals("uk", LanguagePacks.packNameForTag("uk_UA"));
        assertEquals("uk", LanguagePacks.normalizePackName("uk"));
        assertEquals("uk", LanguagePacks.tagForPackName("uk"));
        assertNull(LanguagePacks.normalizeTag("ua"));
    }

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
        // Chinese is a downloadable pack like every other locale.
        assertEquals("zh-rCN", LanguagePacks.packNameForTag("zh-TW"));
        assertEquals("zh-rCN", LanguagePacks.packNameForTag("zh-Hant-TW"));
    }

    @Test
    public void installedPackRefreshIsDueOnceADay() {
        long day = 24L * 60L * 60L * 1000L;
        assertTrue(LanguagePacks.isRefreshDue(0L, 1000L));
        assertFalse(LanguagePacks.isRefreshDue(1000L, 1000L + day - 1));
        assertTrue(LanguagePacks.isRefreshDue(1000L, 1000L + day));
    }

    @Test
    public void packNamesNormalizeAliases() {
        assertEquals("zh-rCN", LanguagePacks.normalizePackName("zh-CN"));
        assertEquals("zh-rCN", LanguagePacks.normalizePackName("zh-rCN"));
        assertEquals("zh-rCN", LanguagePacks.normalizePackName("zh_CN"));
        assertEquals("in", LanguagePacks.normalizePackName("id"));
        assertEquals("in", LanguagePacks.normalizePackName("in"));
        assertEquals("de", LanguagePacks.normalizePackName("de"));
        assertNull(LanguagePacks.normalizePackName("xx"));
        assertNull(LanguagePacks.normalizePackName(""));
        assertNull(LanguagePacks.normalizePackName(null));
        assertEquals("zh-CN", LanguagePacks.tagForPackName("zh-rCN"));
        assertEquals("de", LanguagePacks.tagForPackName("de"));
        assertEquals("id", LanguagePacks.tagForPackName("in"));
        assertNull(LanguagePacks.tagForPackName("xx"));
    }

    @Test
    public void supportedTagsKeepTheirExistingMapping() {
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-CN"));
        assertEquals("zh-CN", LanguagePacks.normalizeTag("zh-Hans-CN"));
        assertEquals("id", LanguagePacks.normalizeTag("in"));
        assertEquals("id", LanguagePacks.normalizeTag("id-ID"));
        assertEquals("ja", LanguagePacks.normalizeTag("ja-JP"));
        assertEquals("zh-rCN", LanguagePacks.packNameForTag("zh-CN"));
        assertEquals("in", LanguagePacks.packNameForTag("id"));
        assertNull(LanguagePacks.normalizeTag("en"));
        assertNull(LanguagePacks.normalizeTag("en-US"));
        assertNull(LanguagePacks.normalizeTag(null));
        assertNull(LanguagePacks.normalizeTag(""));
        assertNull(LanguagePacks.normalizeTag("xx"));
        assertNull(LanguagePacks.normalizeTag("zhfoo"));
    }
}
