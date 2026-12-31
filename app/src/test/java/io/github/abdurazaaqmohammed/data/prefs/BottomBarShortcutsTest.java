package io.github.abdurazaaqmohammed.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;

public class BottomBarShortcutsTest {

    @Test
    public void buttonIdsHaveUniquePrefKeysAndRoundTrip() {
        Set<String> keys = new HashSet<>();
        for (BottomBarButtonId id : BottomBarButtonId.values()) {
            assertTrue("Duplicate prefKey: " + id.prefKey, keys.add(id.prefKey));
            assertEquals(id, BottomBarButtonId.fromPrefKey(id.prefKey));
        }
        assertEquals(5, keys.size());
        assertNull(BottomBarButtonId.fromPrefKey(null));
        assertNull(BottomBarButtonId.fromPrefKey("unknown_key"));
    }

    @Test
    public void categoriesContainOnlyDefaultRightAndLeftMenus() {
        Set<String> prefixes = new HashSet<>();
        for (BottomBarShortcutCategory c : BottomBarShortcutCategory.values()) {
            if (c == BottomBarShortcutCategory.DEFAULT) {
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
        String r = BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.RIGHT_MENU, "filter");
        assertEquals("right:filter", r);
        BottomBarShortcutTarget rt = BottomBarShortcutRules.defaultInstance.decode(r);
        assertTrue(rt.isCustom());
        assertEquals(BottomBarShortcutCategory.RIGHT_MENU, rt.category());
        assertEquals("filter", rt.payload());

        String l = BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.LEFT_MENU, "tool:recycle_bin");
        assertEquals("left:tool:recycle_bin", l);
        BottomBarShortcutTarget lt = BottomBarShortcutRules.defaultInstance.decode(l);
        assertTrue(lt.isCustom());
        assertEquals(BottomBarShortcutCategory.LEFT_MENU, lt.category());
        assertEquals("tool:recycle_bin", lt.payload());
    }

    @Test
    public void decodeHandlesDefaultsRemovedCategoriesAndMalformedInputs() {
        assertNull(BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.DEFAULT, "filter"));
        assertNull(BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.RIGHT_MENU, null));
        assertNull(BottomBarShortcutRules.defaultInstance.encode(BottomBarShortcutCategory.RIGHT_MENU, "   "));
        assertNull(BottomBarShortcutRules.defaultInstance.encode(null, "filter"));

        assertFalse(BottomBarShortcutRules.defaultInstance.decode(null).isCustom());
        assertFalse(BottomBarShortcutRules.defaultInstance.decode("").isCustom());
        assertFalse(BottomBarShortcutRules.defaultInstance.decode("right:").isCustom());
        assertFalse(BottomBarShortcutRules.defaultInstance.decode("file:compress").isCustom());
        assertFalse(BottomBarShortcutRules.defaultInstance.decode("open:hex").isCustom());
        assertFalse(BottomBarShortcutRules.defaultInstance.decode("unknown:foo").isCustom());
        assertEquals(BottomBarShortcutCategory.DEFAULT, BottomBarShortcutRules.defaultInstance.decode("file:copy").category());
    }

    @Test
    public void leftPrefixStrippingHandlesStorageBookmarksPinsAndTools() {
        assertEquals("command_shell", BottomBarShortcutRules.defaultInstance.stripLeftPrefix(
                "tool:command_shell", BottomBarShortcutRules.LEFT_TOOL_PREFIX));
        assertEquals("/storage/emulated/0", BottomBarShortcutRules.defaultInstance.stripLeftPrefix(
                "storage:/storage/emulated/0", BottomBarShortcutRules.LEFT_STORAGE_PREFIX));
        assertEquals("/sdcard/Download", BottomBarShortcutRules.defaultInstance.stripLeftPrefix(
                "bookmark:/sdcard/Download", BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX));
        assertEquals("smb:nas", BottomBarShortcutRules.defaultInstance.stripLeftPrefix(
                "pin:smb:nas", BottomBarShortcutRules.LEFT_PIN_PREFIX));

        assertNull(BottomBarShortcutRules.defaultInstance.stripLeftPrefix("tool:", BottomBarShortcutRules.LEFT_TOOL_PREFIX));
        assertNull(BottomBarShortcutRules.defaultInstance.stripLeftPrefix("storage:/sdcard", BottomBarShortcutRules.LEFT_TOOL_PREFIX));
        assertNull(BottomBarShortcutRules.defaultInstance.stripLeftPrefix(null, BottomBarShortcutRules.LEFT_TOOL_PREFIX));
    }

    @Test
    public void matchesFilterCombinesCategoryAndQueryForEnglishAndArabic() {
        assertTrue(BottomBarShortcutRules.defaultInstance.matchesFilter(
                BottomBarShortcutCategory.LEFT_MENU, null, "Command Shell", "Tools", ""));
        assertTrue(BottomBarShortcutRules.defaultInstance.matchesFilter(
                BottomBarShortcutCategory.LEFT_MENU, BottomBarShortcutCategory.DEFAULT, "Command Shell", "Tools", "shell"));
        assertTrue(BottomBarShortcutRules.defaultInstance.matchesFilter(
                BottomBarShortcutCategory.RIGHT_MENU, BottomBarShortcutCategory.RIGHT_MENU, "تصفية", "القائمة اليمين", "تصفي"));
        assertFalse(BottomBarShortcutRules.defaultInstance.matchesFilter(
                BottomBarShortcutCategory.LEFT_MENU, BottomBarShortcutCategory.RIGHT_MENU, "Command Shell", "Tools", "shell"));
        assertFalse(BottomBarShortcutRules.defaultInstance.matchesFilter(
                BottomBarShortcutCategory.RIGHT_MENU, BottomBarShortcutCategory.RIGHT_MENU, null, null, "xyz"));
        assertFalse(BottomBarShortcutRules.defaultInstance.matchesFilter(
                null, BottomBarShortcutCategory.RIGHT_MENU, "Filter", null, ""));
    }

    @Test
    public void expandDrawerPayloadsRoundTripCleanly() {
        String rightExpand = BottomBarShortcutRules.defaultInstance.encode(
                BottomBarShortcutCategory.RIGHT_MENU, BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD);
        assertEquals("right:expand_right_menu", rightExpand);
        BottomBarShortcutTarget rTarget = BottomBarShortcutRules.defaultInstance.decode(rightExpand);
        assertTrue(rTarget.isCustom());
        assertEquals(BottomBarShortcutCategory.RIGHT_MENU, rTarget.category());
        assertEquals(BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD, rTarget.payload());

        String leftExpand = BottomBarShortcutRules.defaultInstance.encode(
                BottomBarShortcutCategory.LEFT_MENU, BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD);
        assertEquals("left:expand_left_menu", leftExpand);
        BottomBarShortcutTarget lTarget = BottomBarShortcutRules.defaultInstance.decode(leftExpand);
        assertTrue(lTarget.isCustom());
        assertEquals(BottomBarShortcutCategory.LEFT_MENU, lTarget.category());
        assertEquals(BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD, lTarget.payload());
    }
}
