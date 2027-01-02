package io.github.abdu.ui.editor.dex.activity;

import static org.junit.Assert.*;

import android.content.Context;
import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.CompoundButton;
import android.widget.RadioGroup;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdu.domain.editor.text.TranslationEntriesCodec;
import io.github.abdu.domain.editor.text.TranslationEntriesMatcher;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.editor.dex.adapter.StringAdapter;
import io.github.abdu.ui.editor.dex.activity.TranslationEntriesUiHelper;
import io.github.abdu.ui.editor.dex.activity.TranslationModeActivity;

public class TranslationEntriesInstrumentedTest {
    @Test public void exportPickerResultWaitsForOriginalsAndDrainsOnce() throws Exception {
        Context context = isolatedContext();
        File fixture = File.createTempFile("entries-deferred-host-", ".json", context.getCacheDir());
        File output = File.createTempFile("entries-deferred-export-", ".csv", context.getCacheDir());
        Files.write(fixture.toPath(), "{\"title\":\"Hello\"}".getBytes(StandardCharsets.UTF_8));
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", output);
        java.util.List<String> originals = new java.util.ArrayList<>();
        java.util.concurrent.atomic.AtomicInteger snapshots = new java.util.concurrent.atomic.AtomicInteger();
        AtomicReference<String> error = new AtomicReference<>();
        AtomicReference<TranslationEntriesUiHelper> restored = new AtomicReference<>();
        String expected = TranslationEntriesCodec.encodeCsv(Collections.singletonList(
                new TranslationEntriesCodec.Entry("1", "Hello", "Bonjour", "translated")));
        try (Host scenario = new Host(hostIntent(context, fixture))) {
            scenario.onActivity(activity -> {
                java.util.function.Supplier<TranslationEntriesUiHelper> create = () -> new TranslationEntriesUiHelper(
                        activity, () -> originals,
                        () -> { snapshots.incrementAndGet(); return Collections.singletonMap("Hello", "Bonjour"); },
                        Collections::emptyMap, context::getCacheDir, () -> "entries", () -> "fr",
                        updates -> fail("Unexpected import"), () -> true,
                        resource -> error.set("Unexpected empty export"), error::set);
                TranslationEntriesUiHelper pending = create.get();
                Bundle options = new Bundle();
                Bundle entries = new Bundle();
                entries.putString("format", "CSV");
                entries.putBoolean("include", false);
                entries.putBoolean("export_dialog", true);
                options.putBundle("translation_entries", entries);
                pending.restoreState(options);
                assertTrue(pending.onActivityResult(TranslationEntriesUiHelper.REQUEST_EXPORT_ENTRIES,
                        android.app.Activity.RESULT_OK, new Intent().setData(uri)));
                assertEquals(0, snapshots.get());
                assertEquals(0, output.length());
                Bundle saved = new Bundle();
                pending.saveState(saved);
                assertEquals(uri, saved.getBundle("translation_entries").getParcelable("export_uri"));
                restored.set(create.get());
                restored.get().restoreState(saved);
                originals.addAll(Arrays.asList("Hello", "Missing"));
                restored.get().restoreDialogWhenReady();
                restored.get().restoreDialogWhenReady();
                assertEquals(1, snapshots.get());
                assertNull(field(restored.get(), "activeExportDialog"));
                Bundle drained = new Bundle();
                restored.get().saveState(drained);
                assertNull(drained.getBundle("translation_entries").getParcelable("export_uri"));
                assertFalse(drained.getBundle("translation_entries").getBoolean("export_dialog"));
            });
            await(() -> output.length() == expected.getBytes(StandardCharsets.UTF_8).length);
            assertEquals(expected, new String(Files.readAllBytes(output.toPath()), StandardCharsets.UTF_8));
            assertNull(error.get());
            assertEquals(1, snapshots.get());
        } finally {
            Files.deleteIfExists(fixture.toPath());
            Files.deleteIfExists(output.toPath());
        }
    }

    @Test public void pendingEmptyTranslationExportsAsModified() {
        java.util.List<TranslationEntriesCodec.Entry> entries = TranslationEntriesUiHelper.snapshotAllEntries(
                Collections.singletonList("Hello"), Collections.emptyMap(),
                Collections.singletonMap("Hello", ""));
        assertEquals("", entries.get(0).translation);
        assertEquals(TranslationEntriesCodec.STATUS_MODIFIED, entries.get(0).status);
        assertEquals(1, TranslationEntriesMatcher.filterForExport(entries, false, false).size());
        assertTrue(TranslationEntriesMatcher.filterForExport(entries, true, true).isEmpty());
        java.util.List<TranslationEntriesCodec.Entry> arsc = TranslationEntriesUiHelper.snapshotAllEntries(
                Collections.singletonList("Hello"), Collections.emptyMap(),
                Collections.singletonMap("Hello", ""), false);
        assertEquals(TranslationEntriesCodec.STATUS_UNTRANSLATED, arsc.get(0).status);
        assertTrue(TranslationEntriesMatcher.filterForExport(arsc, false, false).isEmpty());
        assertEquals(1, TranslationEntriesMatcher.filterForExport(arsc, true, true).size());
    }

