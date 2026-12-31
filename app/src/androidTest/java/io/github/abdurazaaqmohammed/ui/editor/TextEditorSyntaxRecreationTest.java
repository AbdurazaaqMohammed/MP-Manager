package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.inputmethod.EditorInfo;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.graphics.TextRow;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.inlayHint.InlayHintProvider;
import io.github.rosemoe.sora.lang.styling.inlayHint.TextInlayHint;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.rendering.TextAdvancesCache;

/**
 * Instrumentation regression for the intermittent "XML/AndroidManifest.xml opens
 * without highlighting" bug in UnifiedEditorFragment#applySyntax.
 *
 * Two live editor paths are exercised against a real CodeEditor:
 * <ol>
 *   <li>A cold open of an XML file: the TextMate grammar must be applied and
 *   the editor must actually produce styled spans (more than the single default
 *   span per line that a plain language yields).</li>
 *   <li>The same fragment instance getting its view destroyed and recreated
 *   (detach + attach, the FragmentStateAdapter page-switch pattern): the old
 *   code deduped the re-apply against the previously requested scope and left
 *   the recreated view with no language at all.</li>
 * </ol>
 *
 * The assertions inspect the language actually attached to the editor view, its
 * TextMate delegate, and the resulting spans — a scope-only or wrapper-only
 * check would not catch the fallback-to-plain failure mode.
 */
public class TextEditorSyntaxRecreationTest {

    private static final long TIMEOUT_MS = 15000;

    private TextEditorActivity activity;
    private File xmlFile;
    private String xmlContent;

