package io.github.abdu.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import io.github.abdu.i18n.TranslationViews;

/** Regressions for {@link TranslationViews#translateTextInputLayout} hint handling. */
public class TranslationViewsTextInputTest {

    private static final class FakeTextInputLayout implements TranslationViews.TextInputTarget {
        boolean hintEnabled = true;
        CharSequence hint;
        CharSequence childOwnHint;
        CharSequence placeholder;
        CharSequence helper;

        @Override
        public boolean isHintEnabled() {
            return hintEnabled;
        }

        @Override
        public CharSequence getHint() {
            return hint;
        }

        @Override
        public void setHint(CharSequence hint) {
            this.hint = hint;
        }

        @Override
        public CharSequence getChildHint() {
            // Mirrors TextInputEditText / MaterialAutoCompleteTextView delegating to parent TIL.
            return childOwnHint != null ? childOwnHint : (hintEnabled ? hint : null);
        }

        @Override
        public void clearChildHint() {
            childOwnHint = null;
        }

        @Override
        public CharSequence getPlaceholderText() {
            return placeholder;
        }

        @Override
        public void setPlaceholderText(CharSequence placeholder) {
            this.placeholder = placeholder;
        }

        @Override
        public CharSequence getHelperText() {
            return helper;
        }

        @Override
        public void setHelperText(CharSequence helper) {
            this.helper = helper;
        }
    }

    @Test
    public void translatesLayoutHintAndClearsDuplicateChildHint() {
        FakeTextInputLayout til = new FakeTextInputLayout();
        til.hint = "Text inside file";
        til.childOwnHint = "Text inside file";
        til.placeholder = "Optional filter";
        til.helper = "Helper note";

        Map<String, String> map = new HashMap<>();
        map.put("Text inside file", "文件内文本");
        map.put("Optional filter", "可选过滤");
        map.put("Helper note", "辅助说明");

        TranslationViews.translateTextInputLayout(til, map);

        assertEquals("文件内文本", til.getHint());
        assertNull("Child EditText must not keep a duplicate hint", til.childOwnHint);
        assertEquals("可选过滤", til.getPlaceholderText());
        assertEquals("辅助说明", til.getHelperText());
    }

    @Test
    public void movesChildHintToParentLayoutAndPreservesWhenUntranslated() {
        FakeTextInputLayout translated = new FakeTextInputLayout();
        translated.childOwnHint = "Enter password";

        Map<String, String> map = new HashMap<>();
        map.put("Enter password", "Введите пароль");

        TranslationViews.translateTextInputLayout(translated, map);
        assertEquals("Введите пароль", translated.getHint());
        assertNull(translated.childOwnHint);

        FakeTextInputLayout untranslated = new FakeTextInputLayout();
        untranslated.childOwnHint = "Custom label";
        TranslationViews.translateTextInputLayout(untranslated, map);
        assertEquals("Custom label", untranslated.getHint());
        assertNull(untranslated.childOwnHint);
    }

    @Test
    public void preservesChildHintWhenLayoutHintIsDisabled() {
        FakeTextInputLayout til = new FakeTextInputLayout();
        til.hintEnabled = false;
        til.childOwnHint = "Enter password";

        Map<String, String> map = new HashMap<>();
        map.put("Enter password", "Введите пароль");

        TranslationViews.translateTextInputLayout(til, map);
        assertNull(til.getHint());
        assertEquals("Enter password", til.childOwnHint);
    }

    @Test
    public void repeatedTranslationPassDoesNotDoubleTranslateOrRestoreChildHint() {
        FakeTextInputLayout til = new FakeTextInputLayout();
        til.hint = "Signed By";

        Map<String, String> map = new HashMap<>();
        map.put("Signed By", "Подписано");
        map.put("Подписано", "ShouldNotReTranslate");

        TranslationViews.translateTextInputLayout(til, map);
        assertEquals("Подписано", til.getHint());
        assertNull(til.childOwnHint);
    }
}
