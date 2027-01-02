package io.github.abdu.testsupport;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdu.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdu.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.ui.editor.text.PagedTextEditorActivity;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdurazaaqmohammed.MPManager.R;
import static io.github.abdu.testsupport.InstrumentedTestSupport.all;
import static io.github.abdu.testsupport.InstrumentedTestSupport.find;
import static io.github.abdu.testsupport.InstrumentedTestSupport.findTextViewContaining;
import static io.github.abdu.testsupport.InstrumentedTestSupport.getField;

/** Shared helpers of the instrumented tests. Each method body moved here unchanged. */
public final class InstrumentedFlowSupport {
    private InstrumentedFlowSupport() {}

public static String shellRead(Instrumentation instrumentation, String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

public static void clickButton(Instrumentation instrumentation, View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

public static void pollUntil(Instrumentation instrumentation, java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(120);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

public static void awaitDetached(Instrumentation instrumentation, View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

public static void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

public static boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

public static void assertFont(TextView text, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
    }

public static int dp48(Context context) {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

public static SharedPreferences packPrefs(Context context) { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }

public static int pollLoaded(TranslationModeActivity host, Instrumentation instrumentation) throws Exception {
        Pattern pattern = Pattern.compile("^0/(\\d+)$");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int[] found = {-1};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = -1;
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
                if (last[0] != null) {
                    Matcher matcher = pattern.matcher(last[0]);
                    if (matcher.matches()) found[0] = Integer.parseInt(matcher.group(1));
                }
            });
            if (found[0] > 0) return found[0];
            Thread.sleep(200);
        }
        fail("Timed out waiting for loaded subtitle 0/N; last=" + last[0]);
        return -1;
    }

public static boolean pollDetached(Instrumentation instrumentation, View root, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return true;
            Thread.sleep(50);
        }
        instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
        return !attached[0];
    }

public static NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

public static View pollWindows(java.util.function.Supplier<View> finder, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        View found = finder.get();
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(200);
            found = finder.get();
        }
        assertNotNull(what, found);
        return found;
    }

public static SharedPreferences defaults(Context context) { return PreferenceManager.getDefaultSharedPreferences(context); }

public static UnifiedReaderActivity launch(List activities, Context context, Instrumentation instrumentation, File file) {
        UnifiedReaderActivity activity = (UnifiedReaderActivity) instrumentation.startActivitySync(
                new Intent(context, UnifiedReaderActivity.class)
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_PATH, file.getAbsolutePath())
                        .putExtra(UnifiedReaderActivity.EXTRA_FILE_NAME, file.getName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        activities.add(activity);
        assertNotNull("Unified reader launched", activity);
        return activity;
    }

public static TextView findTextContaining(View root, String needle) {
        if (needle == null || needle.isEmpty()) return null;
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

public static void resetFixture(File fixtureDir, File fixtureFile, String fixtureJson) throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), fixtureJson.getBytes(StandardCharsets.UTF_8));
    }

public static TextView findTextExact(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

public static boolean rowTextContains(View row, String needle) {
        for (TextView text : all(row, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) return true;
        }
        return false;
    }

public static List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

public static File extractRealArsc(Context context) throws Exception {
        File out = new File(context.getCacheDir(), "probe-resources.arsc");
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("resources.arsc".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("resources.arsc not found in the test APK");
    }

public static boolean isDirtyOnMain(Instrumentation instrumentation, Object target) {
        final java.util.concurrent.atomic.AtomicBoolean v = new java.util.concurrent.atomic.AtomicBoolean();
        instrumentation.runOnMainSync(() -> v.set(((PagedTextEditorActivity) target).isPageDirty()));
        return v.get();
    }

public static File extractArsc(Context context) throws Exception {
        File out = new File(context.getCacheDir(), "probe-resources.arsc");
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("resources.arsc".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("resources.arsc not found in the test APK");
    }

public static TextView findTextContainingInHost(MainActivity host, String needle) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null
                    && candidate.getText().toString().contains(needle)) {
                return candidate;
            }
        }
        return null;
    }

