package io.github.abdurazaaqmohammed.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.Category;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ShortcutTarget;

public class BottomBarShortcutsTest {

    @Test
    public void buttonIdsHaveUniquePrefKeysAndRoundTrip() {
        Set<String> keys = new HashSet<>();
        for (ButtonId id : ButtonId.values()) {
            assertTrue("Duplicate prefKey: " + id.prefKey, keys.add(id.prefKey));
            assertEquals(id, ButtonId.fromPrefKey(id.prefKey));
        }
        assertEquals(5, keys.size());
        assertNull(ButtonId.fromPrefKey(null));
        assertNull(ButtonId.fromPrefKey("unknown_key"));
    }

    @Test
    public void categoriesContainOnlyDefaultRightAndLeftMenus() {
        Set<String> prefixes = new HashSet<>();
        for (Category c : Category.values()) {
            if (c == Category.DEFAULT) {
                assertEquals("", c.prefix);
            } else {
                assertFalse(c.prefix.isEmpty());
                assertTrue("Duplicate prefix: " + c.prefix, prefixes.add(c.prefix));
            }
        }
        assertEquals(2, prefixes.size());
    }

    @Test
    public void encodeAndDecodeRoundTripRightAndLeftCategories() {
        String r = BottomBarShortcuts.encode(Category.RIGHT_MENU, "filter");
        assertEquals("right:filter", r);
        ShortcutTarget rt = BottomBarShortcuts.decode(r);
        assertTrue(rt.isCustom());
        assertEquals(Category.RIGHT_MENU, rt.category());
        assertEquals("filter", rt.payload());

        String l = BottomBarShortcuts.encode(Category.LEFT_MENU, "tool:recycle_bin");
        assertEquals("left:tool:recycle_bin", l);
        ShortcutTarget lt = BottomBarShortcuts.decode(l);
        assertTrue(lt.isCustom());
        assertEquals(Category.LEFT_MENU, lt.category());
        assertEquals("tool:recycle_bin", lt.payload());
    }

    @Test
    public void decodeHandlesDefaultsRemovedCategoriesAndMalformedInputs() {
        assertNull(BottomBarShortcuts.encode(Category.DEFAULT, "filter"));
        assertNull(BottomBarShortcuts.encode(Category.RIGHT_MENU, null));
        assertNull(BottomBarShortcuts.encode(Category.RIGHT_MENU, "   "));
        assertNull(BottomBarShortcuts.encode(null, "filter"));

        assertFalse(BottomBarShortcuts.decode(null).isCustom());
        assertFalse(BottomBarShortcuts.decode("").isCustom());
        assertFalse(BottomBarShortcuts.decode("right:").isCustom());
        assertFalse(BottomBarShortcuts.decode("file:compress").isCustom());
        assertFalse(BottomBarShortcuts.decode("open:hex").isCustom());
        assertFalse(BottomBarShortcuts.decode("unknown:foo").isCustom());
        assertEquals(Category.DEFAULT, BottomBarShortcuts.decode("file:copy").category());
    }

    @Test
    public void leftPrefixStrippingHandlesStorageBookmarksPinsAndTools() {
        assertEquals("command_shell", BottomBarShortcuts.stripLeftPrefix(
                "tool:command_shell", BottomBarShortcuts.LEFT_TOOL_PREFIX));
        assertEquals("/storage/emulated/0", BottomBarShortcuts.stripLeftPrefix(
                "storage:/storage/emulated/0", BottomBarShortcuts.LEFT_STORAGE_PREFIX));
        assertEquals("/sdcard/Download", BottomBarShortcuts.stripLeftPrefix(
                "bookmark:/sdcard/Download", BottomBarShortcuts.LEFT_BOOKMARK_PREFIX));
        assertEquals("smb:nas", BottomBarShortcuts.stripLeftPrefix(
                "pin:smb:nas", BottomBarShortcuts.LEFT_PIN_PREFIX));

        assertNull(BottomBarShortcuts.stripLeftPrefix("tool:", BottomBarShortcuts.LEFT_TOOL_PREFIX));
        assertNull(BottomBarShortcuts.stripLeftPrefix("storage:/sdcard", BottomBarShortcuts.LEFT_TOOL_PREFIX));
        assertNull(BottomBarShortcuts.stripLeftPrefix(null, BottomBarShortcuts.LEFT_TOOL_PREFIX));
    }

    @Test
    public void matchesFilterCombinesCategoryAndQueryForEnglishAndArabic() {
        assertTrue(BottomBarShortcuts.matchesFilter(
                Category.LEFT_MENU, null, "Command Shell", "Tools", ""));
        assertTrue(BottomBarShortcuts.matchesFilter(
                Category.LEFT_MENU, Category.DEFAULT, "Command Shell", "Tools", "shell"));
        assertTrue(BottomBarShortcuts.matchesFilter(
                Category.RIGHT_MENU, Category.RIGHT_MENU, "تصفية", "القائمة اليمين", "تصفي"));
        assertFalse(BottomBarShortcuts.matchesFilter(
                Category.LEFT_MENU, Category.RIGHT_MENU, "Command Shell", "Tools", "shell"));
        assertFalse(BottomBarShortcuts.matchesFilter(
                Category.RIGHT_MENU, Category.RIGHT_MENU, null, null, "xyz"));
        assertFalse(BottomBarShortcuts.matchesFilter(
                null, Category.RIGHT_MENU, "Filter", null, ""));
    }

    @Test
    public void expandDrawerPayloadsRoundTripCleanly() {
        String rightExpand = BottomBarShortcuts.encode(
                Category.RIGHT_MENU, BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD);
        assertEquals("right:expand_right_menu", rightExpand);
        ShortcutTarget rTarget = BottomBarShortcuts.decode(rightExpand);
        assertTrue(rTarget.isCustom());
        assertEquals(Category.RIGHT_MENU, rTarget.category());
        assertEquals(BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD, rTarget.payload());

        String leftExpand = BottomBarShortcuts.encode(
                Category.LEFT_MENU, BottomBarShortcuts.LEFT_EXPAND_PAYLOAD);
        assertEquals("left:expand_left_menu", leftExpand);
        ShortcutTarget lTarget = BottomBarShortcuts.decode(leftExpand);
        assertTrue(lTarget.isCustom());
        assertEquals(Category.LEFT_MENU, lTarget.category());
        assertEquals(BottomBarShortcuts.LEFT_EXPAND_PAYLOAD, lTarget.payload());
    }
}
