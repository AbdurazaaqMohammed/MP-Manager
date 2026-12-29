package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;

/**
 * ApkEditorSwitcher selected-state tokens (§8.61/§8.93): the selected drawer
 * home row uses the themed colorPrimary (never the hard-coded sky blue), and
 * code-built switch rows carry 48dp minimums, app font and a single accessible
 * label. The ARSC-side site shares the same pattern (compile-verified).
 */
public class ApkEditorSwitcherColorInstrumentedTest {

    private static final int SKY_BLUE = 0xFF00B0FF;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("switcher-color-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            new DexPool(Opcodes.getDefault()).writeTo(store);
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
                                new ArrayList<>(java.util.List.of(dexFile.getPath())))));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while (activity.classTree == null && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
    }

    @Test public void selectedHomeUsesPrimaryTokenAndRowSemantics() throws Exception {
        int primary = MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorPrimary, 0);

        // Code-built switch row: 48dp minimum, focusable, single accessible label.
        ApkEditorSwitcher.DrawerSwitchRow row = ApkEditorSwitcher.buildDrawerSwitchRow(
                activity, R.string.dex_editor_plus, primary, primary);
        assertTrue("Row minimum height >= 48dp: " + row.root.getMinimumHeight(),
                row.root.getMinimumHeight() >= min48Px);
        assertTrue("Row focusable", row.root.isFocusable());
        assertEquals(context.getString(R.string.dex_editor_plus),
                row.root.getContentDescription().toString());
        assertEquals("Row title uses the passed tint token",
                primary, row.title.getCurrentTextColor());

        // Force the selected-home state and re-run the drawer state update.
        TextView homeTitle = (TextView) getField(activity, "drawerDexHomeTitle");
        ImageView homeIcon = (ImageView) getField(activity, "drawerDexHomeIcon");
        ViewPager2 viewPager = (ViewPager2) getField(activity, "viewPager");
        assertNotNull("Home title present", homeTitle);
        assertNotNull("Home icon present", homeIcon);
        assertNotNull("ViewPager present", viewPager);
        instrumentation.runOnMainSync(() -> {
            viewPager.setVisibility(View.GONE);
            invokeUpdateDrawerHomeState();
        });
        instrumentation.waitForIdleSync();
        assertEquals("Selected home title uses colorPrimary token",
                primary, homeTitle.getCurrentTextColor());
        assertTrue("Selected home title is not the hard-coded sky blue",
                homeTitle.getCurrentTextColor() != SKY_BLUE);
        assertNotNull("Home icon tinted", homeIcon.getImageTintList());
        assertEquals("Selected home icon uses colorPrimary token",
                primary, homeIcon.getImageTintList().getDefaultColor());
    }

    private void invokeUpdateDrawerHomeState() {
        try {
            Method method = DexEditorActivity.class.getDeclaredMethod("updateDrawerHomeState");
            method.setAccessible(true);
            method.invoke(activity);
        } catch (Exception e) {
            throw new AssertionError("updateDrawerHomeState invocation failed", e);
        }
    }

    private static Object getField(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception e) {
            throw new AssertionError("Cannot read field " + name, e);
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
