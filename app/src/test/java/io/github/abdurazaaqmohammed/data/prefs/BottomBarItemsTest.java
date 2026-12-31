package io.github.abdurazaaqmohammed.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutRules;

public class BottomBarItemsTest {

    private static final String DEFAULT_RAW =
            "nav:back|nav:forward|nav:add|nav:sync|nav:up";

    private static void assertDefault(List<BottomBarItem> items) {
        assertEquals(5, items.size());
        assertEquals(DEFAULT_RAW, BottomBarItemRules.defaultInstance.serialize(items));
        assertTrue(BottomBarItemRules.defaultInstance.isDefault(items));
    }

    @Test
    public void missingBlankAndCorruptValuesFallBackToTheClassicFive() {
        assertDefault(BottomBarItemRules.defaultInstance.parse(null));
        assertDefault(BottomBarItemRules.defaultInstance.parse(""));
        assertDefault(BottomBarItemRules.defaultInstance.parse("   "));
        assertDefault(BottomBarItemRules.defaultInstance.parse("bogus"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("nav:unknown"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("file:not_a_real_action"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("nav:back||nav:up"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("nav:back|nav:back"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("nav:back|file:copy|file:copy"));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.defaultInstance.serialize(BottomBarItemRules.defaultInstance.parse(null)));
    }

    @Test
    public void defaultsAreTheOriginalFiveInOrder() {
        List<BottomBarItem> items = BottomBarItemRules.defaultInstance.defaults();
        assertEquals(5, items.size());
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "back"), items.get(0));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "forward"), items.get(1));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "add"), items.get(2));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "sync"), items.get(3));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "up"), items.get(4));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.defaultInstance.serialize(items));
        assertTrue(BottomBarItemRules.defaultInstance.isDefault(items));
    }

    @Test
    public void validCustomListsAreKeptIncludingShorterThanFive() {
        List<BottomBarItem> two = BottomBarItemRules.defaultInstance.parse("file:copy|file:move");
        assertEquals(2, two.size());
        assertEquals(BottomBarKind.FILE, two.get(0).kind());
        assertEquals("copy", two.get(0).id());
        assertEquals("move", two.get(1).id());
        assertEquals("file:copy|file:move", BottomBarItemRules.defaultInstance.serialize(two));

        List<BottomBarItem> mixed = BottomBarItemRules.defaultInstance.parse("nav:up|file:rename|nav:back");
        assertEquals(3, mixed.size());
        assertEquals("nav:up|file:rename|nav:back", BottomBarItemRules.defaultInstance.serialize(mixed));
        assertFalse(BottomBarItemRules.defaultInstance.isDefault(mixed));

        List<BottomBarItem> single = BottomBarItemRules.defaultInstance.parse("nav:up");
        assertEquals(1, single.size());
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "up"), single.get(0));
    }

    @Test
    public void tenButtonsAreAcceptedButElevenAreCorrupt() {
        String ten = "nav:back|nav:forward|nav:add|nav:sync|nav:up"
                + "|file:copy|file:move|file:rename|file:delete|file:share";
        assertEquals(BottomBarItemRules.MAX_BUTTONS, BottomBarItemRules.defaultInstance.parse(ten).size());

        String eleven = ten + "|file:properties";
        assertDefault(BottomBarItemRules.defaultInstance.parse(eleven));
    }

    @Test
    public void serializeDropsUnknownAndDuplicateEntriesAndNeverReturnsEmpty() {
        List<BottomBarItem> messy = new ArrayList<>();
        messy.add(new BottomBarItem(BottomBarKind.NAV, "back"));
        messy.add(new BottomBarItem(BottomBarKind.NAV, "back"));
        messy.add(new BottomBarItem(BottomBarKind.FILE, "copy"));
        messy.add(new BottomBarItem(BottomBarKind.FILE, "not_real"));
        messy.add(null);
        assertEquals("nav:back|file:copy", BottomBarItemRules.defaultInstance.serialize(messy));

        assertEquals(DEFAULT_RAW, BottomBarItemRules.defaultInstance.serialize(new ArrayList<>()));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.defaultInstance.serialize(null));

        List<BottomBarItem> many = BottomBarItemRules.defaultInstance.defaults();
        for (String id : BottomBarItemRules.FILE_ACTION_IDS) {
            many.add(new BottomBarItem(BottomBarKind.FILE, id));
        }
        String capped = BottomBarItemRules.defaultInstance.serialize(many);
        assertEquals(BottomBarItemRules.MAX_BUTTONS, BottomBarItemRules.defaultInstance.parse(capped).size());
    }

    @Test
    public void navIdsRoundTripForEveryLegacyButton() {
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            String id = BottomBarItemRules.defaultInstance.navId(button);
            assertNotNull(id);
            assertEquals(button, BottomBarItemRules.defaultInstance.navButton(id));
            assertEquals(new BottomBarItem(BottomBarKind.NAV, id), BottomBarItemRules.defaultInstance.parseItem("nav:" + id));
        }
        assertNull(BottomBarItemRules.defaultInstance.navButton(null));
        assertNull(BottomBarItemRules.defaultInstance.navButton("unknown"));
        assertNull(BottomBarItemRules.defaultInstance.parseItem("nav:unknown"));
        assertNull(BottomBarItemRules.defaultInstance.parseItem(null));
    }

    @Test
    public void fileActionCatalogRejectsUnknownIds() {
        assertTrue(BottomBarItemRules.defaultInstance.isKnownFileAction("copy"));
        assertTrue(BottomBarItemRules.defaultInstance.isKnownFileAction("rename"));
        assertTrue(BottomBarItemRules.defaultInstance.isKnownFileAction("batch_install"));
        assertFalse(BottomBarItemRules.defaultInstance.isKnownFileAction("not_real"));
        assertFalse(BottomBarItemRules.defaultInstance.isKnownFileAction(null));
        assertFalse(BottomBarItemRules.defaultInstance.isKnownFileAction(""));

        for (String id : BottomBarItemRules.FILE_ACTION_IDS) {
            assertEquals(new BottomBarItem(BottomBarKind.FILE, id), BottomBarItemRules.defaultInstance.parseItem("file:" + id));
        }
    }

    @Test
    public void rightAndLeftDrawerItemsParseSerializeAndValidate() {
        BottomBarItem expandRight = BottomBarItemRules.defaultInstance.parseItem("right:expand_right_menu");
        assertEquals(new BottomBarItem(BottomBarKind.RIGHT, BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD), expandRight);
        BottomBarItem expandLeft = BottomBarItemRules.defaultInstance.parseItem("left:expand_left_menu");
        assertEquals(new BottomBarItem(BottomBarKind.LEFT, BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD), expandLeft);

        List<BottomBarItem> custom = BottomBarItemRules.defaultInstance.parse(
                "right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell");
        assertEquals(4, custom.size());
        assertEquals("right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell",
                BottomBarItemRules.defaultInstance.serialize(custom));
        assertFalse(BottomBarItemRules.defaultInstance.isDefault(custom));

        assertEquals(BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD,
                BottomBarItemRules.RIGHT_ACTION_IDS.get(0));

        assertDefault(BottomBarItemRules.defaultInstance.parse("right:unknown_right_action"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("right:"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("left:unknown_prefix"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("left:tool:"));
        assertDefault(BottomBarItemRules.defaultInstance.parse("left:"));
    }
}
