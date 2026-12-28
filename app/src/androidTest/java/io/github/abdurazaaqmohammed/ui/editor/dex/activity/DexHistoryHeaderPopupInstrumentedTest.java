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
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * DexEditorActivity popup tail (Wave E): the History "Recently" header
 * menu — the last raw PopupMenu in the activity — now goes through
 * PopupMenus.show. Drives the real path: open a class (seeds history),
 * back to the explorer, history tab, header menu, Clear all.
 */
@SdkSuppress(minSdkVersion = 29)
public class DexHistoryHeaderPopupInstrumentedTest {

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

        dexFile = File.createTempFile("history-header-", ".dex", context.getCacheDir());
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
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void recentlyHeaderClearAllPopup() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
        instrumentation.waitForIdleSync();
        pollUntil(() -> historySize() > 0, "History seeded by opening the class");

        // Back hides the editor pager and returns to the explorer.
        instrumentation.runOnMainSync(() -> activity.onBackPressed());
        instrumentation.waitForIdleSync();
        Thread.sleep(500);
        gotoTab(1);
        pollUntil(() -> recyclerRowHasText(explorerRoot(), "Recently"),
                "Recently header visible on the history page");

        View headerMenu = findHeaderMenu(explorerRoot());
        assertNotNull("Header menu button present", headerMenu);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Header menu keeps a 48dp target",
                    headerMenu.getWidth() >= dp(48) && headerMenu.getHeight() >= dp(48));
            assertEquals(activity.getString(R.string.more),
                    String.valueOf(headerMenu.getContentDescription()));
        });

        // First open: back-dismiss keeps the history intact.
        instrumentation.runOnMainSync(() -> assertTrue(headerMenu.performClick()));
        View popup = pollPopupText("Clear all", 30_000);
        assertNotNull("Clear-all popup shown", popup);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        Thread.sleep(300);
        assertTrue("Back-dismiss keeps history", historySize() > 0);

        // Reopen and clear: header disappears and the store is empty.
        View headerMenu2 = findHeaderMenu(explorerRoot());
        instrumentation.runOnMainSync(() -> assertTrue(headerMenu2.performClick()));
        View popup2 = pollPopupText("Clear all", 30_000);
        assertNotNull("Clear-all popup reshown", popup2);
        clickPopupItem(popup2, "Clear all");
        pollUntil(() -> historySize() == 0, "History cleared via Clear all");
        pollUntil(() -> !recyclerRowHasText(explorerRoot(), "Recently"),
                "Recently header gone after clearing");
    }

    private int historySize() {
        try {
            Field field = DexEditorActivity.class.getDeclaredField("historyNodes");
            field.setAccessible(true);
            return ((List<?>) field.get(activity)).size();
        } catch (Exception e) {
            return -1;
        }
    }

    private View explorerRoot() {
        return activity.findViewById(R.id.explorer_view_pager);
    }

    private View findHeaderMenu(View root) {
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && "Recently".contentEquals(text.getText())) {
                View row = text;
                while (row.getParent() instanceof View parent
                        && !(parent instanceof RecyclerView)) {
                    row = parent;
                }
                View menu = row.findViewById(R.id.header_menu);
                if (menu != null) return menu;
            }
        }
        return null;
    }

    private void gotoTab(int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ViewPager2 pager = activity.findViewById(R.id.explorer_view_pager);
            assertNotNull("Explorer pager present", pager);
            pager.setCurrentItem(position, false);
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(300);
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            for (TextView candidate : all(popup, TextView.class)) {
                if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                    View row = candidate;
                    while (row.getParent() instanceof View parent
                            && !(parent instanceof ListView)) {
                        row = parent;
                    }
                    ListView list = (ListView) row.getParent();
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

    private boolean recyclerRowHasText(View root, String needle) {
        if (root == null) return false;
        for (RecyclerView recycler : all(root, RecyclerView.class)) {
            for (int i = 0; i < recycler.getChildCount(); i++) {
                for (TextView text : all(recycler.getChildAt(i), TextView.class)) {
                    if (text.getText() != null
                            && text.getText().toString().contains(needle)) return true;
                }
            }
        }
        return false;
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