    @Test public void exportDraftSurvivesActivityRecreation() throws Exception {
        Context context = isolatedContext();
        File fixture = File.createTempFile("entries-draft-", ".json", context.getCacheDir());
        Files.write(fixture.toPath(), "{\"title\":\"Hello\"}".getBytes(StandardCharsets.UTF_8));
        String draft = new File(context.getCacheDir(), "exact export draft.json").getAbsolutePath();
        try (Host scenario = new Host(hostIntent(context, fixture))) {
            await(() -> {
                boolean[] ready = {false};
                scenario.onActivity(activity -> ready[0] = (Boolean) field(activity, "loaded"));
                return ready[0];
            });
            scenario.onActivity(activity -> {
                helper(activity).showExportDialog();
                AlertDialog dialog = (AlertDialog) field(helper(activity), "activeExportDialog");
                assertNotNull(dialog);
                RadioGroup formats = dialog.findViewById(R.id.entries_export_formats);
                formats.check(formats.getChildAt(1).getId());
                child(dialog.findViewById(R.id.entries_export_path_host), EditText.class).setText(draft);
                child(dialog.findViewById(R.id.entries_export_only_host), CompoundButton.class).setChecked(true);
            });
            scenario.recreate();
            await(() -> {
                boolean[] ready = {false};
                scenario.onActivity(activity -> {
                    AlertDialog dialog = (AlertDialog) field(helper(activity), "activeExportDialog");
                    ready[0] = dialog != null && dialog.isShowing();
                });
                return ready[0];
            });
            scenario.onActivity(activity -> {
                AlertDialog dialog = (AlertDialog) field(helper(activity), "activeExportDialog");
                assertTrue(dialog.isShowing());
                RadioGroup formats = dialog.findViewById(R.id.entries_export_formats);
                assertEquals(formats.getChildAt(1).getId(), formats.getCheckedRadioButtonId());
                assertEquals(draft, child(dialog.findViewById(R.id.entries_export_path_host), EditText.class)
                        .getText().toString());
                CompoundButton include = child(dialog.findViewById(R.id.entries_export_include_host), CompoundButton.class);
                assertTrue(include.isChecked());
                assertFalse(include.isEnabled());
                assertTrue(child(dialog.findViewById(R.id.entries_export_only_host), CompoundButton.class).isChecked());
                dialog.dismiss();
            });
        } finally {
            Files.deleteIfExists(fixture.toPath());
        }
    }

    private static Object field(Object owner, String name) {
        try {
            java.lang.reflect.Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static <T extends View> T child(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = child(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void importReadsCurrentStateOnMainThread() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        File fixture = new File(context.getCacheDir(), "entries-current.json");
        Files.write(fixture.toPath(), "{\"Hello\":\"Imported\"}".getBytes(StandardCharsets.UTF_8));
        CountDownLatch matched = new CountDownLatch(1);
        AtomicReference<String> current = new AtomicReference<>("");
        AtomicReference<String> error = new AtomicReference<>();
        Intent intent = new Intent(context, TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE, fixture.getAbsolutePath());
        try (Host scenario = new Host(intent)) {
            scenario.onActivity(activity -> {
                TranslationEntriesUiHelper.importFromUri(
                    activity, Uri.fromFile(fixture), fixture.getName(),
                    () -> Collections.singletonList("Hello"), () -> {
                        assertEquals(Looper.getMainLooper(), Looper.myLooper());
                        activity.getWindow().getDecorView().post(matched::countDown);
                        return Collections.singletonList(new TranslationEntriesCodec.Entry(
                                "1", "Hello", current.get(), "modified"));
                    }, new TranslationEntriesMatcher.ImportOptions(false, true),
                    updates -> error.set("Import overwrote a current edit"),
                    message -> { error.set(message); matched.countDown(); });
                current.set("New edit");
            });
            assertTrue(matched.await(15, TimeUnit.SECONDS));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertNull(error.get());
        } finally {
            Files.deleteIfExists(fixture.toPath());
        }
    }

    @Test public void rangeSelectionUsesVisibleStringsInBothDirectionsAndExits() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            StringAdapter adapter = new StringAdapter(Arrays.asList("Apple", "Banana", "Cherry", "Date"),
                    value -> { }, 0, 0);
            AtomicReference<String> notification = new AtomicReference<>();
            adapter.setSelectionListener((mode, count) -> notification.set(mode + ":" + count));
            assertTrue(adapter.selectRange("Apple", "Cherry"));
            assertEquals(new HashSet<>(Arrays.asList("Apple", "Banana", "Cherry")), adapter.getSelected());
            adapter.exitSelectionMode();
            assertFalse(adapter.isSelectionMode());
            assertTrue(adapter.getSelected().isEmpty());
            assertEquals("false:0", notification.get());
            assertTrue(adapter.selectRange("Date", "Banana"));
            assertEquals(new HashSet<>(Arrays.asList("Banana", "Cherry", "Date")), adapter.getSelected());
            StringAdapter.FilterSpec filter = new StringAdapter.FilterSpec();
            filter.active = true;
            filter.whitelist = new HashSet<>(Arrays.asList("Apple", "Cherry"));
            adapter.applyFilter(filter);
            assertEquals(Collections.singleton("Cherry"), adapter.getSelected());
            assertTrue(adapter.selectRange("Cherry", "Apple"));
            assertEquals(new HashSet<>(Arrays.asList("Apple", "Cherry")), adapter.getSelected());
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Apple", "First group");
            headers.put("Cherry", "Second group");
            adapter.setSectionHeaders(headers);
            assertEquals(4, adapter.getItemCount());
            assertNull(adapter.getDisplayedItem(0));
            assertNull(adapter.getDisplayedItem(2));
            assertEquals("Apple", adapter.getDisplayedStringAt(0));
            assertEquals("Cherry", adapter.getDisplayedStringAt(1));
            assertTrue(adapter.selectRange("Apple", "Cherry"));
            assertEquals(2, adapter.getSelected().size());
            assertFalse(adapter.selectRange("First group", "Cherry"));
            assertEquals(2, adapter.getSelected().size());
            filter.whitelist = Collections.singleton("Banana");
            adapter.applyFilter(filter);
            assertFalse(adapter.isSelectionMode());
            assertTrue(adapter.getSelected().isEmpty());
            assertEquals("false:0", notification.get());
        });
    }

