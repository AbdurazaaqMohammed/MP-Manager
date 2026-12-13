package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.fragment.app.Fragment;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.rosemoe.sora.text.LineSeparator;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Editor status strip + Dex search dialog rows (§8.64/§8.95): strip buttons
 * carry accessible names at 48dp, charset text comes from the runtime
 * encoding (no hard-coded default), and every Dex-search checkbox option
 * enforces a 48dp minimum height.
 */
public class EditorStatusStripInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private TextEditorActivity activity;
    private File fixture;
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

        fixture = File.createTempFile("status-strip-", ".txt", context.getCacheDir());
        Files.write(fixture.toPath(), "hello\nworld\n".getBytes(StandardCharsets.UTF_8));

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TextEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, TextEditorActivity.class)
                        .putExtra("path", fixture.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 20_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("TextEditorActivity launched", opened);
        activity = (TextEditorActivity) opened;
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
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void statusStripButtonsAccessibleAnd48dp() throws Exception {
        View cursor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present", cursor);
        assertEquals(context.getString(R.string.editor_status_cursor_description),
                cursor.getContentDescription().toString());
        assertAtLeast48("Cursor button", cursor);

        View eol = activity.findViewById(R.id.status_eol_btn);
        assertNotNull("EOL status button present", eol);
        assertEquals(context.getString(R.string.editor_status_eol_description),
                eol.getContentDescription().toString());
        assertAtLeast48("EOL button", eol);
        assertEquals("LF", ((android.widget.TextView) eol).getText().toString());

        View charset = activity.findViewById(R.id.status_charset_btn);
        assertNotNull("Charset status button present", charset);
        assertEquals(context.getString(R.string.editor_status_charset_description),
                charset.getContentDescription().toString());
        assertEquals("Charset button visible for text files", View.VISIBLE, charset.getVisibility());
        assertAtLeast48("Charset button", charset);
        assertTrue("Charset label comes from the runtime encoding",
                !((android.widget.TextView) charset).getText().toString().isEmpty());
    }

    @Test public void dexSearchOptionRowsAre48dp() {
        View dialogContent = LayoutInflater.from(activity)
                .inflate(R.layout.dialog_search_dex, null, false);
        int[] checkboxIds = {
                R.id.cb_search_subfolders, R.id.cb_match_case, R.id.cb_regex,
                R.id.cb_exactly_match, R.id.cb_hex, R.id.cb_use_exclude_list
        };
        for (int id : checkboxIds) {
            View box = dialogContent.findViewById(id);
            assertNotNull("Dex search checkbox present: " + id, box);
            assertTrue("Checkbox minimum height >= 48dp for " + id + ": "
                    + box.getMinimumHeight(), box.getMinimumHeight() >= min48Px);
        }
        View exclude = dialogContent.findViewById(R.id.cb_use_exclude_list);
        assertTrue("Exclude-list checkbox minimum width >= 48dp: " + exclude.getMinimumWidth(),
                exclude.getMinimumWidth() >= min48Px);
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void jumpToLineDialogMovesCursorToLine2() throws Exception {
        pollEditorReady(20_000);
        View cursor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present", cursor);
        clickView(cursor);

        View dialog = pollDialogByTitle(context.getString(R.string.jump_to_line), 20_000);
        assertNotNull("Jump-to-line dialog shown", dialog);
        TextInputLayout field = findByType(dialog, TextInputLayout.class);
        assertNotNull("Jump dialog contains a TextInputLayout", field);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        assertNotNull("Jump field has an edit text", input);
        instrumentation.runOnMainSync(() -> input.setText("2"));
        assertEquals(context.getString(R.string.go),
                buttonText(dialog, android.R.id.button1));
        clickButton(dialog, android.R.id.button1);

        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (cursorLineOnMain() == 1) return;
            Thread.sleep(200);
        }
        fail("Jump to line 2 did not move the cursor to line index 1 (was "
                + cursorLineOnMain() + ")");
    }

    @Test public void eolStatusButtonTogglesLfCrlfAndEditorSeparator() throws Exception {
        pollEditorReady(20_000);
        View eol = pollView(R.id.status_eol_btn, 20_000);
        assertNotNull("EOL status button present", eol);
        try {
            assertEquals("LF", statusText(eol));
            assertEquals(LineSeparator.LF, lineSeparatorOnMain());
            clickView(eol);
            instrumentation.waitForIdleSync();
            assertEquals("CRLF", statusText(eol));
            assertEquals(LineSeparator.CRLF, lineSeparatorOnMain());

            clickView(eol);
            instrumentation.waitForIdleSync();
            assertEquals("LF", statusText(eol));
            assertEquals(LineSeparator.LF, lineSeparatorOnMain());
        } finally {
            restoreLf();
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void charsetDialogInfoAndEncodingSelection() throws Exception {
        pollEditorReady(20_000);
        TextFileEncoding original = currentEncodingOnMain();
        assertNotNull("Current encoding present before charset dialog", original);
        try {
            String setEncodingTitle = context.getString(R.string.set_encoding);
            View charset = pollView(R.id.status_charset_btn, 20_000);
            assertNotNull("Charset status button present", charset);
            clickView(charset);
            View dialog = pollDialogByTitle(setEncodingTitle, 20_000);
            assertNotNull("Charset dialog shown", dialog);

            ListView list = findByType(dialog, ListView.class);
            assertNotNull("Charset dialog list present", list);
            List<TextFileEncoding> encodings = TextFileEncoding.choices();
            if (!encodings.contains(original)) encodings.add(0, original);
            int expectedChecked = encodings.indexOf(original);
            AtomicReference<Integer> checked = new AtomicReference<>();
            AtomicReference<Integer> count = new AtomicReference<>();
            final ListView checkedList = list;
            instrumentation.runOnMainSync(() -> {
                checked.set(checkedList.getCheckedItemPosition());
                count.set(checkedList.getAdapter() == null ? -1
                        : checkedList.getAdapter().getCount());
            });
            assertEquals("Current encoding checked (" + expectedChecked + ")",
                    expectedChecked, checked.get() == null ? -999 : checked.get().intValue());
            assertEquals("Charset row count", encodings.size(),
                    count.get() == null ? -999 : count.get().intValue());

            assertEquals(context.getString(R.string.info),
                    buttonText(dialog, android.R.id.button3));
            clickButton(dialog, android.R.id.button3);
            String hint = context.getString(R.string.editor_encoding_detection_hint);
            View infoDialog = pollDialogByText(hint, 20_000);
            assertNotNull("Encoding-detection hint dialog shown", infoDialog);
            assertNotNull("Hint text shown in info dialog", findText(infoDialog, hint));
            clickButton(infoDialog, android.R.id.button1);
            instrumentation.waitForIdleSync();
            assertNull("Charset dialog dismissed via Info flow",
                    pollDialogByTitle(setEncodingTitle, 0));

            clickView(charset);
            dialog = pollDialogByTitle(setEncodingTitle, 20_000);
            assertNotNull("Charset dialog re-shown", dialog);
            list = findByType(dialog, ListView.class);
            assertNotNull("Charset dialog list present on re-open", list);
            int targetPos = expectedChecked == 0 ? 1 : 0;
            TextFileEncoding target = encodings.get(targetPos);
            selectListRow(list, targetPos);

            long deadline = SystemClock.uptimeMillis() + 10_000;
            while (SystemClock.uptimeMillis() < deadline) {
                if (target.equals(currentEncodingOnMain())) break;
                Thread.sleep(200);
            }
            assertEquals("Encoding changed to the selected row", target, currentEncodingOnMain());
        } finally {
            restoreEncoding(original);
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void statisticsDialogShowsFixtureCountsAndDismisses() throws Exception {
        pollEditorReady(20_000);
        AtomicReference<Integer> lines = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            assertTrue(fragment instanceof UnifiedEditorFragment);
            UnifiedEditorFragment unified = (UnifiedEditorFragment) fragment;
            lines.set(unified.getEditor().getLineCount());
            unified.showStatistics();
        });
        View dialog = pollDialogByTitle(context.getString(R.string.stats), 20_000);
        assertNotNull("Statistics dialog shown", dialog);
        // Fixture is "hello\nworld\n": 12 bytes, 12 chars, 2 words.
        String expected = context.getString(R.string.statss,
                12, 12, 2, lines.get() == null ? -1 : lines.get().intValue());
        assertNotNull("Statistics message shows fixture counts",
                findText(dialog, expected));
        clickButton(dialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Statistics dialog dismissed via OK",
                pollDialogByTitle(context.getString(R.string.stats), 0));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void editAndFileMenusShowDispatchAndDismiss() throws Exception {
        pollEditorReady(20_000);
        View anchor = pollView(R.id.status_cursor_btn, 20_000);
        assertNotNull("Cursor status button present as menu anchor", anchor);
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        assertNotNull("Unified editor fragment present", fragment);

        // Leg 1: edit menu shows 16 items; Copy line copies fixture line 0 and dismisses.
        instrumentation.runOnMainSync(() -> fragment.getEditor().setSelection(0, 0));
        instrumentation.runOnMainSync(() -> fragment.showEditMenu(anchor));
        String copyLine = context.getString(R.string.copy_line);
        String toggleComment = context.getString(R.string.toggle_comment);
        View editPopup = pollPopupWithTexts(20_000, copyLine, toggleComment);
        assertNotNull("Edit menu popup shown", editPopup);
        AtomicReference<Integer> editCount = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(editPopup, copyLine);
            assertNotNull("Edit menu list present", list);
            assertNotNull("Edit menu adapter present", list.getAdapter());
            editCount.set(list.getAdapter().getCount());
        });
        assertEquals("Edit menu item count (12 base + 4)",
                16, editCount.get() == null ? -1 : editCount.get().intValue());
        clickPopupRow(editPopup, copyLine);
        awaitPopupGone(10_000, copyLine, toggleComment);
        long clipDeadline = SystemClock.uptimeMillis() + 10_000;
        String clipText = null;
        while (SystemClock.uptimeMillis() < clipDeadline) {
            clipText = clipboardText();
            if ("hello".equals(clipText)) break;
            Thread.sleep(200);
        }
        assertEquals("Copy line puts fixture first line on the clipboard", "hello", clipText);

        // Leg 2: file menu shows; Start of line moves a (1,3) cursor to column 0.
        instrumentation.runOnMainSync(() -> fragment.getEditor().setSelection(1, 3));
        instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
        String jumpToLine = context.getString(R.string.jump_to_line);
        String wordWrap = context.getString(R.string.word_wrap);
        View filePopup = pollPopupWithTexts(20_000, jumpToLine, wordWrap);
        assertNotNull("File menu popup shown", filePopup);
        AtomicReference<Integer> fileCount = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(filePopup, jumpToLine);
            assertNotNull("File menu list present", list);
            assertNotNull("File menu adapter present", list.getAdapter());
            fileCount.set(list.getAdapter().getCount());
        });
        assertTrue("File menu item count >= 10 (was " + fileCount.get() + ")",
                fileCount.get() != null && fileCount.get() >= 10);
        clickPopupRow(filePopup, context.getString(R.string.start_of_line));
        long cursorDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < cursorDeadline) {
            if (cursorLineOnMain() == 1 && cursorColumnOnMain() == 0) break;
            Thread.sleep(200);
        }
        assertEquals("Start of line keeps cursor on line index 1", 1, cursorLineOnMain());
        assertEquals("Start of line moves cursor to column 0", 0, cursorColumnOnMain());

        // Leg 3: File row opens the submenu; Stats opens (and OK dismisses) the dialog.
        instrumentation.runOnMainSync(() -> fragment.showFileMenu(anchor));
        View filePopupAgain = pollPopupWithTexts(20_000, jumpToLine, wordWrap);
        assertNotNull("File menu popup re-shown", filePopupAgain);
        clickPopupRow(filePopupAgain, context.getString(R.string.file));
        String stats = context.getString(R.string.stats);
        String reloadFile = context.getString(R.string.reload_file);
        View subPopup = pollPopupWithTexts(20_000, stats, reloadFile);
        assertNotNull("Sub-file menu popup shown", subPopup);
        clickPopupRow(subPopup, stats);
        View statsDialog = pollDialogByTitle(stats, 20_000);
        assertNotNull("Statistics dialog shown from submenu", statsDialog);
        clickButton(statsDialog, android.R.id.button1);
        instrumentation.waitForIdleSync();
        assertNull("Statistics dialog dismissed via OK",
                pollDialogByTitle(stats, 0));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void headerAndSearchMenusDispatch() throws Exception {
        pollEditorReady(20_000);
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        assertNotNull("Unified editor fragment present", fragment);

        // Leg 1 (search menu, site 3): toggling Regex flips the fragment
        // field and the reopened item carries the new checked state.
        // showSearchPanel() is the production entry point for revealing
        // the (initially GONE) search panel holding btn_search_menu.
        instrumentation.runOnMainSync(() -> fragment.showSearchPanel());
        instrumentation.waitForIdleSync();
        boolean[] initialFlags = searchFlagsOnMain(fragment);
        assertNotNull("Initial search flags captured", initialFlags);
        View searchMenuBtn = pollView(R.id.btn_search_menu, 20_000);
        assertNotNull("Search menu button present", searchMenuBtn);
        clickView(searchMenuBtn);
        String regexText = context.getString(R.string.regex);
        String wholeWordsText = context.getString(R.string.whole_words);
        String matchCaseText = context.getString(R.string.match_case);
        View searchPopup = pollPopupWithTexts(20_000, regexText, wholeWordsText, matchCaseText);
        assertNotNull("Search menu popup shown", searchPopup);
        AtomicReference<Integer> searchCount = new AtomicReference<>();
        AtomicReference<boolean[]> initialChecked = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(searchPopup, regexText);
            assertNotNull("Search menu list present", list);
            assertNotNull("Search menu adapter present", list.getAdapter());
            searchCount.set(list.getAdapter().getCount());
            boolean[] checked = new boolean[3];
            for (int i = 0; i < 3; i++) {
                Object item = list.getAdapter().getItem(i);
                assertTrue("Search menu item " + i + " is a MenuItem",
                        item instanceof MenuItem);
                checked[i] = ((MenuItem) item).isChecked();
            }
            initialChecked.set(checked);
        });
        assertEquals("Search menu item count",
                3, searchCount.get() == null ? -1 : searchCount.get().intValue());
        assertNotNull("Initial checked states captured", initialChecked.get());
        assertTrue("Regex checked mirrors fragment field",
                initialChecked.get()[0] == initialFlags[0]);
        assertTrue("Whole-words checked mirrors fragment field",
                initialChecked.get()[1] == initialFlags[1]);
        assertTrue("Match-case checked mirrors fragment field",
                initialChecked.get()[2] == initialFlags[2]);
        clickPopupRow(searchPopup, regexText);
        awaitPopupGone(10_000, regexText, wholeWordsText, matchCaseText);
        boolean[] flippedFlags = searchFlagsOnMain(fragment);
        assertTrue("Regex flag flipped by menu click",
                flippedFlags != null && flippedFlags[0] == !initialFlags[0]);
        assertTrue("Whole-words flag untouched by Regex click",
                flippedFlags != null && flippedFlags[1] == initialFlags[1]);
        assertTrue("Match-case flag untouched by Regex click",
                flippedFlags != null && flippedFlags[2] == initialFlags[2]);

        clickView(searchMenuBtn);
        View searchPopupAgain = pollPopupWithTexts(20_000, regexText, wholeWordsText, matchCaseText);
        assertNotNull("Search menu popup re-shown", searchPopupAgain);
        assertTrue("Regex item now checked on reopen",
                popupItemChecked(searchPopupAgain, regexText, regexText) == !initialFlags[0]);
        // Restore the initial flag and dismiss before the header leg.
        clickPopupRow(searchPopupAgain, regexText);
        awaitPopupGone(10_000, regexText, wholeWordsText, matchCaseText);
        boolean[] restoredFlags = searchFlagsOnMain(fragment);
        assertTrue("Regex flag restored by second click",
                restoredFlags != null && restoredFlags[0] == initialFlags[0]);

        // Leg 2 (header long-click, site 2): TYPE_TEXT leaves linear_header
        // GONE (the smali branch shows it), so reveal it on main first so
        // the long-click anchor is attached and shown like in smali mode.
        instrumentation.runOnMainSync(() -> {
            View header = fragment.getView() != null
                    ? fragment.getView().findViewById(R.id.linear_header) : null;
            assertNotNull("Linear header present in fragment view", header);
            header.setVisibility(View.VISIBLE);
        });
        instrumentation.waitForIdleSync();
        View linearLeft = pollView(R.id.linear_left, 20_000);
        assertNotNull("Linear left present", linearLeft);
        String expectedClassName = stringFieldOnMain(fragment, "className");
        AtomicReference<Boolean> longClicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> longClicked.set(linearLeft.performLongClick()));
        instrumentation.waitForIdleSync();
        assertTrue("Header long click handled", Boolean.TRUE.equals(longClicked.get()));
        String locateText = context.getString(R.string.locate);
        View headerPopup = pollPopupWithTexts(20_000, locateText);
        assertNotNull("Header popup shown", headerPopup);
        AtomicReference<Integer> headerCount = new AtomicReference<>();
        AtomicReference<Integer> headerItemId = new AtomicReference<>();
        AtomicReference<String> headerItemTitle = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(headerPopup, locateText);
            assertNotNull("Header popup list present", list);
            assertNotNull("Header popup adapter present", list.getAdapter());
            headerCount.set(list.getAdapter().getCount());
            Object item = list.getAdapter().getItem(2);
            assertTrue("Header item at position 2 is a MenuItem", item instanceof MenuItem);
            MenuItem menuItem = (MenuItem) item;
            headerItemId.set(menuItem.getItemId());
            headerItemTitle.set(menuItem.getTitle() != null
                    ? menuItem.getTitle().toString() : null);
        });
        assertEquals("Header popup item count",
                5, headerCount.get() == null ? -1 : headerCount.get().intValue());
        assertEquals("Header item at position 2 has itemId 3",
                3, headerItemId.get() == null ? -1 : headerItemId.get().intValue());
        assertEquals("Header item at position 2 title is the className field",
                expectedClassName, headerItemTitle.get());
        clickPopupRowAtPosition(headerPopup, locateText, 2);
        awaitPopupGone(10_000, locateText);
        long clipDeadline = SystemClock.uptimeMillis() + 10_000;
        String clipText = null;
        while (SystemClock.uptimeMillis() < clipDeadline) {
            clipText = clipboardText();
            if (expectedClassName != null && expectedClassName.equals(clipText)) break;
            Thread.sleep(200);
        }
        assertEquals("Header copy item puts its title on the clipboard",
                expectedClassName, clipText);
    }

    private void pollEditorReady(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                Fragment fragment = activity.getSupportFragmentManager()
                        .findFragmentById(R.id.editor_container);
                CodeEditor editor = fragment instanceof UnifiedEditorFragment unified
                        ? unified.getEditor() : null;
                ready.set(activity.getTextFileEncoding() != null && editor != null
                        && editor.getText() != null && editor.getLineCount() >= 2);
            });
            if (Boolean.TRUE.equals(ready.get())) return;
            Thread.sleep(200);
        }
        fail("Editor never became ready");
    }

    private UnifiedEditorFragment editorFragmentSnapshot() {
        AtomicReference<UnifiedEditorFragment> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            if (fragment instanceof UnifiedEditorFragment unified) found.set(unified);
        });
        return found.get();
    }

    private int cursorLineOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return -1;
        AtomicReference<Integer> line = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null && editor.getCursor() != null) {
                line.set(editor.getCursor().getLeftLine());
            }
        });
        return line.get();
    }

    private int cursorColumnOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return -1;
        AtomicReference<Integer> column = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null && editor.getCursor() != null) {
                column.set(editor.getCursor().getLeftColumn());
            }
        });
        return column.get();
    }

    private String clipboardText() {
        ClipboardManager clipboard = (ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()
                || clipboard.getPrimaryClip().getItemCount() == 0) {
            return null;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).getText();
        return text != null ? text.toString() : null;
    }

    private LineSeparator lineSeparatorOnMain() {
        UnifiedEditorFragment fragment = editorFragmentSnapshot();
        if (fragment == null) return null;
        AtomicReference<LineSeparator> separator = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            CodeEditor editor = fragment.getEditor();
            if (editor != null) separator.set(editor.getLineSeparator());
        });
        return separator.get();
    }

    private TextFileEncoding currentEncodingOnMain() {
        AtomicReference<TextFileEncoding> encoding = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> encoding.set(activity.getTextFileEncoding()));
        return encoding.get();
    }

    private String statusText(View view) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() ->
                text.set(view instanceof TextView textView ? textView.getText().toString() : null));
        return text.get();
    }

    private void restoreLf() {
        instrumentation.runOnMainSync(() -> {
            Fragment fragment = activity.getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
            if (fragment instanceof UnifiedEditorFragment unified) {
                CodeEditor editor = unified.getEditor();
                if (editor != null && editor.getLineSeparator() != LineSeparator.LF) {
                    editor.setLineSeparator(LineSeparator.LF);
                    unified.refreshStatusStrip();
                }
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void restoreEncoding(TextFileEncoding original) {
        if (original == null) return;
        instrumentation.runOnMainSync(() -> {
            TextFileEncoding current = activity.getTextFileEncoding();
            if (current != null && !current.equals(original)) {
                activity.changeTextFileEncoding(original, false);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void clickView(View view) {
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Clickable view present", view);
            view.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void selectListRow(ListView list, int position) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View row = null;
            int childIndex = position - list.getFirstVisiblePosition();
            if (childIndex >= 0 && childIndex < list.getChildCount()) {
                row = list.getChildAt(childIndex);
            }
            View viewForClick = row != null && row.isShown() ? row
                    : list.getAdapter().getView(position, null, list);
            clicked.set(list.performItemClick(viewForClick, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Row selection performed for position " + position,
                Boolean.TRUE.equals(clicked.get()));
    }

    private View pollPopupWithTexts(long timeoutMs, String... texts) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (activity != null && activity.getWindow() != null
                            && root == activity.getWindow().peekDecorView()) continue;
                    boolean all = true;
                    for (String text : texts) {
                        if (findListViewWithText(root, text) == null
                                && findText(root, text) == null) {
                            all = false;
                            break;
                        }
                    }
                    if (all) {
                        found.set(root);
                        return;
                    }
                }
            });
            if (found.get() != null) return found.get();
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void awaitPopupGone(long timeoutMs, String... texts) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollPopupWithTexts(0, texts) == null) return;
            Thread.sleep(200);
        }
        fail("Popup did not dismiss");
    }

    private static ListView findListViewWithText(View root, String text) {
        if (root instanceof ListView list && listContainsText(list, text)) return list;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ListView found = findListViewWithText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean listContainsText(ListView list, String text) {
        if (findText(list, text) != null) return true;
        if (list.getAdapter() == null) return false;
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            Object item = list.getAdapter().getItem(i);
            if (item instanceof MenuItem menuItem && menuItem.getTitle() != null
                    && text.contentEquals(menuItem.getTitle())) {
                return true;
            }
        }
        return false;
    }

    private static int positionForText(ListView list, String text) {
        for (int i = 0; i < list.getChildCount(); i++) {
            if (findText(list.getChildAt(i), text) != null) {
                return list.getFirstVisiblePosition() + i;
            }
        }
        if (list.getAdapter() != null) {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                Object item = list.getAdapter().getItem(i);
                if (item instanceof MenuItem menuItem && menuItem.getTitle() != null
                        && text.contentEquals(menuItem.getTitle())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static View rowForText(ListView list, String text) {
        int position = positionForText(list, text);
        if (position < 0) return null;
        int childIndex = position - list.getFirstVisiblePosition();
        if (childIndex >= 0 && childIndex < list.getChildCount()) {
            View row = list.getChildAt(childIndex);
            if (row != null && row.isShown()) return row;
        }
        return list.getAdapter() != null
                ? list.getAdapter().getView(position, null, list) : null;
    }

    private void clickPopupRow(View popupRoot, String text) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(popupRoot, text);
            assertNotNull("Popup list present for row: " + text, list);
            assertNotNull("Popup adapter present for row: " + text, list.getAdapter());
            int position = positionForText(list, text);
            assertTrue("Popup row present: " + text, position >= 0);
            View row = rowForText(list, text);
            assertNotNull("Popup row view present: " + text, row);
            clicked.set(list.performItemClick(row, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Popup row click handled: " + text, Boolean.TRUE.equals(clicked.get()));
    }

    private void clickPopupRowAtPosition(View popupRoot, String anchorText, int position) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(popupRoot, anchorText);
            assertNotNull("Popup list present for position click: " + position, list);
            assertNotNull("Popup adapter present for position click: " + position,
                    list.getAdapter());
            assertTrue("Popup position present: " + position,
                    position >= 0 && position < list.getAdapter().getCount());
            View row = null;
            int childIndex = position - list.getFirstVisiblePosition();
            if (childIndex >= 0 && childIndex < list.getChildCount()) {
                row = list.getChildAt(childIndex);
            }
            View viewForClick = row != null && row.isShown() ? row
                    : list.getAdapter().getView(position, null, list);
            clicked.set(list.performItemClick(viewForClick, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Popup position click handled: " + position,
                Boolean.TRUE.equals(clicked.get()));
    }

    private boolean popupItemChecked(View popupRoot, String anchorText, String itemText) {
        AtomicReference<Boolean> checked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(popupRoot, anchorText);
            assertNotNull("Popup list present for checked read: " + itemText, list);
            assertNotNull("Popup adapter present for checked read: " + itemText,
                    list.getAdapter());
            int position = positionForText(list, itemText);
            assertTrue("Popup item present: " + itemText, position >= 0);
            Object item = list.getAdapter().getItem(position);
            assertTrue("Popup item is a MenuItem: " + itemText, item instanceof MenuItem);
            checked.set(((MenuItem) item).isChecked());
        });
        return Boolean.TRUE.equals(checked.get());
    }

    private boolean[] searchFlagsOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<boolean[]> flags = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                flags.set(new boolean[]{
                        boolField(fragment, "regex"),
                        boolField(fragment, "wholeWord"),
                        boolField(fragment, "matchCase")});
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return flags.get();
    }

    private String stringFieldOnMain(Object target, String name) {
        AtomicReference<String> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                value.set(stringField(target, name));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private static boolean boolField(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.getBoolean(target);
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static String stringField(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                Object value = field.get(target);
                return value != null ? value.toString() : null;
            } catch (NoSuchFieldException ignored) {
                // walk up to the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private View pollDialogByText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (findText(root, text) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private String buttonText(View dialog, int buttonId) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            text.set(button instanceof TextView textView ? textView.getText().toString() : null);
        });
        return text.get();
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T findByType(View root, Class<T> type) {
        if (type.isInstance(root)) return type.cast(root);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findByType(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private View pollView(int viewId, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> found.set(activity.findViewById(viewId)));
            if (found.get() != null && found.get().getWidth() > 0) return found.get();
            Thread.sleep(200);
        }
        return activity.findViewById(viewId);
    }

    private void assertAtLeast48(String what, View view) {
        assertTrue(what + " width >= 48dp: " + view.getWidth(), view.getWidth() >= min48Px);
        assertTrue(what + " height >= 48dp: " + view.getHeight(), view.getHeight() >= min48Px);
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
