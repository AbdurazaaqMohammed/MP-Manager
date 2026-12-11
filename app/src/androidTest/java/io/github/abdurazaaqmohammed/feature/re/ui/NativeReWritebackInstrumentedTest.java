package io.github.abdurazaaqmohammed.feature.re.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.inspector.WindowInspector;

import androidx.test.filters.SdkSuppress;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.arm64.Arm64DisassemblerActivity;
import io.github.abdurazaaqmohammed.feature.files.FileOpener;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.EditorSaveState;
import io.github.abdurazaaqmohammed.ui.editor.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import static io.github.abdurazaaqmohammed.feature.re.ui.NativeReTestSupport.*;
import static org.junit.Assert.*;

/** Real saves for SAF and staged archive bytes; privileged destinations are metadata-only here. */
public class NativeReWritebackInstrumentedTest {
    private final Context context = INSTRUMENTATION.getTargetContext();
    private final List<Activity> activities = new ArrayList<>();
    private File dir;
    private File externalDir;
    private File providerStage;
    private MainActivity main;
    private NativeReActivity inspector;

    @After public void cleanup() {
        INSTRUMENTATION.runOnMainSync(() -> {
            for (int i = activities.size() - 1; i >= 0; i--) {
                Activity activity = activities.get(i);
                if (!activity.isDestroyed() && !activity.isFinishing()) {
                    if (activity instanceof NativeReActivity) activity.setResult(Activity.RESULT_CANCELED);
                    activity.finish();
                }
            }
        });
        INSTRUMENTATION.waitForIdleSync();
        if (providerStage != null) providerStage.delete();
        delete(externalDir);
        delete(dir);
    }

