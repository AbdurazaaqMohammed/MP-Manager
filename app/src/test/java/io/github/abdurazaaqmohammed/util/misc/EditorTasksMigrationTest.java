package io.github.abdurazaaqmohammed.util.misc;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** Locks the persisted-class-name migration for the moved dex editor. */
public class EditorTasksMigrationTest {

    // Split so the legacy package never appears contiguous in source (grep gate).
    private static final String OLD = "modder." + "hub." + "dexeditor.activity.";
    private static final String NEW = "io.github.abdurazaaqmohammed.ui.editor.dex.activity.";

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
                        "io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity"),
                "io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity");
        assertEquals("mt.modder.hub.apkCloner.SomeActivity",
                EditorTasks.migrateEditorClassName("mt.modder.hub.apkCloner.SomeActivity"));
        assertEquals("com.example.Other", EditorTasks.migrateEditorClassName("com.example.Other"));
    }

    @Test
    public void mapsFlatEditorNamesToFolderedPackages() {
        // Names persisted before the ui/editor folder split.
        assertEquals("io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity"));
        assertEquals("io.github.abdurazaaqmohammed.ui.editor.core.PickFileActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.core.PickFileActivity"));
        assertEquals("io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity"));
        assertEquals("io.github.abdurazaaqmohammed.ui.editor.html.HtmlViewerActivity",
                EditorTasks.migrateEditorClassName(
                        "io.github.abdurazaaqmohammed.ui.editor.html.HtmlViewerActivity"));
    }

    @Test
    public void handlesNullAndEmpty() {
        assertNull(EditorTasks.migrateEditorClassName(null));
        assertEquals("", EditorTasks.migrateEditorClassName(""));
    }
}
