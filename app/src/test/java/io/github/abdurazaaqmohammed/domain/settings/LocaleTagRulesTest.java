package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.settings.LocaleTagRules;

public class LocaleTagRulesTest {

    private final LocaleTagRules rules = LocaleTagRules.defaultInstance;

    @Test
    public void matchLocaleTagIndexMapsChineseAndIndonesianTags() {
        String[] langTags = {"en", "zh-CN", "zh-TW", "id"};
        assertEquals(1, rules.matchLocaleTagIndex(langTags, "zh-Hans-CN,zh;q=0.9"));
        assertEquals(3, rules.matchLocaleTagIndex(langTags, "in-ID"));
        assertEquals(0, rules.matchLocaleTagIndex(langTags, null));
        assertEquals(0, rules.matchLocaleTagIndex(langTags, ""));
    }

    @Test
    public void matchLocaleTagIndexSkipsEntryAtZeroAndFallsBackToPrimary() {
        String[] langTags = {"en", "zh-CN", "zh-TW"};
        assertEquals(0, rules.matchLocaleTagIndex(langTags, "zh-HK"));
        assertEquals(2, rules.matchLocaleTagIndex(langTags, "zh_TW,zh;q=0.8"));
        // The loop starts at i = 1, so "en" at index 0 never matches. Result is 0.
        assertEquals(0, rules.matchLocaleTagIndex(langTags, "en-US,en"));
    }
}