public static void clickListItem(Instrumentation instrumentation, ListView list, int position) throws Exception {
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

public static void pollHeightAtLeast(Instrumentation instrumentation, View view, int minPx, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int seen = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> current = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> current.set(view.getHeight()));
            seen = current.get();
            if (seen >= minPx) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Height " + seen + " < " + minPx);
    }

public static SharedPreferences prefs(Context context) { return PreferenceManager.getDefaultSharedPreferences(context); }

public static EditText findEditText(View root) {
        List<EditText> edits = all(root, EditText.class);
        return edits.isEmpty() ? null : edits.get(0);
    }

public static View clickableAncestor(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor.isClickable()) return cursor;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

public static void invoke(Method method, Object... args) {
        try {
            method.invoke(null, args);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

public static void clickPopupItem(Instrumentation instrumentation, View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list = (android.widget.ListView) row.getParent();
                    int index = list.indexOfChild(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text);
        });
        instrumentation.waitForIdleSync();
    }

public static void awaitFrame(ComponentGalleryActivity activity, Instrumentation instrumentation) throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView()
                        .postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

public static TextView findText(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

public static String fieldError(Instrumentation instrumentation, TextInputLayout field) {
        AtomicReference<String> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                error.set(field.getError() == null ? null : field.getError().toString()));
        return error.get();
    }

public static void pollSubtitleExact(TranslationModeActivity host, Instrumentation instrumentation, String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
            });
            if (expected.equals(last[0])) return;
            Thread.sleep(200);
        }
        fail("Timed out waiting for subtitle " + expected + "; last=" + last[0]);
    }

public static void assertDialogShown(Instrumentation instrumentation, View dialog, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(role,
                dialog.isShown() && dialog.isAttachedToWindow()));
    }

public static boolean dialogHasText(Instrumentation instrumentation, View dialog, String needle) {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() ->
                found.set(findTextViewContaining(dialog, needle) != null));
        return Boolean.TRUE.equals(found.get());
    }

public static String expectedInvalidRegexError(MainActivity host, String pattern) {
        try {
            Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
            return host.getString(R.string.invalid_regex);
        } catch (PatternSyntaxException e) {
            return e.getIndex() >= 0
                    ? host.getString(R.string.invalid_regex_at_index, e.getIndex())
                    : host.getString(R.string.invalid_regex);
        }
    }

public static void clickFirstListItem(Instrumentation instrumentation, View popup) {
        instrumentation.runOnMainSync(() -> {
            ListView list = find(popup, ListView.class);
            assertNotNull("Popup list present", list);
            assertTrue("Popup has an item", list.getCount() > 0);
            list.performItemClick(list.getAdapter().getView(0, null, list), 0,
                    list.getAdapter().getItemId(0));
        });
    }

public static RecyclerView findRecycler(View root) {
        return find(root, RecyclerView.class);
    }

public static void pollError(Instrumentation instrumentation, TextInputLayout layout, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        CharSequence seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<CharSequence> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(layout.getError()));
            seen = current.get();
            if (expected.contentEquals(seen == null ? "" : seen)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Field error not shown; seen: " + seen);
    }

public static void settle(Instrumentation instrumentation, View root) throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> root.postOnAnimation(() ->
                root.postOnAnimation(frames::countDown)));
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

public static <T> T callOffMain(Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "vault-test-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }

public static void assertReadable(int foreground, int background) {
        assertTrue("Text contrast >= 4.5:1", ColorUtils.calculateContrast(foreground, background) >= 4.5);
    }

public static void clickView(Instrumentation instrumentation, View view) {
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Clickable view present", view);
            view.performClick();
        });
        instrumentation.waitForIdleSync();
    }

public static void selectListRow(Instrumentation instrumentation, ListView list, int position) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View row = null;
            int childIndex = position - list.getFirstVisiblePosition();
            if (childIndex >= 0 && childIndex < list.getChildCount()) {
                row = list.getChildAt(childIndex);
            }
            View viewForClick = row != null && row.isShown() ? row
                    : list.getAdapter().getView(position, null, list);
            clicked.set(list.performItemClick(viewForClick, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Row selection performed for position " + position,
                Boolean.TRUE.equals(clicked.get()));
    }

public static String buttonText(Instrumentation instrumentation, View dialog, int buttonId) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            text.set(button instanceof TextView textView ? textView.getText().toString() : null);
        });
        return text.get();
    }

