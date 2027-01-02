package io.github.abdu.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import io.github.abdu.ui.files.SidebarController;

public class SidebarControllerFastEnvironmentTest {

    @Test public void legacyPinHiddenKeyMovesToBookmarkKey() {
        Set<String> input = new HashSet<>(Collections.singletonList(
                "PIN\u0001" + SidebarController.FAST_ENVIRONMENT_PIN_ID));
        Set<String> out = SidebarController.normalizeHiddenItems(input);
        assertEquals(Collections.singleton(
                "BOOKMARK\u0001" + SidebarController.FAST_ENVIRONMENT_PIN_ID), out);
    }

    @Test public void otherHiddenKeysPassThrough() {
        Set<String> input = new HashSet<>(Arrays.asList(
                "BOOKMARK\u0001" + SidebarController.FAST_ENVIRONMENT_PIN_ID,
                "TOOL\u0001sqlite_editor", "settings"));
        assertEquals(input, SidebarController.normalizeHiddenItems(input));
    }

    @Test public void nullHiddenSetBecomesEmpty() {
        assertTrue(SidebarController.normalizeHiddenItems(null).isEmpty());
    }
}
