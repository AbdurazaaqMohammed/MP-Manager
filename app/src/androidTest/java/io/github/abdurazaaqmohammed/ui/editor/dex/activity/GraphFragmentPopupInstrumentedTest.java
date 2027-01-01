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
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;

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
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.GraphFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;

/**
 * GraphFragment popup (Wave E): the flowchart tab's long-press copy/Locate
 * menu — the last raw PopupMenu in the Dex editor cluster — via
 * PopupMenus. Reached through the real path: method list -> long-press
 * foo() -> View flowchart -> long-press the drawer button.
 */
@SdkSuppress(minSdkVersion = 29)
public class GraphFragmentPopupInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    private static final String OPEN_NAME = "com/example/Foo";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private File fontFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences navPrefs;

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
        navPrefs = context.getSharedPreferences("smali_nav_menu_prefs", Context.MODE_PRIVATE);
        navPrefs.edit().clear().commit();

        fontFile = new File(context.getFilesDir(), "nav-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();

        dexFile = File.createTempFile("nav-list-dialog-", ".dex", context.getFilesDir());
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
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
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
        navPrefs.edit().clear().commit();
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void flowchartLongPressPopup() throws Exception {
        SmaliMethodFieldListFragment fragment = openMethodList();

        // Method popup -> View flowchart opens the GraphFragment tab.
        View popup = longPressFooRowAndPollPopup(fragment);
        assertNotNull("Method popup shown", popup);
        clickPopupItem(popup, hostString(R.string.view_flowchart));

        AtomicReference<GraphFragment> graphRef = new AtomicReference<>();
        pollUntil(() -> {
            for (androidx.fragment.app.Fragment candidate
                    : activity.getSupportFragmentManager().getFragments()) {
                if (candidate instanceof GraphFragment graph && graph.isAdded()
                        && graph.getView() != null
                        && graph.getView().findViewById(R.id.linear_left) != null) {
                    graphRef.set(graph);
                    return true;
                }
            }
            return false;
        }, "Flowchart GraphFragment shown");
        GraphFragment graph = graphRef.get();

        // Long-press the drawer button -> copy/Locate popup (the migrated
        // site). The first long-press may be intercepted by the long-press
        // hints dialog; dismiss it and retry.
        View graphPopup = null;
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline && graphPopup == null) {
            if (dismissLongPressHint()) {
                instrumentation.waitForIdleSync();
                Thread.sleep(300);
            }
            instrumentation.runOnMainSync(() -> {
                View menuBtn = graph.getView().findViewById(R.id.linear_left);
                assertNotNull("Drawer button present", menuBtn);
                menuBtn.performLongClick();
            });
            instrumentation.waitForIdleSync();
            graphPopup = pollPopupText("Locate", 5_000);
            if (graphPopup == null) Thread.sleep(300);
        }
        assertNotNull("Flowchart popup shown", graphPopup);
        final View foundPopup = graphPopup;
        instrumentation.runOnMainSync(() -> {
            List<String> texts = popupTexts(foundPopup);
            assertTrue("Descriptor row present: " + texts,
                    texts.contains("L" + OPEN_NAME + ";"));
            assertTrue("Dotted row present", texts.contains("com.example.Foo"));
            assertTrue("Locate row present", texts.contains("Locate"));
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
    }

    private boolean dismissLongPressHint() {
        boolean[] dismissed = {false};
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown()
                        || root == activity.getWindow().peekDecorView()) continue;
                boolean hint = false;
                for (TextView text : all(root, TextView.class)) {
                    if (text.getText() != null
                            && text.getText().toString().contains("Long-press actions")) {
                        hint = true;
                    }
                }
                if (hint) {
                    View ok = root.findViewById(android.R.id.button1);
                    if (ok != null) dismissed[0] = ok.performClick();
                }
            }
        });
        return dismissed[0];
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof android.widget.ListView)) {
                        row = parent;
                    }
                    android.widget.ListView list =
                            (android.widget.ListView) row.getParent();
                    int index = list.getPositionForView(row);
                    assertTrue("Popup item click handled: " + text,
                            list.performItemClick(row, index,
                                    list.getAdapter().getItemId(index)));
                    return;
                }
            }
            throw new AssertionError("Popup item not found: " + text
                    + "; popup texts=" + popupTexts(popup));
        });
        instrumentation.waitForIdleSync();
    }

    private List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private View pollPopupText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && candidate.getText().toString().contains(text)) return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private SmaliMethodFieldListFragment openMethodList() throws Exception {
        instrumentation.runOnMainSync(() -> activity.getCurrentFragment().showMethodFieldList());
        pollUntil(() -> activity.smaliMethodsFieldsStringsFragment != null
                && activity.smaliMethodsFieldsStringsFragment.isAdded()
                && activity.smaliMethodsFieldsStringsFragment.getView() != null
                && !recyclerViews(activity.smaliMethodsFieldsStringsFragment.getView())
                        .isEmpty()
                && recyclerViews(activity.smaliMethodsFieldsStringsFragment.getView())
                        .get(0).getAdapter() != null
                && recyclerViews(activity.smaliMethodsFieldsStringsFragment.getView())
                        .get(0).getAdapter().getItemCount() > 0,
                "Method list fragment loaded with rows");
        return activity.smaliMethodsFieldsStringsFragment;
    }

    private View longPressFooRowAndPollPopup(SmaliMethodFieldListFragment fragment)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            final View[] longClicked = {null};
            instrumentation.runOnMainSync(() -> {
                for (RecyclerView recycler : recyclerViews(fragment.getView())) {
                    for (int i = 0; i < recycler.getChildCount(); i++) {
                        View row = recycler.getChildAt(i);
                        if (rowTextContains(row, "foo")) {
                            for (View candidate : all(row, View.class)) {
                                if (candidate.hasOnLongClickListeners()
                                        && candidate.performLongClick()) {
                                    longClicked[0] = candidate;
                                    break;
                                }
                            }
                        }
                        if (longClicked[0] != null) break;
                    }
                    if (longClicked[0] != null) break;
                }
            });
            if (longClicked[0] != null) {
                View popup = pollPopupWindow(10_000);
                if (popup != null) return popup;
            }
            Thread.sleep(300);
        }
        return null;
    }

    private void openNavPrefs(SmaliMethodFieldListFragment fragment) throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue(
                fragmentToolbar(fragment).getMenu().performIdentifierAction(
                        R.id.nav_menu_settings, 0)));
        instrumentation.waitForIdleSync();
    }

    private Toolbar fragmentToolbar(SmaliMethodFieldListFragment fragment) {
        List<Toolbar> toolbars = all(fragment.getView(), Toolbar.class);
        assertFalse("Fragment toolbar present", toolbars.isEmpty());
        return toolbars.get(0);
    }

    private void pollNavRows(View dialog) throws Exception {
        pollUntil(() -> !all(dialog, SwitchCompat.class).isEmpty()
                && firstSwitchRowQuiet(dialog) != null
                && firstSwitchRowQuiet(dialog).getHeight() >= dp(48),
                "Nav switch rows laid out at 48dp");
    }

    private void toggleFirstFindUsagesRow(View dialog) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View row = firstSwitchRow(dialog, hostString(R.string.find_usages));
            assertTrue("Row click handled", row.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private View firstSwitchRowQuiet(View dialog) {
        try {
            return firstSwitchRow(dialog, hostString(R.string.find_usages));
        } catch (AssertionError e) {
            return null;
        }
    }

    private View firstSwitchRow(View dialog, String label) {
        for (TextView text : all(dialog, TextView.class)) {
            if (label.contentEquals(text.getText())) {
                View current = text;
                while (current != null && !(current instanceof LinearLayout)
                        || current != null && !hasSwitch(current)) {
                    current = current.getParent() instanceof View parent ? parent : null;
                    if (current instanceof LinearLayout && hasSwitch(current)) return current;
                }
                throw new AssertionError("Switch row not found for label " + label);
            }
        }
        throw new AssertionError("Label not found: " + label);
    }

    private boolean hasSwitch(View row) {
        return !all(row, SwitchCompat.class).isEmpty();
    }

    private boolean rowTextContains(View row, String needle) {
        for (TextView text : all(row, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) return true;
        }
        return false;
    }

    private List<RecyclerView> recyclerViews(View root) {
        return all(root, RecyclerView.class);
    }

    private String hostString(int res) {
        return activity.getString(res);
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

    private View pollPopupWindow(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity || !root.isShown() || !root.isLaidOut()
                        || root == activity.getWindow().peekDecorView()) continue;
                for (TextView text : all(root, TextView.class)) {
                    if (text.getText() != null && hostString(R.string.copy_method_signature)
                            .contentEquals(text.getText())) return root;
                }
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
