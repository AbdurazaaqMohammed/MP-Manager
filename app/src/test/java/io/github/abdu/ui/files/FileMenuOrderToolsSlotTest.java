package io.github.abdu.ui.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import io.github.abdu.ui.files.FileMenuOrder;

/**
 * Migration guarantee for existing saved menu orders: introducing the Tools
 * row must never re-order, drop, or duplicate ids a user already saved.
 */
public class FileMenuOrderToolsSlotTest {

    private static List<String> order(String... ids) {
        return new ArrayList<>(Arrays.asList(ids));
    }

    @Test
    public void toolsJoinsAfterRenameGroupPreservingUserOrder() {
        List<String> order = order("open_with", "copy", "share", "rename", "compile");
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(
                Arrays.asList("open_with", "copy", "share", "rename", "tools", "compile"),
                order);
    }

    @Test
    public void toolsFollowsLastGroupMemberWhenScattered() {
        List<String> order = order("delete", "share", "move", "copy");
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(
                Arrays.asList("delete", "share", "move", "copy", "tools"),
                order);
    }

    @Test
    public void existingToolsSlotIsKeptAndNotDuplicated() {
        List<String> order = order("copy", "tools", "rename");
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(Arrays.asList("copy", "tools", "rename"), order);
        // Idempotent across repeated loads of the same saved list.
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(Arrays.asList("copy", "tools", "rename"), order);
    }

    @Test
    public void unknownAndPluginIdsSurviveAndStayInPlace() {
        List<String> order = order("ext:com.example.act", "copy", "stale_plugin_id");
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(
                Arrays.asList("ext:com.example.act", "copy", "tools", "stale_plugin_id"),
                order);
    }

    @Test
    public void noGroupMembersPutsToolsFirstWithoutLosingIds() {
        List<String> order = order("share", "compile");
        FileMenuOrder.ensureToolsSlot(order);
        assertEquals(Arrays.asList("tools", "share", "compile"), order);
        assertTrue(order.contains(FileMenuOrder.TOOLS));
    }

    @Test
    public void defaultHiddenToolsAppliedOnceAndPreservesUserUnhides() {
        Set<String> expectedDefaults = new HashSet<>(Arrays.asList(
                FileMenuOrder.SYMLINK, FileMenuOrder.SPLIT, FileMenuOrder.MERGE_SPLIT));
        assertEquals(expectedDefaults, FileMenuOrder.defaultHiddenIds());

        Set<String> existingHidden = new HashSet<>(Arrays.asList(FileMenuOrder.HIDE));
        Set<String> initialResolved = FileMenuOrder.resolveHiddenIds(existingHidden, false);
        assertTrue(initialResolved.containsAll(expectedDefaults));
        assertTrue(initialResolved.contains(FileMenuOrder.HIDE));

        Set<String> unhiddenAfterMigration = new HashSet<>(Arrays.asList(FileMenuOrder.HIDE));
        Set<String> resolvedAfterMigration = FileMenuOrder.resolveHiddenIds(unhiddenAfterMigration, true);
        assertEquals(unhiddenAfterMigration, resolvedAfterMigration);
    }
}
