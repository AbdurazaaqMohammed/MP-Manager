package io.github.abdu.testsupport;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.ui.reader.pdf.PdfHighlightOverlay;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertTrue;

/** Shared helpers of the instrumented tests. Each method body moved here unchanged. */
public final class InstrumentedTestSupport {
    private InstrumentedTestSupport() {}

    public static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    public static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }

    public static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
    }

    public static void assertFullyVisible(View view) {
        Rect visible = new Rect();
        assertTrue("Control is on screen: " + describe(view), view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally: " + describe(view), view.getWidth(), visible.width());
        assertEquals("Control fits vertically: " + describe(view), view.getHeight(), visible.height());
    }

    public static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    public static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    public static void cancelIfAttached(View root) {
        if (root != null && root.isAttachedToWindow()) root.findViewById(android.R.id.button2).performClick();
    }

    public static void collectOverlays(View view,
                                        List<PdfHighlightOverlay> out) {
        if (view instanceof PdfHighlightOverlay) {
            out.add((PdfHighlightOverlay) view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectOverlays(group.getChildAt(i), out);
        }
    }

    public static void collectTexts(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectTexts(group.getChildAt(i), out);
        }
    }

    public static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }

    public static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    public static String describe(View view) {
        CharSequence label = view instanceof TextView text ? text.getText()
                : view instanceof TextInputLayout field ? field.getHint() : view.getContentDescription();
        return view.getClass().getSimpleName() + " [" + label + ", id=" + view.getId() + "]";
    }

    public static String editorTextOf(Object fragment) {
        try {
            Object editor = fragment.getClass().getMethod("getEditor").invoke(fragment);
            if (editor == null) return "";
            Object text = editor.getClass().getMethod("getText").invoke(editor);
            return text == null ? "" : text.toString();
        } catch (Exception e) {
            throw new AssertionError("reflective editor text failed", e);
        }
    }

    public static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    public static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static Button findButton(View view, String text) {
        if (view instanceof Button button && text.equals(button.getText().toString())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButton(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static <T extends View> T findByType(View root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findByType(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static MaterialCheckBox findCheckBox(View view, String text) {
        if (view instanceof MaterialCheckBox checkBox
                && text.contentEquals(checkBox.getText())) {
            return checkBox;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialCheckBox found = findCheckBox(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static TextInputLayout findLayoutByHintContaining(View view, String needle) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && layout.getHint().toString().contains(needle)) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findLayoutByHintContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static View findSaveButton(View view, String saveLabel) {
        if (view instanceof android.widget.Button
                && (saveLabel.equals(view.getContentDescription() == null
                        ? "" : view.getContentDescription().toString())
                        || (view instanceof TextView textView
                                && saveLabel.equals(textView.getText().toString())))) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findSaveButton(group.getChildAt(i), saveLabel);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static ScrollView findScrollView(View root) {
        if (root instanceof ScrollView scroll) return scroll;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    public static TextView findTextStartingWith(View view, String prefix) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().startsWith(prefix)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextStartingWith(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static TextView findTextViewExact(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewExact(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static <T extends View> T first(View root, Class<T> type) {
        if (root == null) return null;
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = first(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static TypeBlock firstTypeBlock(ArscDataPort data) {
        for (PackageBlock pkg : data.packages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock block = blocks.next();
                    if (block != null) return block;
                }
            }
        }
        return null;
    }

    public static Object getField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception e) {
            throw new AssertionError("Cannot read field " + name, e);
        }
    }

    public static boolean hasAncestorOfType(View view, Class<? extends View> type) {
        View current = view;
        while (current != null) {
            if (type.isInstance(current.getParent())) return true;
            if (current.getParent() instanceof View parent) current = parent;
            else return false;
        }
        return false;
    }

    public static String nameValue(int i) {
        return String.format("name-%03d-abcdefghijklmnopqrstuv", i);
    }

    public static String noteValue(int i) {
        return String.format("note-%03d-abcdefghijklmnopqrstuv", i);
    }

    public static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    public static int pixelAt(Bitmap bitmap, View view, int x, int y) {
        Rect rect = bounds(view);
        return bitmap.getPixel(rect.left + x, rect.top + y);
    }

    public static byte[] pngBytes(int color) {
        Bitmap bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }

    public static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }

    public static TextView text(View view, String value) {
        for (TextView candidate : all(view, TextView.class)) {
            if (value.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }
}