    @Before
    public void setUp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        xmlFile = new File(context.getCacheDir(), "AndroidManifest_" + System.nanoTime() + ".xml");
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        xml.append("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n");
        xml.append("    <application android:label=\"@string/app_name\">\n");
        xml.append("        <activity android:name=\".MainActivity\" />\n");
        xml.append("    </application>\n");
        xml.append("</manifest>\n");
        xmlContent = xml.toString();
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(xmlFile), StandardCharsets.UTF_8)) {
            writer.write(xmlContent);
        }
        // Start from a clean session so no restored tab races the assertions.
        sessionFile(xmlFile).delete();
    }

    @After
    public void tearDown() {
        if (activity != null) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                if (activity != null && !activity.isFinishing()) activity.finish();
            });
            activity = null;
        }
        if (xmlFile != null) {
            sessionFile(xmlFile).delete();
            //noinspection ResultOfMethodCallIgnored
            xmlFile.delete();
        }
    }

    /** Mirrors TextEditorActivity.sessionFile(): per-source hash in the app cache. */
    private static File sessionFile(File source) {
        return new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),
                "text_editor_session_" + Integer.toHexString(source.getAbsolutePath().hashCode()) + ".json");
    }

    private void launchEditor() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        Intent intent = new Intent(context, TextEditorActivity.class);
        intent.putExtra("path", xmlFile.getAbsolutePath());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        activity = (TextEditorActivity) instrumentation.startActivitySync(intent);
        assertNotNull("TextEditorActivity did not come up", activity);
    }

    /** Capture the editor, language, delegate, length, span count, final column, and widths on the UI thread. */
    private Object[] snapshot() {
        AtomicReference<Object[]> out = new AtomicReference<>(new Object[]{null, null, null, -1, 0, 0, null});
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            UnifiedEditorFragment f = findEditorFragment();
            if (f == null || f.getEditor() == null) return;
            CodeEditor editor = f.getEditor();
            Language language = editor.getEditorLanguage();
            Object delegate = language instanceof ColorPreviewLanguageWrapper wrapper ? wrapper.getDelegate() : null;
            int maxSpans = 0;
            int lines = editor.getText().getLineCount();
            for (int line = 0; line < Math.min(lines, 6); line++) {
                try {
                    List<Span> spans = editor.getSpansForLine(line);
                    if (spans != null) maxSpans = Math.max(maxSpans, spans.size());
                } catch (Exception ignored) {
                }
            }
            int end = 0;
            if (editor.isWordwrap() && editor.getLayout() != null && editor.getLayout().getRowCount() > 1) {
                end = editor.getLayout().getRowAt(editor.getLayout().getRowCount() - 1).endColumn;
            }
            var item = editor.getRenderContext().getCache().queryMeasureCache(0);
            var widths = item == null || !editor.isEditable() ? null : item.getWidths();
            out.set(new Object[]{editor, language, delegate, editor.getText().length(), maxSpans, end, widths});
        });
        return out.get();
    }

    private UnifiedEditorFragment findEditorFragment() {
        if (activity == null) return null;
        Fragment f = activity.getSupportFragmentManager().findFragmentById(R.id.editor_container);
        return f instanceof UnifiedEditorFragment ? (UnifiedEditorFragment) f : null;
    }

    private Object[] poll(PollCondition condition) throws InterruptedException {
        long deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS;
        Object[] snapshot = snapshot();
        while (!condition.matches(snapshot) && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(150);
            snapshot = snapshot();
        }
        return snapshot;
    }

    private interface PollCondition {
        boolean matches(Object[] snapshot);
    }

    private static boolean highlighted(Object[] snapshot, boolean requireText) {
        if (!(snapshot[1] instanceof ColorPreviewLanguageWrapper)) return false;
        if (!(snapshot[2] instanceof io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxLanguage)
                && !(snapshot[2] instanceof TextMateLanguage)) return false;
        if (requireText && ((Integer) snapshot[3]) <= 0) return false;
        // A plain language emits a single default span per line; XML styling
        // yields several spans per manifest line (tag, attribute names,
        // values, text).
        return ((Integer) snapshot[4]) > 1;
    }

    private static void assertHighlighted(String stage, Object[] snapshot, boolean requireText) {
        assertTrue(stage + ": editor language is " + snapshot[1]
                        + " (expected a ColorPreviewLanguageWrapper)",
                snapshot[1] instanceof ColorPreviewLanguageWrapper);
        assertTrue(stage + ": wrapper delegate is " + snapshot[2]
                        + " (expected FastSyntaxLanguage or TextMateLanguage)",
                snapshot[2] instanceof io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxLanguage
                        || snapshot[2] instanceof TextMateLanguage);
        if (requireText) {
            assertTrue(stage + ": editor text is empty (" + snapshot[3] + ")",
                    ((Integer) snapshot[3]) > 0);
        }
        assertTrue(stage + ": editor produced no styled spans (max per line: "
                        + snapshot[4] + "), syntax highlighting is absent",
                ((Integer) snapshot[4]) > 1);
    }

    @Test
    public void longJsonHighlightsAndWrapsThroughLastColumn() throws Exception {
        String text = "{\"key\":\"" + "\u4e2d\u6587\u060c\u0639\u0631\u0628\u064a ".repeat(24000) + "\",\"ok\":true}";
        openWrappedJson(text);
    }

    private CodeEditor openWrappedJson(String text) throws Exception {
        assertTrue(xmlFile.delete());
        xmlFile = new File(xmlFile.getParentFile(), "long_" + System.nanoTime() + ".json");
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(xmlFile), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
        launchEditor();
        Object[] loaded = poll(state -> state[1] instanceof ColorPreviewLanguageWrapper
                && state[2] instanceof io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxLanguage
                && (int) state[3] == text.length() && (int) state[4] >= 6 && (int) state[5] == text.length()
                && state[6] != null);
        assertTrue("JSON language: " + loaded[2], loaded[2] instanceof io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxLanguage);
        assertTrue("Missing JSON spans: " + loaded[4], (int) loaded[4] >= 6);
        org.junit.Assert.assertEquals("Final wrapped column", text.length(), loaded[5]);
        assertNotNull("Missing measured widths", loaded[6]);
        return (CodeEditor) loaded[0];
    }

    @Test
    public void wrappedBidiWidthsMatchSoraAcrossEditsAndUndo() throws Exception {
        String text = "{\"s\":\"abcde" + "\u4e2d\u6587\u060c\u0639\u0631\u0628\u064a ".repeat(2046) + "\",\"v\":0}";
        assertEquals(16387, text.length());
        CodeEditor editor = openWrappedJson(text);
        Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        InlayHintProvider hint = hints -> hints.add(new TextInlayHint(0, 8, "hint"));
        Object initial = snapshot()[6];
        inst.runOnMainSync(() -> editor.registerInlayHintProvider(hint));
        Object withHint = awaitNewWidths(text.length(), initial);
        inst.runOnMainSync(() -> {
            assertSoraWidths(editor);
            editor.unregisterInlayHintProvider(hint);
        });
        awaitNewWidths(text.length(), withHint);
        inst.runOnMainSync(() -> {
            assertSoraWidths(editor);
            var layout = editor.getLayout();
            float[] xy = layout.getCharLayoutOffset(0, 7);
            assertEquals(7, layout.getVisualPositionForLayoutOffset(xy[1], xy[0] - editor.getRowHeight() / 2f).column);
            editor.setSelection(0, 7);
            var ime = editor.onCreateInputConnection(new EditorInfo());
            assertNotNull(ime);
            assertTrue(ime.commitText("x", 1));
            assertEquals('x', editor.getText().charAt(7));
            assertSoraWidths(editor);
            editor.setSelectionRegion(0, 6, 0, 11);
            assertEquals(5, editor.getCursor().getRight() - editor.getCursor().getLeft());
        });
        inst.waitForIdleSync();
        inst.runOnMainSync(() -> {
            editor.getText().delete(0, 6, 0, 11);
            assertEquals(16383, editor.getText().length());
            assertSoraWidths(editor);
            activity.findViewById(R.id.btn_undo).performClick();
        });
        int restored = text.length() + 1;
        awaitNewWidths(restored, null);
        inst.runOnMainSync(() -> {
            assertEquals(text.substring(0, 7) + "x" + text.substring(7), editor.getText().toString());
            assertSoraWidths(editor);
        });
    }

    private Object awaitNewWidths(int length, Object previous) throws InterruptedException {
        Object[] state = poll(s -> (int) s[5] == length && s[6] != null && s[6] != previous);
        assertEquals(length, state[5]);
        assertNotNull(state[6]);
        assertTrue("Expected fresh widths after reflow", state[6] != previous);
        return state[6];
    }

    private static void assertSoraWidths(CodeEditor editor) {
        var item = editor.getRenderContext().getCache().queryMeasureCache(0);
        assertNotNull(item);
        var actual = item.getWidths();
        assertNotNull(actual);
        var text = editor.getText();
        var expected = new TextAdvancesCache(text.length() + 10);
        var rows = editor.getLayout().obtainRowIterator(0);
        var tr = new TextRow();
        var directions = text.getLineDirections(0);
        var params = editor.getRenderer().createTextRowParams();
        int end = 0;
        while (rows.hasNext()) {
            var row = rows.next();
            assertEquals(end, row.startColumn);
            tr.set(text.getLine(0), row.startColumn, row.endColumn, editor.getSpansForLine(0),
                    row.inlayHints, directions, editor.getTextPaint(), null, params);
            tr.buildMeasureCacheStep(expected);
            end = row.endColumn;
        }
        assertEquals(text.length(), end);
        tr.buildMeasureCacheTailor(expected);
        for (int i = 0; i < end; i++) {
            assertEquals(expected.getAdvanceAt(i), actual.getAdvanceAt(i), 0.01f);
        }
    }

    @Test
    public void importedTextMateGrammarHighlightsAfterBuiltInSyntax() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        String name = "soratest" + System.nanoTime();
        String scope = "source." + name;
        File grammar = new File(context.getCacheDir(), name + ".tmLanguage.json");
        try {
            try (FileOutputStream stream = new FileOutputStream(grammar)) {
                stream.write(("{\"name\":\"" + name + "\",\"scopeName\":\"" + scope
                        + "\",\"patterns\":[{\"match\":\"manifest\",\"name\":\"keyword.control\"}]}")
                        .getBytes(StandardCharsets.UTF_8));
            }
            CustomSyntaxManager.importSyntax(context, Uri.fromFile(grammar));
            launchEditor();
            assertHighlighted("built-in", poll(s -> highlighted(s, true)), true);
            instrumentation.runOnMainSync(() -> findEditorFragment().applySyntax(scope));
            Object[] custom = poll(s -> s[2] instanceof TextMateLanguage && highlighted(s, true));
            assertTrue("Custom grammar did not load: " + custom[2], custom[2] instanceof TextMateLanguage);
            assertHighlighted("custom", custom, true);
        } finally {
            CustomSyntaxManager.deleteCustomSyntax(context, scope);
            grammar.delete();
        }
    }

    @Test
    public void invisibleHintsFollowEditsAndPreserveOtherProviders() throws Exception {
        launchEditor();
        Object[] loaded = poll(s -> highlighted(s, true));
        assertHighlighted("before hints", loaded, true);
        CodeEditor editor = (CodeEditor) loaded[0];
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        InlayHintProvider other = hints -> hints.add(new TextInlayHint(0, 0, "other"));
        instrumentation.runOnMainSync(() -> {
            editor.registerInlayHintProvider(other);
            editor.getText().insert(0, 2, "\u200b");
            EditorHelper.updateInvisibleCharacters(editor, true);
            EditorHelper.updateInvisibleCharacters(editor, true);
        });
        awaitHint(editor, 2, "ZWSP");
        instrumentation.runOnMainSync(() -> {
            editor.getText().delete(0, 2, 0, 3);
            editor.getText().insert(0, 5, "\u200d");
            EditorHelper.updateInvisibleCharacters(editor, true);
        });
        awaitHint(editor, 5, "ZWJ");
        instrumentation.runOnMainSync(() -> {
            EditorHelper.updateInvisibleCharacters(editor, false);
            editor.invalidateInlayHints();
            var remaining = editor.getInlayHints().getForLine(0);
            org.junit.Assert.assertEquals(1, remaining.size());
            org.junit.Assert.assertEquals("other", ((TextInlayHint) remaining.get(0)).getText());
            editor.unregisterInlayHintProvider(other);
        });
    }

    private void awaitHint(CodeEditor editor, int column, String label) throws InterruptedException {
        long deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS;
        AtomicReference<String> actual = new AtomicReference<>();
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                var hints = editor.getInlayHints();
                if (hints == null) return;
                var line = hints.getForLine(0);
                if (line.size() == 2 && line.get(1).getColumn() == column) {
                    actual.set(((TextInlayHint) line.get(1)).getText());
                }
            });
            if (label.equals(actual.get())) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        org.junit.Assert.assertEquals(label, actual.get());
    }

    @Test
    public void xmlHighlightingAppliesOnColdOpen() throws Exception {
        launchEditor();
        Object[] snapshot = poll(s -> highlighted(s, true));
        assertHighlighted("cold open", snapshot, true);
    }

    @Test
    public void xmlHighlightingReappliesAfterViewRecreationOnSameFragment() throws Exception {
        launchEditor();
        Object[] cold = poll(s -> highlighted(s, true));
        assertHighlighted("cold open", cold, true);
        CodeEditor oldEditor = (CodeEditor) cold[0];

        // Detach and attach as SEPARATE transactions (a same-transaction
        // detach+attach is optimized away by FragmentManager and would not
        // recreate the view). onDestroyView/onCreateView then run on the SAME
        // fragment instance, the editor view (and its language) start over, and
        // the syntax must be re-applied to the new view. The old scope-only
        // dedup skipped this re-apply, leaving XML unhighlighted.
        // Allowing state loss is intentional: this is a pure view-recreation
        // operation and must not depend on whether the activity happens to be
        // past onSaveInstanceState (e.g. covered by a lock screen or another
        // instrumentation session).
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            UnifiedEditorFragment f = findEditorFragment();
            assertNotNull("editor fragment missing before view recreation", f);
            FragmentManager fm = f.getParentFragmentManager();
            fm.beginTransaction().detach(f).commitNowAllowingStateLoss();
            fm.beginTransaction().attach(f).commitNowAllowingStateLoss();
        });
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        Object[] recreated = poll(s -> s[0] != null);
        assertNotNull("editor view was not recreated after attach", recreated[0]);
        assertNotEquals("attach did not create a fresh editor view",
                oldEditor, recreated[0]);

        // The recreated editor view starts empty (this detach/attach is exactly
        // the FragmentStateAdapter page-switch situation, where the host pushes
        // the content back in). Feed the same XML and require real styled spans:
        // an empty document can only ever have the single default span per line,
        // so the span assertion below is only meaningful once text is present.
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            UnifiedEditorFragment f = findEditorFragment();
            assertNotNull(f);
            f.setText(xmlContent);
        });
        Object[] filled = poll(s -> highlighted(s, true));
        assertHighlighted("recreated view rendering", filled, true);
    }
}
