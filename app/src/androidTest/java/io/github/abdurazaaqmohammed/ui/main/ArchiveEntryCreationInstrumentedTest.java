package io.github.abdurazaaqmohammed.ui.main;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.apksig.ApkVerifier;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Actual create UI -> add flow -> password/signing -> nested writeback fixtures. */
@SdkSuppress(minSdkVersion = 29)
public class ArchiveEntryCreationInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private SharedPreferences prefs;
    private Map<String, ?> previousPrefs;
    private File fixtures;

    @Before public void start() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package", context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        previousPrefs = new HashMap<>(prefs.getAll());
        prefs.edit().putString("working_mode", "non_root").putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).putBoolean("autosign", false).putBoolean("gen_backup", true).commit();
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        fixtures = new File(context.getCacheDir(), "archive-create-test-" + System.nanoTime());
        assertTrue(fixtures.mkdirs());
    }

    @After public void stop() {
        if (activity != null && !activity.isDestroyed()) instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        if (previousPrefs != null) restorePreferences();
        remove(fixtures);
    }

    @Test public void createInNestedZipOffersOuterUpdateAndSurvivesReopen() throws Exception {
        File inner = zip("inner.zip", "keep", "inner");
        File outer = zip("outer.zip", "keep", "outer");
        try (ZipFile zip = new ZipFile(outer)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("nested/inner.zip");
            zip.addFile(inner, parameters);
        }
        MainFilesArrayAdapter adapter = open(inner);
        instrumentation.runOnMainSync(() -> activity.noteArchiveParent(inner, outer, "nested/inner.zip"));
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> {
            File reopened = new File(fixtures, "reopened.zip");
            try (ZipFile zip = new ZipFile(outer)) { Files.write(reopened.toPath(), read(zip, "nested/inner.zip")); }
            try (ZipFile zip = new ZipFile(reopened)) { return zip.getFileHeader("created") != null; }
        });
        try (ZipFile zip = new ZipFile(outer)) { assertArrayEquals(bytes("outer"), read(zip, "keep")); }
        assertTrue(new File(inner.getPath() + ".bak").isFile());
    }

    @Test public void impliedDirectoryCollisionGetsSuffixAndKeepsChild() throws Exception {
        File archive = zip("collision.zip", "docs/a.txt", "keep");
        MainFilesArrayAdapter adapter = open(archive);
        create(adapter, "docs", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        await(() -> { try (ZipFile zip = new ZipFile(archive)) { return zip.getFileHeader("docs (1)") != null; } });
        try (ZipFile zip = new ZipFile(archive)) {
            assertNull(zip.getFileHeader("docs"));
            assertArrayEquals(bytes("keep"), read(zip, "docs/a.txt"));
        }
    }

    @Test public void encryptedCreatePromptsAndAddCancelPreservesBytesAndBackup() throws Exception {
        File archive = new File(fixtures, "encrypted.zip");
        try (ZipFile zip = new ZipFile(archive, "correct".toCharArray())) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("secret");
            parameters.setEncryptFiles(true);
            parameters.setEncryptionMethod(EncryptionMethod.AES);
            zip.addStream(new ByteArrayInputStream(bytes("secret")), parameters);
        }
        MainFilesArrayAdapter adapter = open(archive);
        ArchiveBrowseUtil.clearCachedPassword(archive);
        byte[] original = Files.readAllBytes(archive.toPath());
        create(adapter, "canceled", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button2);
        instrumentation.waitForIdleSync();
        assertArrayEquals(original, Files.readAllBytes(archive.toPath()));
        assertFalse(new File(archive.getPath() + ".bak").exists());
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        View prompt = dialog(context.getString(R.string.password));
        click(prompt, android.R.id.button2);
        instrumentation.waitForIdleSync();
        assertArrayEquals(original, Files.readAllBytes(archive.toPath()));
        assertFalse(new File(archive.getPath() + ".bak").exists());
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        prompt = dialog(context.getString(R.string.password));
        View passwordPrompt = prompt;
        instrumentation.runOnMainSync(() -> find(passwordPrompt, TextInputLayout.class).getEditText().setText("correct"));
        click(prompt, android.R.id.button1);
        await(() -> { try (ZipFile zip = new ZipFile(archive)) { return zip.getFileHeader("created") != null; } });
        try (ZipFile zip = new ZipFile(archive, "correct".toCharArray())) {
            assertTrue(zip.getFileHeader("created").isEncrypted());
            assertEquals(0, read(zip, "created").length);
            assertArrayEquals(bytes("secret"), read(zip, "secret"));
        }
        assertArrayEquals(original, Files.readAllBytes(new File(archive.getPath() + ".bak").toPath()));
    }

    @Test public void apkCreationUsesConfiguredAutosignAndProducesVerifiedApk() throws Exception {
        File apk = new File(fixtures, "fixture.apk");
        byte[] manifest = new aXMLEncoder().encodeString(
                "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"io.fixture.create\">"
                        + "<uses-sdk android:minSdkVersion=\"23\"/><application android:label=\"Fixture\"/></manifest>",
                context, null, StringPoolChunk.Encoding.UTF8);
        try (ZipFile zip = new ZipFile(apk)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("AndroidManifest.xml");
            zip.addStream(new ByteArrayInputStream(manifest), parameters);
        }
        prefs.edit().putBoolean("autosign", true).putBoolean("v1", true).putBoolean("v2", true)
                .putBoolean("v3", false).putBoolean("v4", false).remove("keyPath").commit();
        MainFilesArrayAdapter adapter = open(apk);
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        await(() -> { try (ZipFile zip = new ZipFile(apk)) { return zip.getFileHeader("created") != null; } });
        ApkVerifier.Result verified = new ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(23).build().verify();
        assertTrue("APK must verify: " + verified.getErrors(), verified.isVerified());
        assertTrue(new File(apk.getPath() + ".bak").isFile());
    }

    private MainFilesArrayAdapter open(File archive) throws Exception {
        CountDownLatch bound = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.loadZipFolderInPane(archive, "", true, false, bound::countDown));
        assertTrue("Archive pane bound", bound.await(30, TimeUnit.SECONDS));
        AtomicReference<MainFilesArrayAdapter> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> result.set((MainFilesArrayAdapter)
                ((RecyclerView) activity.findViewById(R.id.listViewPane1)).getAdapter()));
        return result.get();
    }

    private void create(MainFilesArrayAdapter adapter, String name, boolean directory) {
        instrumentation.runOnMainSync(() -> adapter.getFileOperations().createArchiveEntry(name, directory));
    }

    private View dialog(String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await(() -> {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    Context owner = root.getContext();
                    while (owner instanceof android.content.ContextWrapper wrapper && !(owner instanceof Activity)) {
                        owner = wrapper.getBaseContext();
                    }
                    View label = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (owner == activity && label instanceof TextView text && title.contentEquals(text.getText())) {
                        found.set(root);
                        break;
                    }
                }
            });
            return found.get() != null;
        });
        return found.get();
    }

    private void click(View root, int id) {
        instrumentation.runOnMainSync(() -> {
            View button = root.findViewById(id);
            assertNotNull(button);
            assertTrue(button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private File zip(String name, String entry, String value) throws Exception {
        File archive = new File(fixtures, name);
        try (ZipFile zip = new ZipFile(archive)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip(entry);
            zip.addStream(new ByteArrayInputStream(bytes(value)), parameters);
        }
        return archive;
    }

    private static byte[] bytes(String value) { return value.getBytes(StandardCharsets.UTF_8); }
    private static byte[] read(ZipFile zip, String name) throws Exception {
        try (java.io.InputStream input = zip.getInputStream(zip.getFileHeader(name))) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }
    private interface Condition { boolean ready() throws Exception; }
    private void await(Condition condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                if (condition.ready()) return;
            } catch (java.io.IOException transientWrite) {
                // The existing outer-update path may be between ZIP writes.
            }
            Thread.sleep(50);
        }
        fail("Timed out waiting for archive creation");
    }
    private static <T> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T match = find(group.getChildAt(i), type);
                if (match != null) return match;
            }
        }
        return null;
    }
    private void restorePreferences() {
        SharedPreferences.Editor edit = prefs.edit().clear();
        for (Map.Entry<String, ?> entry : previousPrefs.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean v) edit.putBoolean(entry.getKey(), v);
            else if (value instanceof Integer v) edit.putInt(entry.getKey(), v);
            else if (value instanceof Long v) edit.putLong(entry.getKey(), v);
            else if (value instanceof Float v) edit.putFloat(entry.getKey(), v);
            else if (value instanceof String v) edit.putString(entry.getKey(), v);
            else if (value instanceof Set) edit.putStringSet(entry.getKey(), (Set<String>) value);
        }
        edit.commit();
    }
    private static void remove(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }
}
