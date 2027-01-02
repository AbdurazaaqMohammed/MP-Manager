package io.github.abdu.ui.editor;

import io.github.abdu.ui.editor.core.FilePickerDialog;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.graphics.Color;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.main.MainActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * FilePickerDialog (Wave C/E shared surface): builder-context main, typed-path
 * and sort subdialogs with app-font chrome, 48dp targets and `MpFeedback`
 * routing (Activity hosts). Preference keys, restore-last-path precedence,
 * the keep-open typed-path validation and dismissal contracts are preserved
 * and exercised here.
 */
@SdkSuppress(minSdkVersion = 29)
public class FilePickerDialogInstrumentedTest {

    private static final String TITLE = "PickProbe";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixtureDir;
    private File subDir;
    private MainActivity host;
    private FilePickerDialog picker;
    private final AtomicReference<String[]> picked = new AtomicReference<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putInt("custom_picker_sort", 0)
                .putBoolean("custom_picker_reverse", false)
                .commit()));
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "file-picker-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixtureDir = new File(context.getCacheDir(), "picker-fixture");
        subDir = new File(fixtureDir, "subdir");
        if (!subDir.exists() && !subDir.mkdirs()) throw new IllegalStateException("mkdirs");
        Files.writeString(new File(fixtureDir, "a.txt").toPath(), "x", StandardCharsets.UTF_8);
        Files.writeString(new File(fixtureDir, "b.txt").toPath(),
                "0123456789", StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (picker != null) {
            FilePickerDialog current = picker;
            picker = null;
            instrumentation.runOnMainSync(current::dismiss);
            instrumentation.waitForIdleSync();
        }
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void pickerChromeAndFileSelect() throws Exception {
        View dialog = showPicker();
        pollUntil(() -> findTextExact(dialog, "a.txt") != null
                        && findTextExact(dialog, "b.txt") != null
                        && findTextExact(dialog, "subdir") != null,
                "Fixture entries rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "picker title");
            assertAppFont(dialog.findViewById(R.id.file_picker_path), "path label");
            assertAppFont(dialog.findViewById(R.id.file_picker_search), "search field");
            assertAppFont(dialog.findViewById(android.R.id.button2), "picker cancel");
            assertEquals("Picker opens at the fixture root",
                    fixtureDir.getAbsolutePath(),
                    ((TextView) dialog.findViewById(R.id.file_picker_path)).getText().toString());
            TextView date = dialog.findViewById(R.id.fileDate);
            assertNotNull("Row date present", date);
            assertEquals("Row date uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(date.getContext(),
                            com.google.android.material.R.attr.colorOnSurfaceVariant,
                            Color.GRAY),
                    date.getCurrentTextColor());
        });
        pollUntil(() -> {
            ImageButton refresh = dialog.findViewById(R.id.file_picker_refresh);
            ImageButton sort = dialog.findViewById(R.id.file_picker_sort);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return refresh != null && sort != null && cancel != null
                    && refresh.isLaidOut() && sort.isLaidOut() && cancel.isLaidOut()
                    && refresh.getHeight() >= dp48(context) && sort.getHeight() >= dp48(context)
                    && cancel.getHeight() >= dp48(context);
        }, "Picker header buttons and cancel at least 48dp");
        pollUntil(() -> {
            TextView name = findTextExact(dialog, "a.txt");
            return name != null && name.isLaidOut() && clickableAncestor(name) != null
                    && clickableAncestor(name).getHeight() >= dp48(context);
        }, "Picker rows at least 48dp");

        TextView aFile = findTextExact(dialog, "a.txt");
        instrumentation.runOnMainSync(() -> {
            View row = clickableAncestor(aFile);
            assertNotNull("Clickable row for a.txt", row);
            assertTrue("Row click handled", row.performClick());
        });
        pollUntil(() -> picked.get() != null, "Selection delivered");
        assertEquals("Picked a.txt", new File(fixtureDir, "a.txt").getAbsolutePath(),
                picked.get()[0]);
        awaitDetached(instrumentation, dialog);
    }

    @Test public void sortDialogPersistsAndReorders() throws Exception {
        View dialog = showPicker();
        pollUntil(() -> findTextExact(dialog, "a.txt") != null, "Entries rendered");

        ImageButton sortButton = dialog.findViewById(R.id.file_picker_sort);
        instrumentation.runOnMainSync(() -> assertTrue("Sort click handled",
                sortButton.performClick()));
        View sort = pollByTitle(context.getString(R.string.sort_by), 30_000);
        assertNotNull("Sort dialog shown", sort);
        pollUntil(() -> findRadio(sort, context.getString(R.string.sort_size)) != null,
                "Sort options rendered");
        RadioButton sizeRadio = findRadio(sort, context.getString(R.string.sort_size));
        assertAppFontOnMain(sizeRadio, "size sort option");
        assertAppFontOnMain(findRadio(sort, context.getString(R.string.sort_name)),
                "name sort option");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(sort.findViewById(androidx.appcompat.R.id.alertTitle), "sort title");
            assertAppFont(sort.findViewById(android.R.id.button1), "sort OK");
            assertAppFont(sort.findViewById(android.R.id.button2), "sort cancel");
        });
        pollUntil(() -> sizeRadio.isLaidOut() && sizeRadio.getHeight() >= dp48(context),
                "Sort options at least 48dp");

        NestedScrollView scroll = climbScroll(sizeRadio);
        assertNotNull("Bounded sort body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Sort body laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() ->
                assertTrue("Sort body respects the 55% cap (height="
                                + boundedScroll.getHeight() + ", cap=" + cap55 + ")",
                        boundedScroll.getHeight() <= cap55 + 2));

        instrumentation.runOnMainSync(() -> sizeRadio.setChecked(true));
        pollUntil(() -> sizeRadio.isChecked(), "Size option checked");
        clickButton(instrumentation, sort, android.R.id.button1);
        awaitDetached(instrumentation, sort);
        pollUntil(() -> prefs.getInt("custom_picker_sort", -1) == 1,
                "Sort choice persisted to custom_picker_sort");
        pollUntil(() -> entryOrder(dialog).indexOf("a.txt") >= 0
                        && entryOrder(dialog).indexOf("a.txt")
                                < entryOrder(dialog).indexOf("b.txt"),
                "Smaller file sorts first after choosing size");
        assertNull("No selection from the sort leg", picked.get());

        clickButton(instrumentation, dialog, android.R.id.button2);
        awaitDetached(instrumentation, dialog);
    }

    @Test public void typedPathNavigatesAndRejectsInvalid() throws Exception {
        View dialog = showPicker();
        pollUntil(() -> findTextExact(dialog, "a.txt") != null, "Entries rendered");

        TextView pathView = dialog.findViewById(R.id.file_picker_path);
        instrumentation.runOnMainSync(() -> assertTrue("Path click handled",
                pathView.performClick()));
        View pathDialog = pollByTitle(context.getString(R.string.path), 30_000);
        assertNotNull("Typed-path dialog shown", pathDialog);
        pollUntil(() -> findEditText(pathDialog) != null, "Path input rendered");
        EditText input = findEditText(pathDialog);
        assertAppFontOnMain(input, "path input");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(pathDialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "path dialog title");
            assertEquals("Path input seeded with the current path",
                    fixtureDir.getAbsolutePath(), input.getText().toString());
            input.setText(subDir.getAbsolutePath());
            input.setSelection(input.getText().length());
        });
        clickButton(instrumentation, pathDialog, android.R.id.button1);
        awaitDetached(instrumentation, pathDialog);
        pollUntil(() -> subDir.getAbsolutePath().contentEquals(pathView.getText()),
                "Picker navigates to the typed directory");

        // An inaccessible typed path keeps the subdialog open.
        instrumentation.runOnMainSync(() -> assertTrue("Path click handled again",
                pathView.performClick()));
        View pathDialog2 = pollByTitle(context.getString(R.string.path), 30_000);
        assertNotNull("Typed-path dialog reshown", pathDialog2);
        EditText input2 = findEditText(pathDialog2);
        instrumentation.runOnMainSync(() -> input2.setText("/definitely-not-here-picker-probe"));
        clickButton(instrumentation, pathDialog2, android.R.id.button1);
        Thread.sleep(800);
        assertNotNull("Invalid typed path keeps the subdialog open",
                pollByTitle(context.getString(R.string.path), 5_000));
        clickButton(instrumentation, pathDialog2, android.R.id.button2);
        awaitDetached(instrumentation, pathDialog2);

        clickButton(instrumentation, dialog, android.R.id.button2);
        awaitDetached(instrumentation, dialog);
        assertNull("No selection from the typed-path leg", picked.get());
    }

    private View showPicker() throws Exception {
        picked.set(null);
        FilePickerDialog created = new FilePickerDialog(host, pickerProps());
        created.setTitle(TITLE);
        created.setDialogSelectionListener(files -> picked.set(files));
        picker = created;
        instrumentation.runOnMainSync(created::show);
        View dialog = pollByTitle(TITLE, 30_000);
        assertNotNull("File picker shown", dialog);
        return dialog;
    }

    private FilePickerDialog.Properties pickerProps() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.root = fixtureDir;
        props.offset = fixtureDir;
        props.preferenceKey = "picker_probe";
        props.restoreLastPath = false;
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        return props;
    }

    private List<String> entryOrder(View dialog) {
        List<String> order = new ArrayList<>();
        for (TextView text : all(dialog, TextView.class)) {
            if (text.getText() == null) continue;
            String value = text.getText().toString();
            if (value.equals("a.txt") || value.equals("b.txt")) order.add(value);
        }
        return order;
    }

    private RadioButton findRadio(View root, String text) {
        for (RadioButton radio : all(root, RadioButton.class)) {
            if (radio.getText() != null && text.contentEquals(radio.getText())) return radio;
        }
        return null;
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            if (timeoutMs <= 1) return null;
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

    private TextView findTextExact(View root, String text) {
        if (text == null) return null;
        for (TextView view : all(root, TextView.class)) {
            if (view.getText() != null && text.contentEquals(view.getText())) {
                return view;
            }
        }
        return null;
    }
}
