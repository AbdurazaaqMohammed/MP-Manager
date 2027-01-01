package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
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
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.files.OpenWithOrder;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.AesVersion;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity;

/** Actual create UI -> add flow -> password/signing -> nested writeback fixtures. */
@SdkSuppress(minSdkVersion = 29)
public class ArchiveEntryCreationInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private SharedPreferences prefs;
    private Map<String, ?> previousPrefs;
    private File fixtures;
    private char[] outerPassword;
    private final List<File> nestedStages = new ArrayList<>();

    @Before public void start() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package", context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        previousPrefs = new HashMap<>(prefs.getAll());
        prefs.edit().putString("working_mode", "non_root").putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).putBoolean("autosign", false).putBoolean("gen_backup", true).commit();
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        fixtures = new File(context.getCacheDir(), "archive-create-test-" + System.nanoTime());
        assertTrue(fixtures.mkdirs());
        outerPassword = ("outer-key-" + System.nanoTime()).toCharArray();
    }

    @After public void stop() {
        if (activity != null && !activity.isDestroyed()) instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        if (previousPrefs != null) restorePreferences();
        for (File stage : nestedStages) remove(stage);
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

    @Test public void createInAesEncryptedOuterPreservesEntrySettingsAndSiblingBytes() throws Exception {
        encryptedNestedCreate(EncryptionMethod.AES);
    }

    @Test public void createInZipCryptoOuterPreservesEntrySettingsAndSiblingBytes() throws Exception {
        encryptedNestedCreate(EncryptionMethod.ZIP_STANDARD);
    }

    private void encryptedNestedCreate(EncryptionMethod encryption) throws Exception {
        File source = zip("inner.zip", "keep", "inner");
        File outer = encryptedOuter(source, encryption, true);
        byte[] original = Files.readAllBytes(outer.toPath());
        byte[] sibling = rawPayload(outer, "keep");
        MainFilesArrayAdapter adapter = openNested(outer, true);
        File inner = adapter.getUpZipFile();
        try (ZipFile zip = new ZipFile(inner)) { assertFalse(zip.isEncrypted()); }
        assertArrayEquals(outerPassword, ArchiveBrowseUtil.getCachedPassword(outer));

        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> nestedHasEntry(outer, "created")
                && Arrays.equals(outerPassword, ArchiveBrowseUtil.getCachedPassword(outer)));

        assertOuterEntry(outer, encryption, true);
        assertArrayEquals(sibling, rawPayload(outer, "keep"));
        assertArrayEquals(original, Files.readAllBytes(new File(outer.getPath() + ".bak").toPath()));
        assertTrue(new File(inner.getPath() + ".bak").isFile());
        // The retained key must also open a later extraction of the modified outer.
        File reopened = new File(fixtures, "cached-reopen.zip");
        ArchiveBrowseUtil.extractEntry(outer, "nested/inner.zip", reopened);
        try (ZipFile zip = new ZipFile(reopened)) {
            assertNotNull(zip.getFileHeader("created"));
            assertArrayEquals(bytes("inner"), read(zip, "keep"));
        }
    }

    @Test public void plaintextNestedEntryStaysPlaintextInMixedEncryptedOuter() throws Exception {
        File outer = encryptedOuter(zip("inner.zip", "keep", "inner"), EncryptionMethod.AES, false);
        byte[] sibling = rawPayload(outer, "keep");
        MainFilesArrayAdapter adapter = openNested(outer, false);
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> nestedHasEntry(outer, "created"));
        assertOuterEntry(outer, EncryptionMethod.NONE, false);
        assertArrayEquals(sibling, rawPayload(outer, "keep"));
    }

    @Test public void siblingWithDifferentPasswordDoesNotChangeNestedEntryKey() throws Exception {
        File outer = encryptedOuter(zip("inner.zip", "keep", "inner"), EncryptionMethod.AES, true);
        char[] siblingPassword = "different sibling key".toCharArray();
        try (ZipFile zip = new ZipFile(outer, siblingPassword)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("other-key");
            parameters.setEncryptFiles(true);
            parameters.setEncryptionMethod(EncryptionMethod.AES);
            zip.addStream(new ByteArrayInputStream(bytes("x")), parameters);
        }
        byte[] sibling = rawPayload(outer, "other-key");
        MainFilesArrayAdapter adapter = openNested(outer, true);
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> nestedHasEntry(outer, "created"));
        assertOuterEntry(outer, EncryptionMethod.AES, true);
        assertArrayEquals(sibling, rawPayload(outer, "other-key"));
        try (ZipFile zip = new ZipFile(outer, siblingPassword)) { assertArrayEquals(bytes("x"), read(zip, "other-key")); }
    }

    @Test public void wrongOuterPasswordAndCancelLeaveOuterAndBackupUntouched() throws Exception {
        File outer = encryptedOuter(zip("inner.zip", "keep", "inner"), EncryptionMethod.AES, true);
        byte[] original = Files.readAllBytes(outer.toPath());
        MainFilesArrayAdapter adapter = openNested(outer, true);
        File inner = adapter.getUpZipFile();
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        View update = dialog(context.getString(R.string.add_to_outer_title));
        ArchiveBrowseUtil.putCachedPassword(outer, "wrong cached key".toCharArray());
        click(update, android.R.id.button1);
        View prompt = dialog(context.getString(R.string.password));
        assertArrayEquals(original, Files.readAllBytes(outer.toPath()));
        assertFalse(new File(outer.getPath() + ".bak").exists());
        click(prompt, android.R.id.button2);
        assertArrayEquals(original, Files.readAllBytes(outer.toPath()));
        assertFalse(new File(outer.getPath() + ".bak").exists());

        instrumentation.runOnMainSync(() -> activity.lifecycleOps.offerOuterUpdate(inner, true));
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        enterPassword(new String(outerPassword));
        await(() -> nestedHasEntry(outer, "created"));
        assertOuterEntry(outer, EncryptionMethod.AES, true);
        assertArrayEquals(original, Files.readAllBytes(new File(outer.getPath() + ".bak").toPath()));
    }

    @Test public void nativeResultWritebackAlsoPreservesEncryptedOuterEntry() throws Exception {
        String nativeEntry = "lib/arm64-v8a/libfixture.so";
        File source = zip("inner.zip", nativeEntry, "original native bytes");
        File outer = encryptedOuter(source, EncryptionMethod.AES, true);
        byte[] sibling = rawPayload(outer, "keep");
        MainFilesArrayAdapter adapter = openNested(outer, true);
        File inner = adapter.getUpZipFile();
        File patched = new File(fixtures, "libfixture.so");
        byte[] modified = bytes("patched native bytes");
        Files.write(patched.toPath(), modified);
        // SOEditorActivity returns this staged URI plus these two paths.
        instrumentation.runOnMainSync(() -> activity.handleModifiedFileResult(
                Uri.fromFile(patched), nativeEntry, inner.getAbsolutePath()));
        click(dialog(context.getString(R.string.file_modified)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> {
            File reopened = extractNested(outer);
            try (ZipFile zip = new ZipFile(reopened)) { return Arrays.equals(modified, read(zip, nativeEntry)); }
        });
        assertOuterEntry(outer, EncryptionMethod.AES, true);
        assertArrayEquals(sibling, rawPayload(outer, "keep"));
    }

    @Test public void createInNestedZipAutosignsOuterApk() throws Exception {
        File inner = zip("inner.zip", "keep", "inner");
        File outer = apk("outer.apk");
        try (ZipFile zip = new ZipFile(outer)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("nested/inner.zip");
            zip.addFile(inner, parameters);
        }
        prefs.edit().putBoolean("autosign", true).putBoolean("v1", true).putBoolean("v2", true)
                .putBoolean("v3", false).putBoolean("v4", false).remove("keyPath").commit();
        MainFilesArrayAdapter adapter = openNested(outer, false);
        create(adapter, "created", false);
        click(dialog(context.getString(R.string.add)), android.R.id.button1);
        click(dialog(context.getString(R.string.add_to_outer_title)), android.R.id.button1);
        await(() -> nestedHasEntry(outer, "created")
                && new ApkVerifier.Builder(outer).setMinCheckedPlatformVersion(23).build().verify().isVerified());
        ApkVerifier.Result verified = new ApkVerifier.Builder(outer).setMinCheckedPlatformVersion(23).build().verify();
        assertTrue("Outer APK must verify: " + verified.getErrors(), verified.isVerified());
        assertTrue(new File(outer.getPath() + ".bak").isFile());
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
        File apk = apk("fixture.apk");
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

    @Test public void filteringArchiveRestoresCanonicalHeaderPath() throws Exception {
        File archive = zip("path-header.zip", "inside/keep.txt", "value");
        open(archive, "inside/");
        String expectedPath = archive.getAbsolutePath() + "!inside";
        AtomicReference<String> headerPath = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> activity.paneStateOps.setCurrentPane(1));
        await(() -> {
            instrumentation.runOnMainSync(() -> headerPath.set(UIHelper.fullTextOf(
                    activity.findViewById(R.id.currentFolderPath))));
            return expectedPath.equals(headerPath.get());
        });

        instrumentation.runOnMainSync(() -> activity.paneStateOps.setCurrentFolder(
                "stale-header", Collections.emptyList()));
        await(() -> {
            instrumentation.runOnMainSync(() -> headerPath.set(UIHelper.fullTextOf(
                    activity.findViewById(R.id.currentFolderPath))));
            return "stale-header".equals(headerPath.get());
        });

        Field sortFilterField = MainActivity.class.getDeclaredField("sortFilter");
        sortFilterField.setAccessible(true);
        SortFilterController sortFilter = (SortFilterController) sortFilterField.get(activity);
        AtomicReference<TextInputLayout> filterBox = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> filterBox.set(sortFilter.filterBarBox()));
        instrumentation.runOnMainSync(() -> filterBox.get().getEditText().setText("keep"));

        await(() -> {
            AtomicReference<MainFilesArrayAdapter> adapter = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                headerPath.set(UIHelper.fullTextOf(activity.findViewById(R.id.currentFolderPath)));
                RecyclerView pane = activity.findViewById(R.id.listViewPane1);
                adapter.set((MainFilesArrayAdapter) pane.getAdapter());
            });
            return expectedPath.equals(headerPath.get()) && adapter.get() != null
                    && adapter.get().archiveMutable && adapter.get().getItemCount() == 2;
        });
    }

    private File apk(String name) throws Exception {
        File apk = new File(fixtures, name);
        byte[] manifest = new aXMLEncoder().encodeString(
                "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"io.fixture.create\">"
                        + "<uses-sdk android:minSdkVersion=\"23\"/><application android:label=\"Fixture\"/></manifest>",
                context, null, StringPoolChunk.Encoding.UTF8);
        try (ZipFile zip = new ZipFile(apk)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("AndroidManifest.xml");
            zip.addStream(new ByteArrayInputStream(manifest), parameters);
        }
        return apk;
    }

    private MainFilesArrayAdapter open(File archive) throws Exception {
        return open(archive, "");
    }

    private MainFilesArrayAdapter open(File archive, String path) throws Exception {
        CountDownLatch bound = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.loadZipFolderInPane(archive, path, true, false, bound::countDown));
        assertTrue("Archive pane bound", bound.await(30, TimeUnit.SECONDS));
        AtomicReference<MainFilesArrayAdapter> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> result.set((MainFilesArrayAdapter)
                ((RecyclerView) activity.findViewById(R.id.listViewPane1)).getAdapter()));
        return result.get();
    }

    private MainFilesArrayAdapter openNested(File outer, boolean passwordPrompt) throws Exception {
        prefs.edit().putString("openwith_builtin_zip", OpenWithOrder.BUILTIN_ARCHIVE).commit();
        MainFilesArrayAdapter outerAdapter = open(outer, "nested/");
        AtomicReference<MainFilesArrayAdapter> nested = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            for (Object item : outerAdapter.values) {
                if (item instanceof ZipEntryInfo entry && "inner.zip".equals(entry.getName())) {
                    outerAdapter.getFileOperations().handleZipEntryClick(entry);
                    return;
                }
            }
            fail("Nested archive entry missing");
        });
        if (passwordPrompt) enterPassword(new String(outerPassword));
        await(() -> {
            instrumentation.runOnMainSync(() -> {
                MainFilesArrayAdapter adapter = (MainFilesArrayAdapter)
                        ((RecyclerView) activity.findViewById(R.id.listViewPane1)).getAdapter();
                File archive = adapter.getUpZipFile();
                ArchiveParent parent = archive == null ? null : activity.archiveParentOf(archive.getPath());
                if (parent != null && outer.equals(parent.outerZip())) nested.set(adapter);
            });
            return nested.get() != null;
        });
        nestedStages.add(nested.get().getUpZipFile().getParentFile());
        return nested.get();
    }

    private void enterPassword(String password) throws Exception {
        View prompt = dialog(context.getString(R.string.password));
        instrumentation.runOnMainSync(() -> find(prompt, TextInputLayout.class).getEditText().setText(password));
        click(prompt, android.R.id.button1);
    }

    private File encryptedOuter(File inner, EncryptionMethod encryption, boolean encryptInner) throws Exception {
        File outer = new File(fixtures, "outer.zip");
        try (ZipFile zip = new ZipFile(outer, outerPassword)) {
            ZipParameters parameters = new ZipParameters();
            parameters.setFileNameInZip("keep");
            parameters.setEncryptFiles(true);
            parameters.setEncryptionMethod(encryption);
            parameters.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_128);
            parameters.setAesVersion(AesVersion.ONE);
            parameters.setCompressionMethod(CompressionMethod.STORE);
            zip.addStream(new ByteArrayInputStream(bytes("outer sibling")), parameters);
            parameters.setFileNameInZip("nested/inner.zip");
            parameters.setEncryptFiles(encryptInner);
            zip.addFile(inner, parameters);
        }
        return outer;
    }

    private void assertOuterEntry(File outer, EncryptionMethod encryption, boolean encrypted) throws Exception {
        try (ZipFile zip = new ZipFile(outer, outerPassword)) {
            FileHeader header = zip.getFileHeader("nested/inner.zip");
            assertEquals(encrypted, header.isEncrypted());
            assertEquals(encryption, header.getEncryptionMethod());
            if (encryption == EncryptionMethod.AES) {
                assertEquals(AesKeyStrength.KEY_STRENGTH_128, header.getAesExtraDataRecord().getAesKeyStrength());
                assertEquals(AesVersion.ONE, header.getAesExtraDataRecord().getAesVersion());
                assertEquals(CompressionMethod.STORE, header.getAesExtraDataRecord().getCompressionMethod());
            } else assertEquals(CompressionMethod.STORE, header.getCompressionMethod());
            assertArrayEquals(bytes("outer sibling"), read(zip, "keep"));
        }
    }

    private File extractNested(File outer) throws Exception {
        File reopened = new File(fixtures, "reopened.zip");
        try (ZipFile zip = new ZipFile(outer, outerPassword)) {
            Files.write(reopened.toPath(), read(zip, "nested/inner.zip"));
        }
        return reopened;
    }

    private boolean nestedHasEntry(File outer, String entry) throws Exception {
        try (ZipFile zip = new ZipFile(extractNested(outer))) { return zip.getFileHeader(entry) != null; }
    }

    /** Includes encryption salt/authentication bytes, so a sibling rewrite fails too. */
    private static byte[] rawPayload(File archive, String entry) throws Exception {
        try (ZipFile zip = new ZipFile(archive); RandomAccessFile input = new RandomAccessFile(archive, "r")) {
            FileHeader header = zip.getFileHeader(entry);
            input.seek(header.getOffsetLocalHeader() + 26);
            int nameLength = input.readUnsignedByte() | input.readUnsignedByte() << 8;
            int extraLength = input.readUnsignedByte() | input.readUnsignedByte() << 8;
            input.seek(header.getOffsetLocalHeader() + 30 + nameLength + extraLength);
            byte[] payload = new byte[Math.toIntExact(header.getCompressedSize())];
            input.readFully(payload);
            return payload;
        }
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
