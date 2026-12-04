package io.github.abdurazaaqmohammed.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Kind;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;

public class BottomBarItemsTest {

    private static final String DEFAULT_RAW =
            "nav:back|nav:forward|nav:add|nav:sync|nav:up";

    private static void assertDefault(List<Item> items) {
        assertEquals(5, items.size());
        assertEquals(DEFAULT_RAW, BottomBarItems.serialize(items));
        assertTrue(BottomBarItems.isDefault(items));
    }

    @Test
    public void missingBlankAndCorruptValuesFallBackToTheClassicFive() {
        assertDefault(BottomBarItems.parse(null));
        assertDefault(BottomBarItems.parse(""));
        assertDefault(BottomBarItems.parse("   "));
        assertDefault(BottomBarItems.parse("bogus"));
        assertDefault(BottomBarItems.parse("nav:unknown"));
        assertDefault(BottomBarItems.parse("file:not_a_real_action"));
        assertDefault(BottomBarItems.parse("nav:back||nav:up"));
        assertDefault(BottomBarItems.parse("nav:back|nav:back"));
        assertDefault(BottomBarItems.parse("nav:back|file:copy|file:copy"));
        assertEquals(DEFAULT_RAW, BottomBarItems.serialize(BottomBarItems.parse(null)));
    }

    @Test
    public void defaultsAreTheOriginalFiveInOrder() {
        List<Item> items = BottomBarItems.defaults();
        assertEquals(5, items.size());
        assertEquals(new Item(Kind.NAV, "back"), items.get(0));
        assertEquals(new Item(Kind.NAV, "forward"), items.get(1));
        assertEquals(new Item(Kind.NAV, "add"), items.get(2));
        assertEquals(new Item(Kind.NAV, "sync"), items.get(3));
        assertEquals(new Item(Kind.NAV, "up"), items.get(4));
        assertEquals(DEFAULT_RAW, BottomBarItems.serialize(items));
        assertTrue(BottomBarItems.isDefault(items));
    }

    @Test
    public void validCustomListsAreKeptIncludingShorterThanFive() {
        List<Item> two = BottomBarItems.parse("file:copy|file:move");
        assertEquals(2, two.size());
        assertEquals(Kind.FILE, two.get(0).kind());
        assertEquals("copy", two.get(0).id());
        assertEquals("move", two.get(1).id());
        assertEquals("file:copy|file:move", BottomBarItems.serialize(two));

        List<Item> mixed = BottomBarItems.parse("nav:up|file:rename|nav:back");
        assertEquals(3, mixed.size());
        assertEquals("nav:up|file:rename|nav:back", BottomBarItems.serialize(mixed));
        assertFalse(BottomBarItems.isDefault(mixed));

        List<Item> single = BottomBarItems.parse("nav:up");
        assertEquals(1, single.size());
        assertEquals(new Item(Kind.NAV, "up"), single.get(0));
    }

    @Test
    public void tenButtonsAreAcceptedButElevenAreCorrupt() {
        String ten = "nav:back|nav:forward|nav:add|nav:sync|nav:up"
                + "|file:copy|file:move|file:rename|file:delete|file:share";
        assertEquals(BottomBarItems.MAX_BUTTONS, BottomBarItems.parse(ten).size());

        String eleven = ten + "|file:properties";
        assertDefault(BottomBarItems.parse(eleven));
    }

    @Test
    public void serializeDropsUnknownAndDuplicateEntriesAndNeverReturnsEmpty() {
        List<Item> messy = new ArrayList<>();
        messy.add(new Item(Kind.NAV, "back"));
        messy.add(new Item(Kind.NAV, "back"));
        messy.add(new Item(Kind.FILE, "copy"));
        messy.add(new Item(Kind.FILE, "not_real"));
        messy.add(null);
        assertEquals("nav:back|file:copy", BottomBarItems.serialize(messy));

        assertEquals(DEFAULT_RAW, BottomBarItems.serialize(new ArrayList<>()));
        assertEquals(DEFAULT_RAW, BottomBarItems.serialize(null));

        List<Item> many = BottomBarItems.defaults();
        for (String id : BottomBarItems.FILE_ACTION_IDS) {
            many.add(new Item(Kind.FILE, id));
        }
        String capped = BottomBarItems.serialize(many);
        assertEquals(BottomBarItems.MAX_BUTTONS, BottomBarItems.parse(capped).size());
    }

    @Test
    public void navIdsRoundTripForEveryLegacyButton() {
        for (ButtonId button : ButtonId.values()) {
            String id = BottomBarItems.navId(button);
            assertNotNull(id);
            assertEquals(button, BottomBarItems.navButton(id));
            assertEquals(new Item(Kind.NAV, id), BottomBarItems.parseItem("nav:" + id));
        }
        assertNull(BottomBarItems.navButton(null));
        assertNull(BottomBarItems.navButton("unknown"));
        assertNull(BottomBarItems.parseItem("nav:unknown"));
        assertNull(BottomBarItems.parseItem(null));
    }

    @Test
    public void fileActionCatalogRejectsUnknownIds() {
        assertTrue(BottomBarItems.isKnownFileAction("copy"));
        assertTrue(BottomBarItems.isKnownFileAction("rename"));
        assertTrue(BottomBarItems.isKnownFileAction("batch_install"));
        assertFalse(BottomBarItems.isKnownFileAction("not_real"));
        assertFalse(BottomBarItems.isKnownFileAction(null));
        assertFalse(BottomBarItems.isKnownFileAction(""));

        for (String id : BottomBarItems.FILE_ACTION_IDS) {
            assertEquals(new Item(Kind.FILE, id), BottomBarItems.parseItem("file:" + id));
        }
    }

    @Test
    public void rightAndLeftDrawerItemsParseSerializeAndValidate() {
        Item expandRight = BottomBarItems.parseItem("right:expand_right_menu");
        assertEquals(new Item(Kind.RIGHT, BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD), expandRight);
        Item expandLeft = BottomBarItems.parseItem("left:expand_left_menu");
        assertEquals(new Item(Kind.LEFT, BottomBarShortcuts.LEFT_EXPAND_PAYLOAD), expandLeft);

        List<Item> custom = BottomBarItems.parse(
                "right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell");
        assertEquals(4, custom.size());
        assertEquals("right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell",
                BottomBarItems.serialize(custom));
        assertFalse(BottomBarItems.isDefault(custom));

        assertEquals(BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD,
                BottomBarItems.RIGHT_ACTION_IDS.get(0));

        assertDefault(BottomBarItems.parse("right:unknown_right_action"));
        assertDefault(BottomBarItems.parse("right:"));
        assertDefault(BottomBarItems.parse("left:unknown_prefix"));
        assertDefault(BottomBarItems.parse("left:tool:"));
        assertDefault(BottomBarItems.parse("left:"));
    }
}