    @Test public void safBothSavesWriteOriginalWhenRecreatedBeforeCompletion() throws Exception {
        dir = workspace();
        File externalCache = context.getExternalCacheDir();
        assertNotNull("External cache is needed by the app's document provider", externalCache);
        externalDir = File.createTempFile("native-re-saf-", "", externalCache);
        assertTrue(externalDir.delete());
        assertTrue(externalDir.mkdir());
        File original = elf(externalDir, "provider-library.so", 0x1000);
        SafFs.init(context);
        String safPath = "saf:" + context.getPackageName() + ".documents/-/"
                + Uri.encode(original.getAbsolutePath());
        SafFile safFile = SafFs.statWrap(safPath);
        assertTrue("Provider returned file metadata", safFile.isFile());
        FileOpener opener = opener();
        inspector = launchInspector(() -> opener.openWithForFile(safFile, safFile.getName()));
        awaitLoaded();
        providerStage = (File) field(inspector, "workFile");
        assertNotEquals(original.getAbsolutePath(), providerStage.getAbsolutePath());
        assertArrayEquals(Files.readAllBytes(original.toPath()), Files.readAllBytes(providerStage.toPath()));
        assertEquals(safPath, inspector.getIntent().getStringExtra(NativeReActivity.EXTRA_ORIGINAL_PATH));
        assertNotNull("Default route must request an editor result", inspector.getCallingActivity());
        assertEquals(MainActivity.class.getName(), inspector.getCallingActivity().getClassName());
        recreateInspector();

        HexEditorActivity hex = (HexEditorActivity) launchChild(HexEditorActivity.class,
                () -> invoke(inspector, "openHexAt", new Class<?>[]{long.class}, 0x1000L));
        assertEquals(safPath, hex.getIntent().getStringExtra("rootOriginalPath"));
        HexEditorActivity savingHex = hex;
        CountDownLatch hexSaved = new CountDownLatch(1);
        hex = saveAcrossRecreation(hex, () -> {
            byteMods(savingHex).put(0xc0L, 0x5a);
            invoke(savingHex, "saveChangesRoot", new Class<?>[]{Runnable.class}, (Runnable) hexSaved::countDown);
        }, hexSaved);
        assertEquals(0x5a, Files.readAllBytes(original.toPath())[0xc0]);
        assertArrayEquals(Files.readAllBytes(providerStage.toPath()), Files.readAllBytes(original.toPath()));
        hex = recreate(hex);
        activities.add(hex);
        INSTRUMENTATION.runOnMainSync(hex::finish);
        awaitEditResult();
        recreateInspector();
        INSTRUMENTATION.runOnMainSync(() -> {
            assertEquals(safPath, field(inspector, "originalPath"));
            assertEquals(providerStage.getAbsolutePath(), editResult().getData().getPath());
        });
        Arm64DisassemblerActivity disassembler = openDisassembler();
        assertEquals(safPath, disassembler.getIntent().getStringExtra(
                Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH));
        Arm64DisassemblerActivity savingArm64 = disassembler;
        CountDownLatch arm64Saved = new CountDownLatch(1);
        disassembler = saveAcrossRecreation(disassembler, () -> {
            patches(savingArm64).put(0x80L, returnPatch());
            invoke(savingArm64, "saveAllPatches", new Class<?>[]{Runnable.class},
                    (Runnable) arm64Saved::countDown);
        }, arm64Saved);
        assertArrayEquals("Disassembler patch reached the provider document",
                Files.readAllBytes(providerStage.toPath()), Files.readAllBytes(original.toPath()));
        disassembler = recreate(disassembler);
        activities.add(disassembler);
        Intent prior = editResult();
        INSTRUMENTATION.runOnMainSync(disassembler::finish);
        awaitMain("Inspector received the SAF patch result", () -> editResult() != prior);
        assertEquals(providerStage.getAbsolutePath(), editResult().getData().getPath());
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void hexStructuralSaveFirstRelaysArchiveResultWhenRecreatedBeforeCompletion() throws Exception {
        delayedArchiveSaveRelaysToMain(false);
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void arm64SaveFirstRelaysArchiveResultWhenRecreatedBeforeCompletion() throws Exception {
        delayedArchiveSaveRelaysToMain(true);
    }

    private void delayedArchiveSaveRelaysToMain(boolean arm64) throws Exception {
        dir = workspace();
        File staged = elf(dir, "libsample.so", 0x1000);
        File archive = new File(dir, "sample.zip");
        String entry = "lib/arm64-v8a/libsample.so";
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(Files.readAllBytes(staged.toPath()));
            out.closeEntry();
        }
        byte[] before = Files.readAllBytes(archive.toPath());
        FileOpener opener = opener();
        inspector = launchInspector(() -> invoke(opener, "runBuiltinTool",
                new Class<?>[]{String.class, File.class, String.class, File.class, String.class, File.class},
                field(opener, "BUILTIN_NATIVE_RE"), staged, staged.getName(), archive, entry, staged));
        awaitLoaded();
        CountDownLatch saved = new CountDownLatch(1);
        Activity replacement;
        if (arm64) {
            Arm64DisassemblerActivity editor = openDisassembler();
            replacement = saveAcrossRecreation(editor, () -> {
                patches(editor).put(0x80L, returnPatch());
                invoke(editor, "saveAllPatches", new Class<?>[]{Runnable.class, boolean.class},
                        (Runnable) saved::countDown, true);
            }, saved);
            byte[] changed = Files.readAllBytes(staged.toPath());
            for (int i = 0; i < returnPatch().length; i++) assertEquals(returnPatch()[i], changed[0x80 + i]);
        } else {
            HexEditorActivity editor = (HexEditorActivity) launchChild(HexEditorActivity.class,
                    () -> invoke(inspector, "openHexAt", new Class<?>[]{long.class}, 0x1000L));
            replacement = saveAcrossRecreation(editor, () -> {
                // Append bytes so the save must own a source handle after onDestroy
                // closes the old Activity's RAF, then replace the staged inode.
                invoke(editor, "replaceBytesAt", new Class<?>[]{long.class, long.class, byte[].class},
                        staged.length(), 0L, new byte[]{0x5a, 0x6b});
                invoke(editor, "saveChangesRoot", new Class<?>[]{Runnable.class, boolean.class},
                        (Runnable) saved::countDown, true);
            }, saved);
            byte[] changed = Files.readAllBytes(staged.toPath());
            assertEquals(0x1c2, changed.length);
            assertEquals(0x5a, changed[0x1c0]);
            assertEquals(0x6b, changed[0x1c1]);
        }
        awaitMain("Save First closes the replacement editor", () ->
                replacement.isFinishing() || replacement.isDestroyed());
        awaitEditResult();
        INSTRUMENTATION.runOnMainSync(() -> assertArchiveResult(staged, archive, entry));
        recreateInspector();
        INSTRUMENTATION.runOnMainSync(() -> {
            assertArchiveResult(staged, archive, entry);
            inspector.finish();
        });
        // Only a real 757 relay through both Activities can make Main offer this
        // update: its panes were never pointed at this temporary archive.
        AtomicReference<View> prompt = new AtomicReference<>();
        awaitMain("Main received the archive result", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root.isShown() && root.findViewById(R.id.modifiedText) != null) {
                    prompt.set(root);
                    return true;
                }
            }
            return false;
        });
        assertArrayEquals("Archive waits for Main's confirmation", before, Files.readAllBytes(archive.toPath()));
        byte[] expected = Files.readAllBytes(staged.toPath());
        INSTRUMENTATION.runOnMainSync(() ->
                assertTrue(prompt.get().findViewById(android.R.id.button1).performClick()));
        awaitMain("Main updated the exact nested archive entry", () -> {
            try (ZipFile zip = new ZipFile(archive);
                 InputStream input = zip.getInputStream(zip.getEntry(entry))) {
                byte[] actual = new byte[expected.length];
                int read = 0;
                while (read < actual.length) {
                    int count = input.read(actual, read, actual.length - read);
                    if (count < 0) break;
                    read += count;
                }
                return read == expected.length && input.read() == -1 && Arrays.equals(expected, actual)
                        && zip.size() == 1;
            } catch (Exception retryDuringArchiveUpdate) {
                return false;
            }
        });
    }

    private void assertArchiveResult(File staged, File archive, String entry) {
        assertEquals(staged.getAbsolutePath(), editResult().getData().getPath());
        assertEquals(archive.getAbsolutePath(), editResult().getStringExtra("zipFilePath"));
        assertEquals(entry, editResult().getStringExtra("zipEntryPath"));
    }

    @Test public void archiveBuiltinPatchReturnsArchiveAndEntryThroughRecreatedInspector() throws Exception {
        dir = workspace();
        File staged = elf(dir, "libsample.so", 0x1000);
        File archive = new File(dir, "sample.zip");
        String entry = "lib/arm64-v8a/libsample.so";
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(Files.readAllBytes(staged.toPath()));
            out.closeEntry();
        }
        byte[] archiveBefore = Files.readAllBytes(archive.toPath());
        FileOpener opener = opener();
        inspector = launchInspector(() -> invoke(opener, "runBuiltinTool",
                new Class<?>[]{String.class, File.class, String.class, File.class, String.class, File.class},
                field(opener, "BUILTIN_NATIVE_RE"), staged, staged.getName(), archive, entry, staged));
        awaitLoaded();
        assertEquals(archive.getAbsolutePath(), inspector.getIntent().getStringExtra("zipFilePath"));
        assertEquals(entry, inspector.getIntent().getStringExtra("zipEntryPath"));
        assertNotNull(inspector.getCallingActivity());
        recreateInspector();
        HexEditorActivity hex = (HexEditorActivity) launchChild(HexEditorActivity.class,
                () -> invoke(inspector, "openHexAt", new Class<?>[]{long.class}, 0x1000L));
        assertEquals(archive.getAbsolutePath(), hex.getIntent().getStringExtra("zipFilePath"));
        assertEquals(entry, hex.getIntent().getStringExtra("zipEntryPath"));
        saveHex(hex);
        INSTRUMENTATION.runOnMainSync(hex::finish);
        awaitEditResult();
        INSTRUMENTATION.runOnMainSync(() -> {
            assertEquals(archive.getAbsolutePath(), editResult().getStringExtra("zipFilePath"));
            assertEquals(entry, editResult().getStringExtra("zipEntryPath"));
        });
        Arm64DisassemblerActivity disassembler = openDisassembler();
        assertEquals(staged.getAbsolutePath(), disassembler.getIntent().getStringExtra(
                Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH));
        assertEquals(archive.getAbsolutePath(), disassembler.getIntent().getStringExtra("zipFilePath"));
        assertEquals(entry, disassembler.getIntent().getStringExtra("zipEntryPath"));
        savePatch(disassembler, staged);
        Intent prior = editResult();
        INSTRUMENTATION.runOnMainSync(disassembler::finish);
        awaitMain("Inspector received the archive patch result", () -> editResult() != prior);
        recreateInspector();
        INSTRUMENTATION.runOnMainSync(() -> {
            Intent result = editResult();
            assertEquals(staged.getAbsolutePath(), result.getData().getPath());
            assertEquals(archive.getAbsolutePath(), result.getStringExtra("zipFilePath"));
            assertEquals(entry, result.getStringExtra("zipEntryPath"));
        });
        // MainActivity owns the user-confirmed archive update after the inspector exits.
        assertArrayEquals(archiveBefore, Files.readAllBytes(archive.toPath()));
        INSTRUMENTATION.runOnMainSync(() -> inspector.setResult(Activity.RESULT_CANCELED));
    }

    @Test public void privilegedAliasSurvivesReanalysisAndBothEditorLaunches() throws Exception {
        dir = workspace();
        File staged = elf(dir, "privileged-copy.so", 0x1000);
        File original = new File("/data/local/tmp/native-re-original.so");
        inspector = (NativeReActivity) INSTRUMENTATION.startActivitySync(
                NativeReActivity.intent(context, staged, original, null, null)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(inspector);
        awaitLoaded();
        INSTRUMENTATION.runOnMainSync(() ->
                invoke(inspector, "openPath", new Class<?>[]{File.class}, staged));
        awaitLoaded();
        recreateInspector();
        AtomicReference<Intent> launched = new AtomicReference<>();
        Instrumentation.ActivityMonitor children = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (intent.getComponent() == null) return null;
                String type = intent.getComponent().getClassName();
                if (!type.equals(HexEditorActivity.class.getName())
                        && !type.equals(Arm64DisassemblerActivity.class.getName())) return null;
                launched.set(new Intent(intent));
                return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        INSTRUMENTATION.addMonitor(children);
        try {
            INSTRUMENTATION.runOnMainSync(() -> {
                invoke(inspector, "openFunction", new Class<?>[]{long.class}, -1L);
                assertNotNull(launched.get());
                assertEquals(original.getAbsolutePath(), launched.get().getStringExtra(
                        Arm64DisassemblerActivity.EXTRA_ORIGINAL_PATH));
                assertEquals(staged.getAbsolutePath(), launched.get().getStringExtra(
                        Arm64DisassemblerActivity.EXTRA_SO_PATH));
                launched.set(null);
                invoke(inspector, "openHexAt", new Class<?>[]{long.class}, 0x1000L);
                assertNotNull(launched.get());
                assertEquals(original.getAbsolutePath(), launched.get().getStringExtra("rootOriginalPath"));
                assertEquals(staged.getAbsolutePath(), launched.get().getStringExtra("path"));
                assertFalse(launched.get().hasExtra("zipFilePath"));
            });
        } finally {
            INSTRUMENTATION.removeMonitor(children);
        }
    }

    private FileOpener opener() {
        main = (MainActivity) INSTRUMENTATION.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(main);
        return new FileOpener(main, new DialogUtil(main), true, null, null, null);
    }

    private Arm64DisassemblerActivity openDisassembler() {
        Arm64DisassemblerActivity activity = (Arm64DisassemblerActivity) launchChild(
                Arm64DisassemblerActivity.class,
                () -> invoke(inspector, "openFunction", new Class<?>[]{long.class}, -1L));
        awaitMain("Disassembler loaded the fixture", () ->
                ((View) field(activity, "progressBar")).getVisibility() == View.GONE);
        return activity;
    }

    private void saveHex(HexEditorActivity hex) throws Exception {
        CountDownLatch saved = new CountDownLatch(1);
        INSTRUMENTATION.runOnMainSync(() -> {
            byteMods(hex).put(0xc0L, 0x5a);
            invoke(hex, "saveChangesRoot", new Class<?>[]{Runnable.class}, (Runnable) saved::countDown);
        });
        assertTrue("Hex save completed", saved.await(30, TimeUnit.SECONDS));
    }

    private void savePatch(Arm64DisassemblerActivity disassembler, File staged) throws Exception {
        CountDownLatch saved = new CountDownLatch(1);
        byte[] patch = returnPatch();
        INSTRUMENTATION.runOnMainSync(() -> {
            patches(disassembler).put(0x80L, patch);
            invoke(disassembler, "saveAllPatches", new Class<?>[]{Runnable.class}, (Runnable) saved::countDown);
        });
        assertTrue("Disassembler saved the staged patch", saved.await(30, TimeUnit.SECONDS));
        byte[] changed = Files.readAllBytes(staged.toPath());
        for (int i = 0; i < patch.length; i++) assertEquals(patch[i], changed[0x80 + i]);
    }

    private static byte[] returnPatch() {
        return new byte[]{(byte) 0xc0, 0x03, 0x5f, (byte) 0xd6}; // AArch64 ret
    }

    private <T extends Activity> T saveAcrossRecreation(T editor, Runnable save, CountDownLatch saved)
            throws Exception {
        EditorSaveState owner = (EditorSaveState) field(editor, "saveState");
        try (DelayedSave delay = new DelayedSave(owner)) {
            INSTRUMENTATION.runOnMainSync(save);
            assertTrue("Save worker reached the deterministic gate", delay.entered.await(10, TimeUnit.SECONDS));
            INSTRUMENTATION.runOnMainSync(() -> {
                assertTrue("Save is still running before recreation", owner.isSaving());
                assertNull("No result was recorded before recreation", owner.result());
                assertEquals(1L, saved.getCount());
            });
            T replacement = recreate(editor);
            activities.add(replacement);
            INSTRUMENTATION.runOnMainSync(() -> {
                assertTrue("Old editor was destroyed while its save was blocked", editor.isDestroyed());
                assertSame("Replacement keeps the in-flight save", owner, field(replacement, "saveState"));
                assertTrue(owner.isSaving());
                assertNull(owner.result());
                assertFalse(replacement.isFinishing());
            });
            delay.release.countDown();
            assertTrue("Save completion reached the replacement editor", saved.await(30, TimeUnit.SECONDS));
            INSTRUMENTATION.runOnMainSync(() -> {
                assertFalse(owner.isSaving());
                assertNotNull("Successful result belongs to the retained owner", owner.result());
            });
            return replacement;
        }
    }

    private static final class DelayedSave implements AutoCloseable {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final EditorSaveState owner;
        final Field executorField;
        final Executor original;

        DelayedSave(EditorSaveState owner) throws Exception {
            this.owner = owner;
            executorField = EditorSaveState.class.getDeclaredField("executor");
            executorField.setAccessible(true);
            original = (Executor) executorField.get(owner);
            executorField.set(owner, (Executor) command -> AppExecutors.io().execute(() -> {
                entered.countDown();
                try {
                    if (!release.await(30, TimeUnit.SECONDS)) throw new AssertionError("Save gate timed out");
                    command.run();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
            }));
        }

        @Override public void close() throws Exception {
            release.countDown();
            executorField.set(owner, original);
        }
    }

    private NativeReActivity launchInspector(Runnable launch) {
        return (NativeReActivity) launchChild(NativeReActivity.class, launch);
    }

    private Activity launchChild(Class<? extends Activity> type, Runnable launch) {
        Instrumentation.ActivityMonitor monitor = INSTRUMENTATION.addMonitor(type.getName(), null, false);
        try {
            INSTRUMENTATION.runOnMainSync(launch);
            Activity activity = monitor.waitForActivityWithTimeout(30_000);
            assertNotNull("Launched " + type.getSimpleName(), activity);
            activities.add(activity);
            INSTRUMENTATION.waitForIdleSync();
            return activity;
        } finally {
            INSTRUMENTATION.removeMonitor(monitor);
        }
    }

    private void awaitLoaded() {
        awaitMain("Native RE analysis complete", () -> {
            NativeReActivity.RetainedState state = (NativeReActivity.RetainedState) field(inspector, "retained");
            assertNull("Analysis failed", state.error);
            return state.loaded && !state.loading && !(Boolean) field(inspector, "loading")
                    && field(inspector, "elf") != null;
        });
    }

    private void recreateInspector() {
        inspector = recreate(inspector);
        activities.add(inspector);
        awaitLoaded();
    }

    private void awaitEditResult() {
        awaitMain("Inspector received child result 757", () -> editResult() != null);
    }

    private Intent editResult() {
        return ((NativeReActivity.RetainedState) field(inspector, "retained")).editResult;
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, Integer> byteMods(HexEditorActivity hex) {
        return (Map<Long, Integer>) field(hex, "mods");
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, byte[]> patches(Arm64DisassemblerActivity disassembler) {
        return (Map<Long, byte[]>) field(disassembler, "pendingPatches");
    }
}
