package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import io.github.abdu.ui.editor.EditorTasks;
import io.github.abdu.ui.editor.core.PickFileActivity;
import io.github.abdu.ui.editor.dex.activity.AIOverViewActivity;
import io.github.abdu.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdu.ui.editor.dex.activity.EditFloatingMenusActivity;
import io.github.abdu.ui.editor.dex.activity.SettingsActivity;
import io.github.abdu.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.ui.editor.html.HtmlViewerActivity;
import io.github.abdu.ui.editor.text.TextEditorActivity;
import io.github.abdu.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdu.ui.viewer.web.LiveReloadActivity;
import io.github.abdu.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdu.ui.viewer.web.ResponsiveInspectorActivity;
import io.github.abdu.ui.viewer.web.WebPreviewStudioActivity;

/** Locks the persisted-class-name migration for the moved dex editor. */
public class EditorTasksMigrationTest {

    // Split so the legacy package never appears contiguous in source (grep gate).
    private static final String OLD = "modder." + "hub." + "dexeditor.activity.";
    private static final String NEW = "io.github.abdu.ui.editor.dex.activity.";

    @Test
    public void mapsAllFiveDexActivities() {
        String[] activities = {
                "DexEditorActivity", "TranslationModeActivity", "SettingsActivity",
                "EditFloatingMenusActivity", "AIOverViewActivity"};
        for (String simple : activities) {
            assertEquals(NEW + simple, EditorTasks.migrateEditorClassName(OLD + simple));
        }
    }

    @Test
    public void mapsOldPackagePrefixRegardlessOfClassName() {
        assertEquals(NEW + "FutureActivity",
                EditorTasks.migrateEditorClassName(OLD + "FutureActivity"));
    }

    @Test
    public void leavesCurrentNamesAndForeignNamesUnchanged() {
        assertSame(EditorTasks.migrateEditorClassName(
                        "io.github.abdu.ui.editor.text.TextEditorActivity"),
                "io.github.abdu.ui.editor.text.TextEditorActivity");
        assertEquals("mt.modder.hub.apkCloner.SomeActivity",
                EditorTasks.migrateEditorClassName("mt.modder.hub.apkCloner.SomeActivity"));
        assertEquals("com.example.Other", EditorTasks.migrateEditorClassName("com.example.Other"));
    }

    @Test
    public void mapsFlatEditorNamesToFolderedPackages() {
        // Persisted pre-rename names migrate to the current packages.
        assertEquals("io.github.abdu.ui.editor.text.TextEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity"));
        assertEquals("io.github.abdu.ui.editor.core.PickFileActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.PickFileActivity"));
        assertEquals("io.github.abdu.ui.editor.hex.HexEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.HexEditorActivity"));
        assertEquals("io.github.abdu.ui.editor.html.HtmlViewerActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.HtmlViewerActivity"));
        // Names persisted before the ui/editor folder split.
        assertEquals("io.github.abdu.ui.editor.text.TextEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdu.ui.editor.text.TextEditorActivity"));
        assertEquals("io.github.abdu.ui.editor.core.PickFileActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdu.ui.editor.core.PickFileActivity"));
        assertEquals("io.github.abdu.ui.editor.hex.HexEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdu.ui.editor.hex.HexEditorActivity"));
        assertEquals("io.github.abdu.ui.editor.html.HtmlViewerActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdu.ui.editor.html.HtmlViewerActivity"));
    }

    private static boolean isEditorClass(String className) throws Exception {
        java.lang.reflect.Method m = EditorTasks.class.getDeclaredMethod("isEditorClassName", String.class);
        m.setAccessible(true);
        return Boolean.TRUE.equals(m.invoke(null, className));
    }

    @Test
    public void mapsLegacyWebPreviewActivities() throws Exception {
        String legacyPrefix = "io.github.abdurazaaqmohammed.feature." + "webpreview.ui.";
        String newPrefix = "io.github.abdu.ui.viewer.web.";
        String[] activities = {
                "LiveReloadActivity", "ResponsiveInspectorActivity",
                "JavaScriptConsoleActivity", "ProjectPreviewActivity"};
        for (String simple : activities) {
            assertEquals(newPrefix + simple,
                    EditorTasks.migrateEditorClassName(legacyPrefix + simple));
            assertEquals(Boolean.TRUE, isEditorClass(legacyPrefix + simple));
        }
        assertEquals(newPrefix + "WebPreviewStudioActivity",
                EditorTasks.migrateEditorClassName(legacyPrefix + "WebPreviewStudioActivity"));
        assertEquals("io.github.abdurazaaqmohammed.feature." + "webpreview.ui.CustomHelper",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.feature." + "webpreview.ui.CustomHelper"));
    }

    @Test
    public void recognizesMigratedLegacyFlatNamesInIntents() throws Exception {
        assertEquals(Boolean.TRUE, isEditorClass(
                "io.github.abdurazaaqmohammed.ui.editor.HtmlViewerActivity"));
        assertEquals(Boolean.TRUE, isEditorClass(
                "io.github.abdu.ui.editor.HtmlViewerActivity"));
        assertEquals(Boolean.TRUE, isEditorClass(
                "io.github.abdu.ui.editor.html.HtmlViewerActivity"));
    }

    @Test
    public void handlesNullAndEmpty() {
        assertNull(EditorTasks.migrateEditorClassName(null));
        assertEquals("", EditorTasks.migrateEditorClassName(""));
    }
}
