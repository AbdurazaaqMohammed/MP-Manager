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
        assertEquals(DEFAULT_RAW, BottomBarItemRules.serialize(items));
        assertTrue(BottomBarItemRules.isDefault(items));
    }

    @Test
    public void missingBlankAndCorruptValuesFallBackToTheClassicFive() {
        assertDefault(BottomBarItemRules.parse(null));
        assertDefault(BottomBarItemRules.parse(""));
        assertDefault(BottomBarItemRules.parse("   "));
        assertDefault(BottomBarItemRules.parse("bogus"));
        assertDefault(BottomBarItemRules.parse("nav:unknown"));
        assertDefault(BottomBarItemRules.parse("file:not_a_real_action"));
        assertDefault(BottomBarItemRules.parse("nav:back||nav:up"));
        assertDefault(BottomBarItemRules.parse("nav:back|nav:back"));
        assertDefault(BottomBarItemRules.parse("nav:back|file:copy|file:copy"));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.serialize(BottomBarItemRules.parse(null)));
    }

    @Test
    public void defaultsAreTheOriginalFiveInOrder() {
        List<BottomBarItem> items = BottomBarItemRules.defaults();
        assertEquals(5, items.size());
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "back"), items.get(0));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "forward"), items.get(1));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "add"), items.get(2));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "sync"), items.get(3));
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "up"), items.get(4));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.serialize(items));
        assertTrue(BottomBarItemRules.isDefault(items));
    }

    @Test
    public void validCustomListsAreKeptIncludingShorterThanFive() {
        List<BottomBarItem> two = BottomBarItemRules.parse("file:copy|file:move");
        assertEquals(2, two.size());
        assertEquals(BottomBarKind.FILE, two.get(0).kind());
        assertEquals("copy", two.get(0).id());
        assertEquals("move", two.get(1).id());
        assertEquals("file:copy|file:move", BottomBarItemRules.serialize(two));

        List<BottomBarItem> mixed = BottomBarItemRules.parse("nav:up|file:rename|nav:back");
        assertEquals(3, mixed.size());
        assertEquals("nav:up|file:rename|nav:back", BottomBarItemRules.serialize(mixed));
        assertFalse(BottomBarItemRules.isDefault(mixed));

        List<BottomBarItem> single = BottomBarItemRules.parse("nav:up");
        assertEquals(1, single.size());
        assertEquals(new BottomBarItem(BottomBarKind.NAV, "up"), single.get(0));
    }

    @Test
    public void tenButtonsAreAcceptedButElevenAreCorrupt() {
        String ten = "nav:back|nav:forward|nav:add|nav:sync|nav:up"
                + "|file:copy|file:move|file:rename|file:delete|file:share";
        assertEquals(BottomBarItemRules.MAX_BUTTONS, BottomBarItemRules.parse(ten).size());

        String eleven = ten + "|file:properties";
        assertDefault(BottomBarItemRules.parse(eleven));
    }

    @Test
    public void serializeDropsUnknownAndDuplicateEntriesAndNeverReturnsEmpty() {
        List<BottomBarItem> messy = new ArrayList<>();
        messy.add(new BottomBarItem(BottomBarKind.NAV, "back"));
        messy.add(new BottomBarItem(BottomBarKind.NAV, "back"));
        messy.add(new BottomBarItem(BottomBarKind.FILE, "copy"));
        messy.add(new BottomBarItem(BottomBarKind.FILE, "not_real"));
        messy.add(null);
        assertEquals("nav:back|file:copy", BottomBarItemRules.serialize(messy));

        assertEquals(DEFAULT_RAW, BottomBarItemRules.serialize(new ArrayList<>()));
        assertEquals(DEFAULT_RAW, BottomBarItemRules.serialize(null));

        List<BottomBarItem> many = BottomBarItemRules.defaults();
        for (String id : BottomBarItemRules.FILE_ACTION_IDS) {
            many.add(new BottomBarItem(BottomBarKind.FILE, id));
        }
        String capped = BottomBarItemRules.serialize(many);
        assertEquals(BottomBarItemRules.MAX_BUTTONS, BottomBarItemRules.parse(capped).size());
    }

    @Test
    public void navIdsRoundTripForEveryLegacyButton() {
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            String id = BottomBarItemRules.navId(button);
            assertNotNull(id);
            assertEquals(button, BottomBarItemRules.navButton(id));
            assertEquals(new BottomBarItem(BottomBarKind.NAV, id), BottomBarItemRules.parseItem("nav:" + id));
        }
        assertNull(BottomBarItemRules.navButton(null));
        assertNull(BottomBarItemRules.navButton("unknown"));
        assertNull(BottomBarItemRules.parseItem("nav:unknown"));
        assertNull(BottomBarItemRules.parseItem(null));
    }

    @Test
    public void fileActionCatalogRejectsUnknownIds() {
        assertTrue(BottomBarItemRules.isKnownFileAction("copy"));
        assertTrue(BottomBarItemRules.isKnownFileAction("rename"));
        assertTrue(BottomBarItemRules.isKnownFileAction("batch_install"));
        assertFalse(BottomBarItemRules.isKnownFileAction("not_real"));
        assertFalse(BottomBarItemRules.isKnownFileAction(null));
        assertFalse(BottomBarItemRules.isKnownFileAction(""));

        for (String id : BottomBarItemRules.FILE_ACTION_IDS) {
            assertEquals(new BottomBarItem(BottomBarKind.FILE, id), BottomBarItemRules.parseItem("file:" + id));
        }
    }

    @Test
    public void rightAndLeftDrawerItemsParseSerializeAndValidate() {
        BottomBarItem expandRight = BottomBarItemRules.parseItem("right:expand_right_menu");
        assertEquals(new BottomBarItem(BottomBarKind.RIGHT, BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD), expandRight);
        BottomBarItem expandLeft = BottomBarItemRules.parseItem("left:expand_left_menu");
        assertEquals(new BottomBarItem(BottomBarKind.LEFT, BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD), expandLeft);

        List<BottomBarItem> custom = BottomBarItemRules.parse(
                "right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell");
        assertEquals(4, custom.size());
        assertEquals("right:expand_right_menu|left:expand_left_menu|right:filter|left:tool:command_shell",
                BottomBarItemRules.serialize(custom));
        assertFalse(BottomBarItemRules.isDefault(custom));

        assertEquals(BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD,
                BottomBarItemRules.RIGHT_ACTION_IDS.get(0));

        assertDefault(BottomBarItemRules.parse("right:unknown_right_action"));
        assertDefault(BottomBarItemRules.parse("right:"));
        assertDefault(BottomBarItemRules.parse("left:unknown_prefix"));
        assertDefault(BottomBarItemRules.parse("left:tool:"));
        assertDefault(BottomBarItemRules.parse("left:"));
    }
}
