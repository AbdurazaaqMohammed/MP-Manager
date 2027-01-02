package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.feature.files.SettingsSearchHelper;

public class SettingsSearchHelperTest {

    @Test
    public void normalizeFoldsArabicVariantsAndDiacritics() {
        assertEquals("اعدادات الايقونه", SettingsSearchHelper.normalize("إِعْدَادَاتُ الأَيْقُونَةِ"));
        assertEquals("الهويه الموحده", SettingsSearchHelper.normalize("  الهُوِيَّة   المُوَحَّدة "));
        assertEquals("توقيع تلقايي", SettingsSearchHelper.normalize("توقيـــع تلقائي"));
    }

    @Test
    public void matchesCaseInsensitiveAndMultiToken() {
        String haystack = "Auto sign APKs using saved signature key";
        assertTrue(SettingsSearchHelper.matches(haystack, "SIGN"));
        assertTrue(SettingsSearchHelper.matches(haystack, "key auto"));
        assertTrue(SettingsSearchHelper.matches(haystack, "   "));
        assertTrue(SettingsSearchHelper.matches(haystack, null));
        assertFalse(SettingsSearchHelper.matches(haystack, "key missing"));
        assertFalse(SettingsSearchHelper.matches("", "sign"));
    }

    @Test
    public void matchesNormalizedArabicTokens() {
        String haystack = "إظهار أذونات الملفات في القائمة";
        assertTrue(SettingsSearchHelper.matches(haystack, "اذونات قائمه"));
        assertTrue(SettingsSearchHelper.matches(haystack, "قائمة الملفات"));
        assertFalse(SettingsSearchHelper.matches(haystack, "اذونات روت"));
    }
}