    @Test public void fileAndContentUriExportsImportAndPersist() throws Exception {
        Context context = isolatedContext();
        File fixture = File.createTempFile("entries-host-", ".json", context.getCacheDir());
        File fileExport = File.createTempFile("entries-file-", ".json", context.getCacheDir());
        File uriExport = File.createTempFile("entries-uri-", ".csv", context.getCacheDir());
        File persisted = File.createTempFile("entries-applied-", ".json", context.getCacheDir());
        Files.write(fixture.toPath(), "{\"title\":\"Hello\"}".getBytes(StandardCharsets.UTF_8));
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", uriExport);
        java.util.List<TranslationEntriesCodec.Entry> entries = Arrays.asList(
                new TranslationEntriesCodec.Entry("1", "Hello", "Bonjour,\nmonde", "modified"),
                new TranslationEntriesCodec.Entry("2", "Clear", "", "modified"));
        AtomicReference<String> error = new AtomicReference<>();
        try (Host scenario = new Host(hostIntent(context, fixture))) {
            scenario.onActivity(activity -> {
                TranslationEntriesUiHelper.exportToFile(activity, fileExport, TranslationEntriesCodec.Format.JSON,
                        entries, directory -> { }, () -> error.set("Unexpected fallback"));
                TranslationEntriesUiHelper.exportToUri(activity, uri, uriExport.getName(),
                        TranslationEntriesCodec.Format.CSV, entries, error::set);
            });
            await(() -> fileExport.length() > 0 && uriExport.length() > 0);
            // Read through the production storage boundary after both exports finish.
            String json = ServiceLocator.get().translationEntriesStore().readUri(Uri.fromFile(fileExport).toString());
            String csv = ServiceLocator.get().translationEntriesStore().readUri(uri.toString());
            assertEquals("Bonjour,\nmonde", TranslationEntriesCodec.decodeJson(json).get(0).translation);
            assertEquals(2, TranslationEntriesCodec.decodeCsv(csv).size());
            CountDownLatch applied = new CountDownLatch(1);
            AtomicReference<Map<String, String>> updates = new AtomicReference<>();
            scenario.onActivity(activity -> TranslationEntriesUiHelper.importFromUri(activity, uri, "entries.csv",
                    () -> Arrays.asList("Hello", "Clear"),
                    () -> Collections.singletonList(new TranslationEntriesCodec.Entry("2", "Clear", "Old", "modified")),
                    new TranslationEntriesMatcher.ImportOptions(true, false),
                    values -> { updates.set(values); activity.getWindow().getDecorView().post(applied::countDown); },
                    message -> { error.set(message); applied.countDown(); }));
            assertTrue(applied.await(15, TimeUnit.SECONDS));
            assertNull(error.get());
            assertNotNull(updates.get());
            assertEquals("", updates.get().get("Clear"));
            ServiceLocator.get().translationEntriesStore().writeFile(persisted.getAbsolutePath(),
                    TranslationEntriesCodec.encodeJson(TranslationEntriesUiHelper.snapshotAllEntries(
                            Arrays.asList("Hello", "Clear"), Collections.emptyMap(), updates.get())));
            java.util.List<TranslationEntriesCodec.Entry> reloaded = TranslationEntriesCodec.decodeJson(
                    ServiceLocator.get().translationEntriesStore().readUri(Uri.fromFile(persisted).toString()));
            assertEquals("Bonjour,\nmonde", reloaded.get(0).translation);
            assertEquals("", reloaded.get(1).translation);
            assertEquals("modified", reloaded.get(1).status);
        } finally {
            for (File file : Arrays.asList(fixture, fileExport, uriExport, persisted)) Files.deleteIfExists(file.toPath());
        }
    }

