package io.github.abdurazaaqmohammed.util.misc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;

public class EditorTasksInstrumentedTest {
    private Context context;
    private SharedPreferences preferences;
    private boolean hadOriginalValue;
    private boolean originalValue;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        preferences = PreferenceManager.getDefaultSharedPreferences(context);
        hadOriginalValue = preferences.contains(UiPrefs.MULTI_WINDOW_KEY);
        originalValue = preferences.getBoolean(UiPrefs.MULTI_WINDOW_KEY, false);
        UiPrefs.setMultiWindow(context, false);
    }

    @After public void tearDown() {
        SharedPreferences.Editor editor = preferences.edit();
        if (hadOriginalValue) editor.putBoolean(UiPrefs.MULTI_WINDOW_KEY, originalValue);
        else editor.remove(UiPrefs.MULTI_WINDOW_KEY);
        editor.commit();
    }

    @Test public void applyTaskFlagsUsesMutuallyExclusiveModes() {
        assertFalse(EditorTasks.showEditorTasksInRecents(context));
        Intent hidden = new Intent();
        hidden.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_DOCUMENT
                | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS);

        EditorTasks.applyTaskFlags(context, hidden);

        int hiddenFlags = hidden.getFlags();
        assertTrue((hiddenFlags & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
        assertTrue((hiddenFlags & Intent.FLAG_ACTIVITY_MULTIPLE_TASK) != 0);
        assertTrue((hiddenFlags & Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS) != 0);
        assertEquals(0, hiddenFlags & (Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS));

        UiPrefs.setMultiWindow(context, true);
        assertTrue(EditorTasks.showEditorTasksInRecents(context));
        Intent visible = new Intent();
        visible.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);

        EditorTasks.applyTaskFlags(context, visible);

        int visibleFlags = visible.getFlags();
        assertTrue((visibleFlags & Intent.FLAG_ACTIVITY_NEW_DOCUMENT) != 0);
        assertTrue((visibleFlags & Intent.FLAG_ACTIVITY_MULTIPLE_TASK) != 0);
        assertTrue((visibleFlags & Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS) != 0);
        assertEquals(0, visibleFlags & (Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    @Test public void applySingleTaskFlagsClearsIndependentDocumentFlags() {
        Intent intent = new Intent();
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NEW_DOCUMENT
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);

        EditorTasks.applySingleTaskFlags(intent);

        assertEquals(0, intent.getFlags() & (Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
    }
}
