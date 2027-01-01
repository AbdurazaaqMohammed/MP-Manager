package io.github.abdurazaaqmohammed.utils;

import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;

import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import android.widget.EditText;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;

import io.github.abdurazaaqmohammed.ui.dumper.PartitionDumperDialog;
import io.github.abdurazaaqmohammed.feature.dumper.PartitionItem;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentIO;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.google.android.material.color.MaterialColors;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Runs against real Android task routing and the shipped Sora AAR, not mocks. */
public class EditorRegressionTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<Activity> activities = new ArrayList<>();
    private final List<File> files = new ArrayList<>();
    private final AtomicReference<Activity> resumed = new AtomicReference<>();
    private final Object resumeLock = new Object();
    private MainActivity main;
    private Application application;
    private Map<String, ?> preferencesBefore;
    private final Application.ActivityLifecycleCallbacks callbacks = new Application.ActivityLifecycleCallbacks() {
        @Override public void onActivityResumed(Activity activity) { synchronized (resumeLock) { resumed.set(activity); resumeLock.notifyAll(); } }
        @Override public void onActivityCreated(Activity activity, Bundle state) {}
        @Override public void onActivityStarted(Activity activity) {}
        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
        @Override public void onActivityDestroyed(Activity activity) {}
    };

    @Before public void prepare() throws Exception {
        application = (Application) instrumentation.getTargetContext().getApplicationContext();
        assertTrue(application.getPackageName().endsWith(".editorregression"));
        preferencesBefore = new java.util.HashMap<>(PreferenceManager.getDefaultSharedPreferences(application).getAll());
        application.registerActivityLifecycleCallbacks(callbacks);
        // The existing rooted AVD may have an interactive su manager. UI tests
        // use local fixtures and must not block startup on its grant dialog.
        PreferenceManager.getDefaultSharedPreferences(application).edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + application.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow")) {
            InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops to finish */ }
        }
        main = (MainActivity) instrumentation.startActivitySync(new Intent(application, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(main);
    }

    @After public void cleanup() {
        instrumentation.runOnMainSync(() -> { for (int i = activities.size() - 1; i >= 0; i--) activities.get(i).finish(); });
        instrumentation.waitForIdleSync();
        application.unregisterActivityLifecycleCallbacks(callbacks);
        SharedPreferences.Editor preferences = PreferenceManager.getDefaultSharedPreferences(application).edit().clear();
        for (var entry : preferencesBefore.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof Boolean item) preferences.putBoolean(key, item);
            else if (value instanceof String item) preferences.putString(key, item);
            else if (value instanceof Integer item) preferences.putInt(key, item);
            else if (value instanceof Long item) preferences.putLong(key, item);
            else if (value instanceof Float item) preferences.putFloat(key, item);
            else if (value instanceof java.util.Set<?> item) preferences.putStringSet(key, (java.util.Set<String>) item);
        }
        preferences.commit();
        for (File file : files) file.delete();
    }

    private File file(String extension, byte[] content) throws Exception {
        File file = File.createTempFile("editor-regression-", extension, application.getFilesDir());
        try (FileOutputStream output = new FileOutputStream(file)) { output.write(content); }
        files.add(file);
        return file;
    }

    private Activity open(Class<? extends Activity> type, File file) {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(type.getName(), null, false);
        instrumentation.runOnMainSync(() -> {
            Intent intent = new Intent(main, type).putExtra("path", file.getPath());
            if (type == DexEditorActivity.class) intent.putStringArrayListExtra("SelectedDexFiles", new ArrayList<>(List.of(file.getPath())));
            main.startActivity(intent);
        });
        Activity activity = instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull(activity);
        activities.add(activity);
        return activity;
    }

    private void awaitResume(Activity activity) throws Exception {
        long deadline = System.currentTimeMillis() + 15000;
        synchronized (resumeLock) {
            while (resumed.get() != activity && System.currentTimeMillis() < deadline) resumeLock.wait(1000);
        }
        assertSame("Restored the exact activity instance", activity, resumed.get());
    }

    private void minimize(Activity activity) throws Exception {
        instrumentation.runOnMainSync(() -> MinimizedEditors.minimize(activity, "regression"));
        awaitResume(main);
    }

    private <T extends Activity> T restore(T activity) throws Exception {
        MinimizedEditors.Item item = null;
        for (MinimizedEditors.Item candidate : MinimizedEditors.getItems())
            if (candidate.ref.get() == activity) item = candidate;
        assertNotNull(item);
        MinimizedEditors.Item selected = item;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(activity.getClass().getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> MinimizedEditors.restore(main, selected));
            if (!selected.singleTaskMode) {
                awaitResume(activity);
                return activity;
            }
            Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 15000);
            assertNotNull("Parked editor reopened", restored);
            assertEquals("Restored the same document", activity.getIntent().getStringExtra("path"),
                    restored.getIntent().getStringExtra("path"));
            activities.add(restored);
            awaitResume(restored);
            return (T) restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private void nibble(Activity activity, int digit) throws Exception {
        Method method = HexEditorActivity.class.getDeclaredMethod("inputNibble", int.class);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> { try { method.invoke(activity, digit); } catch (Exception e) { throw new AssertionError(e); } });
    }

    @Test public void twoHexEditorsRestoreTheirOwnEditsInEitherOrder() throws Exception {
        Activity a = open(HexEditorActivity.class, file(".bin", new byte[]{0x12, 0x34}));
        nibble(a, 10);
        minimize(a);
        Activity b = open(HexEditorActivity.class, file(".bin", new byte[]{0x56, 0x78}));
        nibble(b, 11);
        minimize(b);
        assertNotEquals(a.getIntent().getStringExtra("path"), b.getIntent().getStringExtra("path"));
        a = restore(a);
        assertEquals(0xA2, ((Map<?, ?>) field(a, "mods")).get(0L));
        minimize(a);
        b = restore(b);
        assertEquals(0xB6, ((Map<?, ?>) field(b, "mods")).get(0L));
        minimize(b);
        a = restore(a);
        assertEquals(0xA2, ((Map<?, ?>) field(a, "mods")).get(0L));
    }

    private UnifiedEditorFragment loaded(TextEditorActivity activity, String expected) throws Exception {
        UnifiedEditorFragment fragment = (UnifiedEditorFragment) field(activity, "editorFragment");
        long deadline = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < deadline) {
            AtomicReference<String> text = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> text.set(fragment.getCode()));
            if (expected.equals(text.get())) return fragment;
            Thread.sleep(20);
        }
        fail("Text did not finish loading");
        return fragment;
    }

    @Test public void textEditorsKeepDistinctDocumentsAndUnsavedEdits() throws Exception {
        TextEditorActivity a = (TextEditorActivity) open(TextEditorActivity.class, file(".txt", "first\r\nline".getBytes(StandardCharsets.UTF_8)));
        UnifiedEditorFragment first = loaded(a, "first\r\nline");
        instrumentation.runOnMainSync(() -> first.getEditor().getText().insert(0, 0, "A:"));
        minimize(a);
        TextEditorActivity b = (TextEditorActivity) open(TextEditorActivity.class, file(".txt", "second\rthird\n".getBytes(StandardCharsets.UTF_8)));
        UnifiedEditorFragment second = loaded(b, "second\rthird\n");
        instrumentation.runOnMainSync(() -> second.getEditor().getText().insert(0, 0, "B:"));
        minimize(b);
        a = restore(a);
        assertTrue(loaded(a, "A:first\r\nline").canUndoFromBusiness());
        minimize(a);
        b = restore(b);
        assertTrue(loaded(b, "B:second\rthird\n").canUndoFromBusiness());
    }

    private File writeText(File dir, String name, String content) throws Exception {
        File file = new File(dir, name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        files.add(file);
        return file;
    }

    @Test public void openingTextFileAutoAddsSiblingTextFilesToTabList() throws Exception {
        File dir = new File(application.getFilesDir(), "sibling-tabs-" + System.nanoTime());
        assertTrue(dir.mkdirs());
        File a = writeText(dir, "a.md", "alpha");
        writeText(dir, "b.txt", "bravo");
        writeText(dir, "c.ini", "charlie");
        writeText(dir, "d.json", "delta");
        File image = new File(dir, "image.png");
        Files.write(image.toPath(), new byte[]{1, 2, 3});
        files.add(image);
        File dirNamedTxt = new File(dir, "notes.txt");
        assertTrue(dirNamedTxt.mkdirs());
        files.add(dirNamedTxt);
        files.add(dir);

        TextEditorActivity activity = (TextEditorActivity) open(TextEditorActivity.class, a);
        loaded(activity, "alpha");

        // The opened file is followed by the folder's other text files in
        // natural order; non-text files and .txt directories are excluded.
        List<String> titles = null;
        long deadline = System.currentTimeMillis() + 20000;
        while (titles == null && System.currentTimeMillis() < deadline) {
            AtomicReference<List<String>> ref = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                try {
                    List<String> found = new ArrayList<>();
                    for (Object tab : (List<?>) field(activity, "tabs")) {
                        found.add(String.valueOf(field(tab, "title")));
                    }
                    ref.set(found);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
            if (ref.get() != null && ref.get().size() == 4) titles = ref.get();
            else Thread.sleep(50);
        }
        assertEquals(Arrays.asList("a.md", "b.txt", "c.ini", "d.json"), titles);

        // A sibling tab loads lazily when selected.
        instrumentation.runOnMainSync(() -> {
            try {
                Method select = TextEditorActivity.class.getDeclaredMethod("selectTab", int.class);
                select.setAccessible(true);
                select.invoke(activity, 1);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        loaded(activity, "bravo");
    }

    @Test @androidx.test.filters.SdkSuppress(minSdkVersion = 29) public void plainXmlExportFromArchiveWritesEditorSnapshotAndKeepsBinarySource() throws Exception {
        String xml = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"test.export\">"
                + "<uses-permission android:name=\"android.permission.INTERNET\"/>"
                + "<application android:label=\"Export\"/></manifest>";
        byte[] binary = new aXMLEncoder().encodeString(xml, application, null, StringPoolChunk.Encoding.UNICODE);
        File apk = file(".apk", new byte[0]);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            zip.write(binary);
            zip.closeEntry();
        }
        File staged = file(".xml", new byte[0]);
        try (ZipFile zip = new ZipFile(apk);
             InputStream input = zip.getInputStream(zip.getEntry("AndroidManifest.xml"));
             FileOutputStream output = new FileOutputStream(staged)) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        String decoded;
        try (InputStream input = Files.newInputStream(staged.toPath())) {
            decoded = new aXMLDecoder(input, null).decodeAsString();
        }
        TextEditorActivity activity = (TextEditorActivity) open(TextEditorActivity.class, staged);
        decoded = io.github.abdurazaaqmohammed.re.apk.ManifestPermissionCommenter.annotate(application, decoded, staged.getName());
        UnifiedEditorFragment fragment = loaded(activity, decoded);
        Object tab = ((List<?>) field(activity, "tabs")).get((int) field(activity, "currentIndex"));
        for (String name : new String[]{"zipFilePath", "zipEntryPath"}) {
            Field value = tab.getClass().getDeclaredField(name);
            value.setAccessible(true);
            value.set(tab, name.equals("zipFilePath") ? apk.getPath() : "AndroidManifest.xml");
        }
        String snapshot = decoded + "\n<!-- exported: café 中文 -->\n";
        instrumentation.runOnMainSync(() -> assertTrue(fragment.replaceTextUndoable(snapshot)));
        assertTrue(activity.isAxmlMode());

        File destination = new File(application.getExternalCacheDir(), "xml-export-" + UUID.randomUUID());
        assertTrue(destination.mkdirs());
        File exported = new File(destination, staged.getName());
        files.add(exported);
        files.add(destination);
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(application);
        String previousPath = preferences.getString("custom_picker_last_path_text_editor_save_copy", null);
        preferences.edit().putString("custom_picker_last_path_text_editor_save_copy", destination.getPath()).commit();
        try {
            // Cancellation must preserve both the source format and its bytes.
            instrumentation.runOnMainSync(activity::onToggleAxmlMode);
            instrumentation.runOnMainSync(() -> dialogRootWith(R.id.file_picker_path)
                    .findViewById(android.R.id.button2).performClick());
            assertTrue(activity.isAxmlMode());
            assertArrayEquals(binary, Files.readAllBytes(staged.toPath()));
            assertFalse(exported.exists());

            instrumentation.runOnMainSync(activity::onToggleAxmlMode);
            // Destination selection must not change the captured export buffer.
            instrumentation.runOnMainSync(() -> fragment.getEditor().getText().insert(0, 0, "<!-- later -->\n"));
            instrumentation.runOnMainSync(() -> dialogRootWith(R.id.file_picker_path)
                    .findViewById(android.R.id.button1).performClick());
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (findText(root, staged.getName()) instanceof EditText) {
                        root.findViewById(android.R.id.button1).performClick();
                        return;
                    }
                }
                throw new AssertionError("Export filename dialog was not shown");
            });
            long deadline = System.currentTimeMillis() + 15000;
            while (System.currentTimeMillis() < deadline) {
                if (exported.isFile() && snapshot.equals(Files.readString(exported.toPath(), StandardCharsets.UTF_8))) break;
                Thread.sleep(20);
            }
            assertEquals(snapshot, Files.readString(exported.toPath(), StandardCharsets.UTF_8));
            assertTrue(snapshot.contains("android.permission.INTERNET"));
            assertTrue(activity.isAxmlMode());
            assertTrue((boolean) field(tab, "modified"));
            assertFalse((boolean) field(tab, "pendingArchiveUpdate"));
            assertArrayEquals(binary, Files.readAllBytes(staged.toPath()));
            assertNull(field(tab, "exportedCopyPath"));
            try (ZipFile zip = new ZipFile(apk); InputStream input = zip.getInputStream(zip.getEntry("AndroidManifest.xml"))) {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                io.github.abdurazaaqmohammed.util.io.FileUtils.copyFile(input, bytes);
                assertArrayEquals(binary, bytes.toByteArray());
            }
        } finally {
            if (previousPath == null) preferences.edit().remove("custom_picker_last_path_text_editor_save_copy").commit();
            else preferences.edit().putString("custom_picker_last_path_text_editor_save_copy", previousPath).commit();
        }
    }

    private View dialogRootWith(int viewId) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root.findViewById(viewId) != null) return root;
        }
        throw new AssertionError("Dialog not shown: " + viewId);
    }

    @Test public void lineNumbersFollowEditorPreferencesOnFileOpen() throws Exception {
        UiStorePort.Store editorPrefs = io.github.abdurazaaqmohammed.app.ServiceLocator.get().uiStore()
                .open("editor_prefs");
        boolean hadLegacy = editorPrefs.contains("show_line_numbers");
        boolean legacy = editorPrefs.getBoolean("show_line_numbers", true);
        boolean hadCurrent = editorPrefs.contains("pref_show_line_numbers");
        boolean current = editorPrefs.getBoolean("pref_show_line_numbers", true);
        editorPrefs.edit().remove("show_line_numbers").remove("pref_show_line_numbers").commit();
        try {
            assertTrue("Line numbers are on by default", UnifiedEditorFragment.resolveShowLineNumbers(editorPrefs));
            editorPrefs.edit().putBoolean("show_line_numbers", false).commit();
            assertFalse("Legacy DEX-editor key is still honored when explicitly present",
                    UnifiedEditorFragment.resolveShowLineNumbers(editorPrefs));
            // The regression: with line numbers disabled in editor preferences
            // (pref_show_line_numbers=false, no legacy key), opening a file
            // re-enabled the gutter through the legacy key's default.
            editorPrefs.edit().putBoolean("show_line_numbers", true)
                    .putBoolean("pref_show_line_numbers", false).commit();
            assertFalse("The current preference takes precedence over a stale legacy value",
                    UnifiedEditorFragment.resolveShowLineNumbers(editorPrefs));
            editorPrefs.edit().remove("show_line_numbers").commit();
            assertFalse(UnifiedEditorFragment.resolveShowLineNumbers(editorPrefs));
            TextEditorActivity activity = (TextEditorActivity) open(TextEditorActivity.class,
                    file(".txt", "numbers".getBytes(StandardCharsets.UTF_8)));
            UnifiedEditorFragment fragment = loaded(activity, "numbers");
            AtomicReference<Boolean> enabled = new AtomicReference<>(true);
            instrumentation.runOnMainSync(() -> enabled.set(fragment.getEditor().isLineNumberEnabled()));
            assertFalse("Disabled line numbers must stay disabled after a file is opened", enabled.get());
        } finally {
            UiStorePort.Store.Editor restore = editorPrefs.edit()
                    .remove("show_line_numbers").remove("pref_show_line_numbers");
            if (hadLegacy) restore.putBoolean("show_line_numbers", legacy);
            if (hadCurrent) restore.putBoolean("pref_show_line_numbers", current);
            restore.commit();
        }
    }

    @Test public void soraStreamingRoundTripPreservesChunkBoundaryCrLfAndSnapshots() throws Exception {
        char[] characters = new char[16383];
        Arrays.fill(characters, 'x');
        String input = new String(characters) + "\r\n" + "y\r" + "z\nend";
        Content content = ContentIO.createFrom(new StringReader(input));
        assertEquals(input, content.toString());
        Content snapshot = content.copyTextShallow();
        content.insert(0, 0, "changed");
        assertEquals(input, snapshot.toString());
        StringWriter writer = new StringWriter();
        ContentIO.writeTo(snapshot, writer, false);
        assertEquals(input, writer.toString());
    }

    @Test public void largeHexOpensReadOnlyAndReplaceCannotBypassIt() throws Exception {
        File file = file(".bin", new byte[]{0x12});
        try (RandomAccessFile output = new RandomAccessFile(file, "rw")) { output.setLength(40L * 1024 * 1024); }
        Activity activity = open(HexEditorActivity.class, file);
        assertEquals(true, field(activity, "readOnly"));
        nibble(activity, 15);
        assertTrue(((Map<?, ?>) field(activity, "mods")).isEmpty());
        assertEquals(View.GONE, activity.findViewById(R.id.hexKeypad).getVisibility());
    }

    private Object call(Activity activity, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = HexEditorActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        AtomicReference<Object> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try { result.set(method.invoke(activity, args)); } catch (Exception error) { throw new AssertionError(error); }
        });
        return result.get();
    }

    @Test public void structuralHexEditsSliceMemoryChunksAndUndoCorrectly() throws Exception {
        Activity activity = open(HexEditorActivity.class, file(".bin", new byte[]{0, 1, 2, 3, 4, 5}));
        Class<?>[] replaceTypes = {long.class, long.class, byte[].class};
        call(activity, "replaceBytesAt", replaceTypes, 1L, 2L, new byte[]{10, 11, 12, 13});
        assertArrayEquals(new byte[]{0, 10, 11, 12, 13, 3, 4, 5}, (byte[]) call(activity, "readRange", new Class<?>[]{long.class, long.class}, 0L, 8L));
        call(activity, "replaceBytesAt", replaceTypes, 3L, 1L, new byte[]{99, 100});
        assertArrayEquals(new byte[]{0, 10, 11, 99, 100, 13, 3, 4, 5}, (byte[]) call(activity, "readRange", new Class<?>[]{long.class, long.class}, 0L, 9L));
        call(activity, "undo", new Class<?>[0]);
        assertArrayEquals(new byte[]{0, 10, 11, 12, 13, 3, 4, 5}, (byte[]) call(activity, "readRange", new Class<?>[]{long.class, long.class}, 0L, 8L));
        call(activity, "undo", new Class<?>[0]);
        assertArrayEquals(new byte[]{0, 1, 2, 3, 4, 5}, (byte[]) call(activity, "readRange", new Class<?>[]{long.class, long.class}, 0L, 6L));
    }

    @Test public void dexEditorsHaveIndependentTreesAndTabsAndRestoreByTask() throws Exception {
        File first = file(".dex", new byte[0]);
        File second = file(".dex", new byte[0]);
        for (File file : new File[]{first, second}) {
            FileDataStore store = new FileDataStore(file);
            try { new DexPool(Opcodes.getDefault()).writeTo(store); } finally { store.close(); }
        }
        DexEditorActivity a = (DexEditorActivity) open(DexEditorActivity.class, first);
        awaitTree(a);
        a.isChanged = true;
        minimize(a);
        DexEditorActivity b = (DexEditorActivity) open(DexEditorActivity.class, second);
        awaitTree(b);
        assertNotSame(a.classTree, b.classTree);
        assertNotSame(a.tabs, b.tabs);
        assertFalse(b.isChanged);
        minimize(b);
        a = restore(a);
        assertTrue(a.isChanged);
        minimize(a);
        b = restore(b);
        assertFalse(b.isChanged);
    }

    private void awaitTree(DexEditorActivity activity) throws Exception {
        long deadline = System.currentTimeMillis() + 20000;
        while (activity.classTree == null && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertNotNull(activity.classTree);
        instrumentation.waitForIdleSync();
    }

    private TextView findText(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test @androidx.test.filters.SdkSuppress(minSdkVersion = 29) public void largeTextWarningHasWorkingOpenAnywayAndLoadsReadOnlyWithoutCopy() throws Exception {
        File file = file(".txt", new byte[0]);
        byte[] line = new byte[256];
        Arrays.fill(line, (byte) 'x');
        line[255] = '\n';
        try (FileOutputStream output = new FileOutputStream(file)) {
            for (int i = 0; i < 49152; i++) output.write(line); // 12 MiB
        }
        TextEditorActivity activity = (TextEditorActivity) open(TextEditorActivity.class, file);
        String label = activity.getString(R.string.editor_open_text_anyway);
        AtomicReference<TextView> button = new AtomicReference<>();
        long deadline = System.currentTimeMillis() + 20000;
        while (button.get() == null && System.currentTimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    TextView found = findText(root, label);
                    if (found != null) button.set(found);
                }
            });
            if (button.get() == null) Thread.sleep(20);
        }
        assertNotNull("Open anyway button is shown", button.get());
        long started = System.currentTimeMillis();
        instrumentation.runOnMainSync(() -> button.get().performClick());
        UnifiedEditorFragment fragment = (UnifiedEditorFragment) field(activity, "editorFragment");
        AtomicReference<Integer> length = new AtomicReference<>(0);
        deadline = System.currentTimeMillis() + 60000;
        while (length.get() != file.length() && System.currentTimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> length.set(fragment.getEditor().getText().length()));
            Thread.sleep(20);
        }
        assertEquals(file.length(), length.get().longValue());
        assertFalse(fragment.getEditor().isEditable());
        assertFalse(fragment.getEditor().isWordwrap());
        assertTrue(fragment.getEditor().getProps().disableTextExtracting);
        Object tab = ((List<?>) field(activity, "tabs")).get(0);
        assertSame("No second full document copy", field(tab, "document"), fragment.getEditor().getText());
        System.out.println("12 MiB text loaded in " + (System.currentTimeMillis() - started) + " ms; Java heap="
                + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024) + " MiB");
    }

    @Test public void editorTasksPreserveActivityResultRegistryCallbacks() throws Exception {
        File file = file(".txt", "result".getBytes(StandardCharsets.UTF_8));
        AtomicReference<ActivityResult> result = new AtomicReference<>();
        AtomicReference<ActivityResultLauncher<Intent>> launcher = new AtomicReference<>();
        CountDownLatch delivered = new CountDownLatch(1);
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(TextEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> {
            launcher.set(main.getActivityResultRegistry().register("editor-regression-result",
                    new ActivityResultContracts.StartActivityForResult(), value -> {
                        result.set(value);
                        delivered.countDown();
                    }));
            launcher.get().launch(new Intent(main, TextEditorActivity.class).putExtra("path", file.getPath()));
        });
        TextEditorActivity editor = (TextEditorActivity) instrumentation.waitForMonitorWithTimeout(monitor, 15000);
        instrumentation.removeMonitor(monitor);
        assertNotNull(editor);
        activities.add(editor);
        loaded(editor, "result");
        instrumentation.runOnMainSync(() -> {
            editor.setEditorResult(Activity.RESULT_OK, new Intent().putExtra("sentinel", "correct-editor"));
            editor.finish();
        });
        assertTrue(delivered.await(15, TimeUnit.SECONDS));
        assertEquals(Activity.RESULT_OK, result.get().getResultCode());
        assertEquals("correct-editor", result.get().getData().getStringExtra("sentinel"));
        instrumentation.runOnMainSync(() -> launcher.get().unregister());
    }

    @Test @androidx.test.filters.SdkSuppress(minSdkVersion = 29) public void partitionBrowserUsesLightThemeAndArabicResources() throws Exception {
        Resources resources = main.getResources();
        Configuration original = new Configuration(resources.getConfiguration());
        Resources.Theme originalTheme = resources.newTheme();
        originalTheme.setTo(main.getTheme());
        Method browse = PartitionDumperDialog.class.getDeclaredMethod(
                "browse", AppCompatActivity.class, List.class, String.class);
        browse.setAccessible(true);
        var items = List.of(
                new PartitionItem("boot_a", "boot", "", "/dev/block/by-name/boot_a", "sda1", 64L * 1024 * 1024,
                        PartitionItem.Slot.A, true, false, "boot_a.img", PartitionItem.Group.COMMON),
                new PartitionItem("boot_b", "boot", "", "/dev/block/by-name/boot_b", "sda2", 64L * 1024 * 1024,
                        PartitionItem.Slot.B, false, false, "boot_b.img", PartitionItem.Group.COMMON));
        File screenshotDirectory = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "mp-editor-regression-" + UUID.randomUUID());
        screenshotDirectory.mkdirs();
        System.out.println("Partition screenshots: " + screenshotDirectory.getAbsolutePath());
        try {
            for (String language : new String[]{"en", "ar"}) {
                Configuration config = new Configuration(original);
                config.setLocale(Locale.forLanguageTag(language));
                instrumentation.runOnMainSync(() -> {
                    resources.updateConfiguration(config, resources.getDisplayMetrics());
                    main.getTheme().applyStyle(com.google.android.material.R.style.Theme_Material3_Light_NoActionBar, true);
                    try { browse.invoke(null, main, items, "a"); } catch (Exception error) { throw new AssertionError(error); }
                });
                instrumentation.waitForIdleSync();
                Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
                if (screenshot != null) {
                    try (FileOutputStream output = new FileOutputStream(new File(screenshotDirectory, "partition-" + language + ".png"))) {
                        screenshot.compress(Bitmap.CompressFormat.PNG, 100, output);
                    }
                    screenshot.recycle();
                }
                instrumentation.runOnMainSync(() -> {
                    boolean titleFound = false;
                    for (View root : WindowInspector.getGlobalWindowViews()) {
                        if (findText(root, main.getString(R.string.partition_dumper_title)) != null) {
                            titleFound = true;
                            TextView title = findText(root, "boot");
                            assertNotNull(title);
                            assertEquals(MaterialColors.getColor(main,
                                    com.google.android.material.R.attr.colorOnSurface, 0), title.getCurrentTextColor());
                            TextView button = findText(root, main.getString(android.R.string.ok));
                            assertNotNull(button);
                            button.performClick();
                        }
                    }
                    assertTrue("Translated title is visible", titleFound);
                });
            }
        } finally {
            instrumentation.runOnMainSync(() -> {
                resources.updateConfiguration(original, resources.getDisplayMetrics());
                main.getTheme().setTo(originalTheme);
            });
        }
    }
}
