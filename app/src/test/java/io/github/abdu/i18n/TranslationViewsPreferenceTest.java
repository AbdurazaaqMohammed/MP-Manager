package io.github.abdu.i18n;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import androidx.preference.Preference;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import io.github.abdu.i18n.TranslationViews;

/** Regressions for {@link TranslationViews#translatePreference} with SummaryProviders. */
public class TranslationViewsPreferenceTest {

    private static final class FakePreference implements TranslationViews.PreferenceTarget {
        private CharSequence title;
        private CharSequence summary;
        private CharSequence[] entries;
        private int selectedIndex = -1;
        private Preference.SummaryProvider<Preference> summaryProvider;

        FakePreference(CharSequence title, CharSequence summary, CharSequence[] entries) {
            this.title = title;
            this.summary = summary;
            this.entries = entries;
        }

        void select(int index) {
            this.selectedIndex = index;
        }

        void attachSimpleSummaryProvider() {
            this.summaryProvider = pref -> {
                if (entries == null || selectedIndex < 0 || selectedIndex >= entries.length) {
                    return "Not set";
                }
                return entries[selectedIndex];
            };
        }

        @Override
        public CharSequence getTitle() {
            return title;
        }

        @Override
        public void setTitle(CharSequence title) {
            this.title = title;
        }

        @Override
        public CharSequence[] getEntries() {
            return entries;
        }

        @Override
        public void setEntries(CharSequence[] entries) {
            this.entries = entries;
        }

        @Override
        public Preference.SummaryProvider<Preference> getSummaryProvider() {
            return summaryProvider;
        }

        @Override
        public void setSummaryProvider(Preference.SummaryProvider<Preference> provider) {
            this.summaryProvider = provider;
        }

        @Override
        public CharSequence getSummary() {
            if (summaryProvider != null) {
                return summaryProvider.provideSummary(null);
            }
            return summary;
        }

        @Override
        public void setSummary(CharSequence summary) {
            if (summaryProvider != null) {
                throw new IllegalStateException("Preference already has a SummaryProvider set.");
            }
            this.summary = summary;
        }
    }

    @Test
    public void listWithSimpleSummaryProviderTranslatesWithoutThrowing() {
        FakePreference pref = new FakePreference(
                "Font style",
                "unused XML summary",
                new CharSequence[]{"Normal", "Monospace"});
        pref.select(0);
        pref.attachSimpleSummaryProvider();

        Map<String, String> map = new HashMap<>();
        map.put("Font style", "字体样式");
        map.put("Normal", "常规");
        map.put("Monospace", "等宽");
        map.put("Not set", "未设置");

        TranslationViews.translatePreference(pref, map);

        assertEquals("字体样式", pref.getTitle());
        assertArrayEquals(new CharSequence[]{"常规", "等宽"}, pref.getEntries());
        assertEquals("常规", pref.getSummary());

        pref.select(1);
        assertEquals("等宽", pref.getSummary());

        pref.select(-1);
        assertEquals("未设置", pref.getSummary());
    }

    @Test
    public void preTranslatedListEntriesAreNotDoubleTranslated() {
        FakePreference pref = new FakePreference(
                "Label",
                null,
                new CharSequence[]{"Foo", "Keep"});
        pref.select(0);
        pref.attachSimpleSummaryProvider();

        Map<String, String> map = new HashMap<>();
        map.put("Foo", "Bar");
        map.put("Bar", "ShouldNotApplyAgain");

        TranslationViews.translatePreference(pref, map);

        assertArrayEquals(new CharSequence[]{"Bar", "Keep"}, pref.getEntries());
        assertEquals("Bar", pref.getSummary());
    }

    @Test
    public void repeatedTranslationReplacesMapWithoutDoubleWrappingProvider() {
        FakePreference pref = new FakePreference("Title", null, new CharSequence[]{"Normal"});
        pref.select(-1);
        Preference.SummaryProvider<Preference> base = p -> pref.selectedIndex < 0 ? "Not set" : "Ok";
        pref.setSummaryProvider(base);

        Map<String, String> zh = new HashMap<>();
        zh.put("Title", "标题");
        zh.put("Not set", "未设置");
        TranslationViews.translatePreference(pref, zh);
        assertEquals("未设置", pref.getSummary());

        pref.setTitle("Title");
        Map<String, String> ar = new HashMap<>();
        ar.put("Title", "العنوان");
        ar.put("Not set", "غير محدد");
        TranslationViews.translatePreference(pref, ar);

        assertEquals("العنوان", pref.getTitle());
        assertEquals("غير محدد", pref.getSummary());
        assertNotNull(pref.getSummaryProvider());
        pref.select(0);
        assertEquals("Ok", pref.getSummary());
    }

    @Test
    public void plainPreferenceStillTranslatesStaticTitleAndSummary() {
        FakePreference pref = new FakePreference("Show line numbers", "Display line numbers", null);
        Map<String, String> map = new HashMap<>();
        map.put("Show line numbers", "显示行号");
        map.put("Display line numbers", "显示编辑器行号");

        TranslationViews.translatePreference(pref, map);

        assertNull(pref.getSummaryProvider());
        assertEquals("显示行号", pref.getTitle());
        assertEquals("显示编辑器行号", pref.getSummary());
    }
}
