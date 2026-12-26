package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;

/**
 * SearchFragment tail (Wave E): unsaved-changes warning dialog and the
 * exclude-list dialog on shared construction (builder-context MpFields
 * multiline field), tree-options popup via PopupMenus. The replace-error
 * and large-search warning dialogs share the construction but need a
 * failing replace / oversized search trigger; in-dialog validation
 * feedback routes through SearchFragment's MpFeedback helpers on the
 * activity-anchored route (see SearchFragmentFeedbackInstrumentedTest).
 */
@SdkSuppress(minSdkVersion = 29)
public class SearchFragmentDialogInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    private static final String OPEN_NAME = "com/example/Foo";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private File fontFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences searchPrefs;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        searchPrefs = context.getSharedPreferences("search_prefs", Context.MODE_PRIVATE);
        searchPrefs.edit().clear().commit();

        fontFile = new File(context.getCacheDir(), "search-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();

        dexFile = File.createTempFile("search-dialog-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    TYPE,
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null,
                    null,
                    null,
                    null,
                    List.of(new ImmutableMethod(TYPE, "foo", Collections.emptyList(), "V",
                            AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                            Collections.emptySet(), Collections.emptySet(),
                            new ImmutableMethodImplementation(1,
                                    List.of(new ImmutableInstruction10x(
                                            com.android.tools.smali.dexlib2.Opcode.RETURN_VOID)),
                                    null, null)))));
            pool.writeTo(store);
        } finally {
            store.close();
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(List.of(dexFile.getPath())))));
        android.app.Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        searchPrefs.edit().clear().commit();
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void treeOptionsPopupAndExcludeList() throws Exception {
        SearchFragment fragment = gotoSearchTab();

        // Tree options popup via PopupMenus.
        clickById(fragment, R.id.btn_treeview_options);
        View popup = pollPopupWindow(30_000);
        assertNotNull("Tree options popup shown", popup);
        instrumentation.runOnMainSync(() -> {
            List<String> texts = new ArrayList<>();
            for (TextView text : all(popup, TextView.class)) {
                texts.add(String.valueOf(text.getText()));
            }
            assertTrue("Collapse all row present: " + texts, texts.contains("Collapse all"));
            assertTrue("Expand all row present", texts.contains("Expand all"));
            assertTrue("Copy class names row present", texts.contains("Copy class names"));
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        Thread.sleep(300);

        // New search -> exclude list dialog -> OK persists -> reopen preset.
        clickById(fragment, R.id.btn_new_search);
        View search = pollByTitle(activity.getString(android.R.string.search_go), 30_000);
        assertNotNull("Search dialog shown", search);
        instrumentation.runOnMainSync(() -> {
            TextView excludeLink = search.findViewById(R.id.tv_exclude_list);
            assertNotNull("Exclude-list link present", excludeLink);
            assertTrue(excludeLink.performClick());
        });
        View exclude = pollByTitle(activity.getString(R.string.exclude_list), 30_000);
        assertNotNull("Exclude-list dialog shown", exclude);
        pollUntil(() -> !all(exclude, TextInputLayout.class).isEmpty()
                && all(exclude, TextInputLayout.class).get(0).getEditText() != null
                && all(exclude, TextInputLayout.class).get(0).getHeight() > 0,
                "Exclude field laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(exclude.findViewById(androidx.appcompat.R.id.alertTitle),
                    "exclude title");
            TextInputLayout field = all(exclude, TextInputLayout.class).get(0);
            CharSequence placeholder = field.getPlaceholderText();
            assertTrue("Placeholder carries the example paths",
                    placeholder != null && placeholder.toString().contains("com/gms/"));
            assertTrue("Multiline field keeps 3+ lines",
                    field.getEditText().getMinLines() >= 3);
            assertAppFont(field.getEditText(), "exclude input");
            field.getEditText().setText("com/example/\n");
        });
        assertButton48(exclude, android.R.id.button1);
        assertButton48(exclude, android.R.id.button2);
        clickButton(exclude, android.R.id.button1);
        awaitDetached(exclude);
        pollUntil(() -> "com/example/\n".equals(
                searchPrefs.getString("exclude_list", "")), "Exclude list persisted");

        instrumentation.runOnMainSync(() -> {
            TextView excludeLink = search.findViewById(R.id.tv_exclude_list);
            assertTrue(excludeLink.performClick());
        });
        View exclude2 = pollByTitle(activity.getString(R.string.exclude_list), 30_000);
        assertNotNull("Exclude-list dialog reshown", exclude2);
        pollUntil(() -> {
            TextInputLayout field = all(exclude2, TextInputLayout.class).get(0);
            return "com/example/\n".contentEquals(field.getEditText().getText());
        }, "Exclude field preset from persisted value");
        clickButton(exclude2, android.R.id.button2);
        awaitDetached(exclude2);
        clickButton(search, android.R.id.button2);
        awaitDetached(search);
    }

    @Test public void unsavedWarningDialog() throws Exception {
        // Reach the search tab first: opening a class covers the explorer
        // pager with the editor, after which the hidden pager no longer
        // instantiates the search page.
        SearchFragment fragment = gotoSearchTab();
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
        UnifiedEditorFragment editor = awaitEditorFragment();
        instrumentation.runOnMainSync(() -> {
            editor.getEditor().setSelection(0, 0);
            editor.getEditor().commitText("x", false, false);
        });
        instrumentation.waitForIdleSync();
        pollUntil(() -> !activity.tabs.isEmpty() && activity.tabs.get(0).isModified,
                "Tab marked modified");

        clickById(fragment, R.id.btn_new_search);
        View warning = pollByTitle(activity.getString(R.string.info), 30_000);
        assertNotNull("Unsaved warning shown", warning);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(warning.findViewById(androidx.appcompat.R.id.alertTitle),
                    "warning title");
            TextView message = warning.findViewById(android.R.id.message);
            assertEquals(activity.getString(R.string.save_code),
                    String.valueOf(message.getText()));
            assertAppFont(message, "warning message");
            TextView save = warning.findViewById(android.R.id.button1);
            assertEquals(activity.getString(R.string.save_and_continue),
                    save.getText().toString());
            assertAppFont(save, "save-and-continue action");
            TextView cancel = warning.findViewById(android.R.id.button3);
            assertEquals(activity.getString(android.R.string.cancel),
                    cancel.getText().toString());
            assertAppFont(cancel, "warning cancel");
        });
        assertButton48(warning, android.R.id.button1);
        assertButton48(warning, android.R.id.button3);
        clickButton(warning, android.R.id.button3);
        awaitDetached(warning);
        assertEquals("Search dialog did not open after cancel", null,
                pollByTitle(activity.getString(android.R.string.search_go), 2_000));
    }

    private SearchFragment gotoSearchTab() throws Exception {
        instrumentation.runOnMainSync(() -> {
            ViewPager2 pager = activity.findViewById(R.id.explorer_view_pager);
            assertNotNull("Explorer pager present", pager);
            pager.setCurrentItem(2, false);
        });
        instrumentation.waitForIdleSync();
        AtomicReference<SearchFragment> found = new AtomicReference<>();
        pollUntil(() -> {
            for (androidx.fragment.app.Fragment fragment
                    : activity.getSupportFragmentManager().getFragments()) {
                if (fragment instanceof SearchFragment search && search.isAdded()
                        && search.getView() != null) {
                    found.set(search);
                    return true;
                }
            }
            return false;
        }, "Search fragment added");
        return found.get();
    }

    private UnifiedEditorFragment awaitEditorFragment() throws Exception {
        AtomicReference<UnifiedEditorFragment> found = new AtomicReference<>();
        pollUntil(() -> {
            UnifiedEditorFragment fragment = null;
            try {
                fragment = activity.getCurrentFragment();
            } catch (Throwable ignored) {
            }
            if (fragment != null && fragment.getEditor() != null
                    && fragment.getEditor().getText() != null
                    && fragment.getEditor().getText().length() > 0) {
                found.set(fragment);
                return true;
            }
            return false;
        }, "Editor fragment ready");
        return found.get();
    }

    private void clickById(SearchFragment fragment, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View view = fragment.getView().findViewById(id);
            assertNotNull("View present: " + id, view);
            assertTrue("Click handled: " + id, view.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private View pollPopupWindow(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                for (TextView text : all(root, TextView.class)) {
                    if ("Collapse all".contentEquals(text.getText())) return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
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

    private String shellRead(String command) throws Exception {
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

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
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
}