public static Object objectFieldOnMain(Instrumentation instrumentation, Object target, String name) {
        AtomicReference<Object> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                for (Class<?> type = target.getClass(); type != null;
                     type = type.getSuperclass()) {
                    try {
                        Field field = type.getDeclaredField(name);
                        field.setAccessible(true);
                        value.set(field.get(target));
                        return;
                    } catch (NoSuchFieldException ignored) {
                        // walk up to the superclass
                    }
                }
                fail("No field named " + name);
            } catch (AssertionError e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

public static void nibble(Instrumentation instrumentation, Activity activity, int digit) throws Exception {
        Method method = HexEditorActivity.class.getDeclaredMethod("inputNibble", int.class);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                method.invoke(activity, digit);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

public static void pollPagedReady(Instrumentation instrumentation, PagedTextEditorActivity activity, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Object> paged = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> paged.set(getField(activity, "paged")));
            if (paged.get() != null) return;
            Thread.sleep(200);
        }
        fail("Paged file never became ready");
    }

public static Object mainGet(Instrumentation instrumentation, Object target, String name) {
        AtomicReference<Object> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> value.set(getField(target, name)));
        return value.get();
    }

public static View rowView(ListView list, int position) {
        View row = list.getChildAt(position - list.getFirstVisiblePosition());
        assertNotNull("Rendered row " + position, row);
        return row;
    }

public static void gotoTab(DexEditorActivity activity, Instrumentation instrumentation, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ViewPager2 pager = activity.findViewById(R.id.explorer_view_pager);
            assertNotNull("Explorer pager present", pager);
            pager.setCurrentItem(position, false);
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(300);
    }

public static Toolbar fragmentToolbar(SmaliMethodFieldListFragment fragment) {
        List<Toolbar> toolbars = all(fragment.getView(), Toolbar.class);
        assertFalse("Fragment toolbar present", toolbars.isEmpty());
        return toolbars.get(0);
    }

public static boolean hasSwitch(View row) {
        return !all(row, SwitchCompat.class).isEmpty();
    }

public static List<RecyclerView> recyclerViews(View root) {
        return all(root, RecyclerView.class);
    }

public static String hostString(DexEditorActivity activity, int res) {
        return activity.getString(res);
    }

public static View dialogRoot(AlertDialog dialog) { return dialog.getWindow().getDecorView(); }

public static void settle(MainActivity activity, Instrumentation instrumentation) throws Exception {
        instrumentation.waitForIdleSync();
        if (activity == null) return;
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView().postOnAnimation(frames::countDown)));
        assertTrue("Host frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(300, 5000);
    }

public static SharedPreferences profilePrefs(Context context) { return context.getSharedPreferences("command_helper", Context.MODE_PRIVATE); }

public static ClipboardManager clipboard(Context context) { return (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE); }

public static View findButtonInWindowWithText(String text, int buttonId) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            boolean hasText = false;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    hasText = true;
                    break;
                }
            }
            if (hasText) {
                View found = root.findViewById(buttonId);
                if (found != null) return found;
            }
        }
        return null;
    }

public static View findDialogButton() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View button = root.findViewById(android.R.id.button1);
            if (button != null && button.isShown()) return button;
        }
        return null;
    }

public static void awaitOnMain(Instrumentation instrumentation, String message, long timeoutMs, Supplier<Boolean> condition)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            boolean[] result = {false};
            instrumentation.runOnMainSync(() -> result[0] = condition.get());
            if (result[0]) return;
            if (System.currentTimeMillis() >= deadline) fail(message);
            Thread.sleep(100);
        }
    }

public static File extractClassesDex(Context context, String name) throws Exception {
        File out = new File(context.getCacheDir(), name);
        try (ZipFile zip = new ZipFile(new File(context.getApplicationInfo().sourceDir))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if ("classes.dex".equals(entry.getName())) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, out.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                    return out;
                }
            }
        }
        throw new AssertionError("classes.dex not found in the test APK");
    }

public static void clearLastFilter(Instrumentation instrumentation, SharedPreferences translationPrefs) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_last_filter").commit()));
        instrumentation.waitForIdleSync();
    }
}