    private static Context isolatedContext() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        return context;
    }

    private static Intent hostIntent(Context context, File fixture) {
        return new Intent(context, TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE, fixture.getAbsolutePath());
    }

    private static void await(BooleanSupplier ready) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15000;
        while (!ready.getAsBoolean() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(25);
        assertTrue("Timed out waiting for operation", ready.getAsBoolean());
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    @Test public void pickerOptionsSurviveActivityRecreation() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        File fixture = new File(context.getCacheDir(), "entries-recreate.json");
        Files.write(fixture.toPath(), "{\"title\":\"Hello\"}".getBytes(StandardCharsets.UTF_8));
        Intent intent = new Intent(context, TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE, fixture.getAbsolutePath());
        try (Host scenario = new Host(intent)) {
            scenario.onActivity(activity -> {
                TranslationEntriesUiHelper helper = helper(activity);
                Bundle state = new Bundle();
                Bundle entries = new Bundle();
                entries.putString("format", "CSV");
                entries.putBoolean("include", false);
                entries.putBoolean("only", false);
                entries.putBoolean("picker", true);
                entries.putBoolean("overwrite", true);
                entries.putBoolean("skip", false);
                entries.putParcelable("uri", Uri.fromFile(fixture));
                entries.putString("name", fixture.getName());
                state.putBundle("translation_entries", entries);
                helper.restoreState(state);
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                Bundle state = new Bundle();
                helper(activity).saveState(state);
                Bundle entries = state.getBundle("translation_entries");
                assertNotNull(entries);
                assertEquals("CSV", entries.getString("format"));
                assertFalse(entries.getBoolean("include"));
                assertTrue(entries.getBoolean("picker"));
                assertTrue(entries.getBoolean("overwrite"));
                assertFalse(entries.getBoolean("skip"));
                assertEquals(Uri.fromFile(fixture), entries.getParcelable("uri"));
                activity.onActivityResult(TranslationEntriesUiHelper.REQUEST_IMPORT_ENTRIES,
                        android.app.Activity.RESULT_OK, new Intent().setData(Uri.fromFile(fixture)));
                Bundle delivered = new Bundle();
                helper(activity).saveState(delivered);
                Bundle result = delivered.getBundle("translation_entries");
                assertNotNull(result);
                assertFalse(result.getBoolean("picker"));
                assertEquals(fixture.getName(), result.getString("name"));
                assertEquals(Uri.fromFile(fixture), result.getParcelable("uri"));
            });
        } finally {
            Files.deleteIfExists(fixture.toPath());
        }
    }

    private static TranslationEntriesUiHelper helper(TranslationModeActivity activity) {
        try {
            java.lang.reflect.Method method = TranslationModeActivity.class.getDeclaredMethod("entriesHelper");
            method.setAccessible(true);
            return (TranslationEntriesUiHelper) method.invoke(activity);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static final class Host implements AutoCloseable {
        private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        private TranslationModeActivity activity;

        Host(Intent intent) {
            isolatedContext();
            activity = (TranslationModeActivity) instrumentation.startActivitySync(
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            instrumentation.waitForIdleSync();
        }

        void onActivity(Consumer<TranslationModeActivity> action) {
            instrumentation.runOnMainSync(() -> action.accept(activity));
        }

        void recreate() {
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    TranslationModeActivity.class.getName(), null, false);
            try {
                onActivity(TranslationModeActivity::recreate);
                android.app.Activity restored = instrumentation.waitForMonitorWithTimeout(monitor, 15000);
                assertTrue("Host recreated", restored instanceof TranslationModeActivity);
                activity = (TranslationModeActivity) restored;
            } finally {
                instrumentation.removeMonitor(monitor);
            }
            instrumentation.waitForIdleSync();
        }

        @Override public void close() {
            onActivity(host -> { if (!host.isDestroyed()) host.finish(); });
            instrumentation.waitForIdleSync();
        }
    }
}
