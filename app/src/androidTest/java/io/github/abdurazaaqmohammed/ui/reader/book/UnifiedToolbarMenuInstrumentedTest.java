package io.github.abdurazaaqmohammed.ui.reader.book;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.epub.EpubFixtures;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;

/**
 * Regression for the disappearing toolbar buttons: the menu must survive
 * setSupportActionBar and engine load, with visible Theme and Settings
 * actions. Theme cycles the shared ThemeMode; Settings opens the dialog.
 */
public class UnifiedToolbarMenuInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private final List<Activity> activities = new ArrayList<>();

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
    }

    @After
    public void tearDown() {
        for (Activity activity : activities) {
            instrumentation.runOnMainSync(activity::finish);
        }
        activities.clear();
    }

    @Test
    public void toolbarMenuSurvivesLoadWithThemeAndSettings() throws Exception {
        File epub = EpubFixtures.nestedBook(context.getCacheDir());
        UnifiedReaderActivity activity = launch(epub);
        await(() -> onMain(() -> field(activity, "engine")) != null, "engine open", 30_000);
        Thread.sleep(800);

        Toolbar toolbar = onMain(() -> field(activity, "toolbar"));
        assertEquals("menu populated after load", 14, toolbar.getMenu().size());
        assertEquals(View.VISIBLE, toolbar.getVisibility());

        View themeButton = awaitView(
                () -> findByContentDescription(activity,
                        context.getString(R.string.reader_theme_action)),
                "theme action visible", 15_000);
        View settingsButton = awaitView(
                () -> findByContentDescription(activity,
                        context.getString(R.string.pdf_reader_settings)),
                "settings action visible", 15_000);
        assertNotNull("search action visible", findByContentDescription(activity,
                context.getString(R.string.reader_search)));

        ReaderPrefs.ThemeMode before = onMain(() -> {
            ReaderSettingsRepository settings = field(activity, "settings");
            return settings.themeMode();
        });
        instrumentation.runOnMainSync(themeButton::performClick);
        ReaderPrefs.ThemeMode after = onMain(() -> {
            ReaderSettingsRepository settings = field(activity, "settings");
            return settings.themeMode();
        });
        assertTrue("theme button cycles mode: " + before + " -> " + after, before != after);

        instrumentation.runOnMainSync(settingsButton::performClick);
        awaitView(() -> findTextContaining(context.getString(R.string.pdf_reader_settings)),
                "settings dialog shown", 15_000);
        View done = awaitView(() -> findDialogButton(), "settings done button", 10_000);
        instrumentation.runOnMainSync(done::performClick);
    }

    private UnifiedReaderActivity launch(File file) {
        UnifiedReaderActivity activity = (UnifiedReaderActivity) instrumentation.startActivitySync(
                new Intent(context, UnifiedReaderActivity.class)
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_PATH, file.getAbsolutePath())
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_NAME, file.getName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        assertNotNull("Unified reader launched", activity);
        return activity;
    }

    private View findByContentDescription(Activity activity, String description) {
        View decor = onMain(() -> activity.getWindow().getDecorView());
        return findByContentDescription(decor, description);
    }

    private static View findByContentDescription(View view, String description) {
        CharSequence cd = view.getContentDescription();
        if (cd != null && description.contentEquals(cd)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private TextView findTextContaining(String needle) {
        for (View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
            TextView found = findTextContaining(root, needle);
            if (found != null) return found;
        }
        return null;
    }

    private static TextView findTextContaining(View view, String needle) {
        if (view instanceof TextView
                && ((TextView) view).getText().toString().contains(needle)) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findDialogButton() {
        for (View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
            View button = root.findViewById(android.R.id.button1);
            if (button != null && button.isShown()) return button;
        }
        return null;
    }

    private <T> T onMain(Value<T> value) {
        AtomicReference<T> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                result.set(value.get());
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return result.get();
    }

    private <T extends View> T awaitView(Supplier<T> supplier, String message, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            T view = supplier.get();
            if (view != null) return view;
            Thread.sleep(100);
        }
        T view = supplier.get();
        assertNotNull(message, view);
        return view;
    }

    private static void await(Condition condition, String message, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition.check()) return;
            Thread.sleep(100);
        }
        assertTrue(message, condition.check());
    }

    private static Object[] lookupTargets(Object object) {
        if (object instanceof UnifiedReaderActivity) {
            UnifiedReaderActivity activity = (UnifiedReaderActivity) object;
            return new Object[]{
                    activity, activity.session(), activity.chrome, activity.pages,
                    activity.web, activity.marks, activity.selection, activity.gestures,
                    activity.theme, activity.search, activity.tts
            };
        }
        return new Object[]{object};
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object object, String name) {
        for (Object target : lookupTargets(object)) {
            if (target == null) continue;
            for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
                try {
                    Field field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    return (T) field.get(target);
                } catch (NoSuchFieldException ignored) {
                    // Try next superclass or controller owner.
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            }
        }
        throw new AssertionError(new NoSuchFieldException(name));
    }

    private interface Supplier<T> {
        T get() throws Exception;
    }

    private interface Value<T> {
        T get() throws Exception;
    }

    private interface Condition {
        boolean check() throws Exception;
    }
}
