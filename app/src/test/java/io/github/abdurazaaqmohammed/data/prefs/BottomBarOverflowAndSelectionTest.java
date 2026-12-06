package io.github.abdurazaaqmohammed.data.prefs;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Kind;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Pure-Java unit tests for overflow layout modes, independent selection-bar items,
 * normal/selection bar filtering rules, v2 reset prompt gating, and per-item shortcut keys.
 */
public class BottomBarOverflowAndSelectionTest {

    @Test
    public void overflowMode_parsesSafelyAndComputesRowMath() {
        assertEquals(BottomBarOverflowMode.SCROLL, BottomBarOverflowMode.fromRaw(null));
        assertEquals(BottomBarOverflowMode.SCROLL, BottomBarOverflowMode.fromRaw(""));
        assertEquals(BottomBarOverflowMode.SCROLL, BottomBarOverflowMode.fromRaw("unknown"));
        assertEquals(BottomBarOverflowMode.TWO_ROWS, BottomBarOverflowMode.fromRaw("two_rows"));
        assertEquals(BottomBarOverflowMode.SHRINK, BottomBarOverflowMode.fromRaw(" shrink "));

        assertFalse(BottomBarOverflowMode.SCROLL.usesTwoRows(10));
        assertFalse(BottomBarOverflowMode.SHRINK.usesTwoRows(10));
        assertFalse(BottomBarOverflowMode.TWO_ROWS.usesTwoRows(5));
        assertTrue(BottomBarOverflowMode.TWO_ROWS.usesTwoRows(6));
        assertTrue(BottomBarOverflowMode.TWO_ROWS.usesTwoRows(10));

        assertEquals(0, BottomBarOverflowMode.TWO_ROWS.bottomRowCount(0));
        assertEquals(4, BottomBarOverflowMode.TWO_ROWS.bottomRowCount(4));
        assertEquals(5, BottomBarOverflowMode.TWO_ROWS.bottomRowCount(8));
        assertEquals(8, BottomBarOverflowMode.SCROLL.bottomRowCount(8));
        assertEquals(8, BottomBarOverflowMode.SHRINK.bottomRowCount(8));

        assertEquals(200, BottomBarOverflowMode.SCROLL.cellWidthPx(1000, 8, 200, 80));
        assertEquals(125, BottomBarOverflowMode.SHRINK.cellWidthPx(1000, 8, 200, 80));
        assertEquals(80, BottomBarOverflowMode.SHRINK.cellWidthPx(500, 10, 200, 80));
        assertEquals(200, BottomBarOverflowMode.TWO_ROWS.cellWidthPx(1000, 5, 200, 80));
    }

    @Test
    public void selectionBarItems_defaultsAndAllowsDeletingExit() {
        List<Item> defaults = SelectionBarItems.defaults();
        assertEquals(5, defaults.size());
        assertEquals("sel:select_all", defaults.get(0).rawValue());
        assertEquals("sel:invert", defaults.get(1).rawValue());
        assertEquals("sel:exit", defaults.get(2).rawValue());
        assertEquals("sel:same_type", defaults.get(3).rawValue());
        assertEquals("sel:help", defaults.get(4).rawValue());
        assertTrue(SelectionBarItems.isDefault(defaults));

        List<Item> withoutExit = SelectionBarItems.parse("sel:select_all|sel:invert|file:copy");
        assertEquals(3, withoutExit.size());
        assertEquals(new Item(Kind.SEL, "select_all"), withoutExit.get(0));
        assertEquals(new Item(Kind.SEL, "invert"), withoutExit.get(1));
        assertEquals(new Item(Kind.FILE, "copy"), withoutExit.get(2));
        assertFalse(SelectionBarItems.isDefault(withoutExit));

        List<Item> singleItem = SelectionBarItems.parse("file:delete");
        assertEquals(1, singleItem.size());
        assertEquals(new Item(Kind.FILE, "delete"), singleItem.get(0));
    }

    @Test
    public void selectionBarItems_allowsUpToTenValidAndRejectsNormalKinds() {
        List<Item> tenItems = new ArrayList<>();
        for (String id : BottomBarItems.SELECTION_ACTION_IDS) {
            tenItems.add(new Item(Kind.SEL, id));
        }
        for (int i = 0; i < 5; i++) {
            tenItems.add(new Item(Kind.FILE, BottomBarItems.FILE_ACTION_IDS.get(i)));
        }
        String raw = SelectionBarItems.serialize(tenItems);
        assertEquals(tenItems, SelectionBarItems.parse(raw));

        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse(null));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("   "));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("nav:back|sel:invert"));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("right:filter|sel:invert"));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("left:tool:editor|sel:invert"));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("sel:unknown|sel:invert"));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("file:unknown|sel:invert"));
        assertEquals(SelectionBarItems.defaults(), SelectionBarItems.parse("sel:invert|sel:invert"));

        List<Item> mixedDirty = Arrays.asList(
                null,
                new Item(Kind.NAV, "back"),
                new Item(Kind.RIGHT, "filter"),
                new Item(Kind.FILE, "copy"),
                new Item(Kind.FILE, "copy"),
                new Item(Kind.SEL, "select_all")
        );
        assertEquals("file:copy|sel:select_all", SelectionBarItems.serialize(mixedDirty));
        assertEquals(SelectionBarItems.serialize(SelectionBarItems.defaults()),
                SelectionBarItems.serialize(Collections.emptyList()));
    }

    @Test
    public void barKindFiltering_andLegacyResetPrompt() {
        assertTrue(BottomBarItems.isAllowedInNormalBar(Kind.NAV));
        assertTrue(BottomBarItems.isAllowedInNormalBar(Kind.RIGHT));
        assertTrue(BottomBarItems.isAllowedInNormalBar(Kind.LEFT));
        assertFalse(BottomBarItems.isAllowedInNormalBar(Kind.FILE));
        assertFalse(BottomBarItems.isAllowedInNormalBar(Kind.SEL));

        assertTrue(BottomBarItems.isAllowedInSelectionBar(Kind.SEL));
        assertTrue(BottomBarItems.isAllowedInSelectionBar(Kind.FILE));
        assertFalse(BottomBarItems.isAllowedInSelectionBar(Kind.NAV));
        assertFalse(BottomBarItems.isAllowedInSelectionBar(Kind.RIGHT));
        assertFalse(BottomBarItems.isAllowedInSelectionBar(Kind.LEFT));

        assertTrue(BottomBarItems.isKnownSelectionAction("same_type"));
        assertFalse(BottomBarItems.isKnownSelectionAction("copy"));
        assertFalse(BottomBarItems.isKnownSelectionAction(null));

        assertFalse(BottomBarItems.needsLegacyResetPrompt(false, false, false));
        assertFalse(BottomBarItems.needsLegacyResetPrompt(true, true, true));
        assertTrue(BottomBarItems.needsLegacyResetPrompt(false, true, false));
        assertTrue(BottomBarItems.needsLegacyResetPrompt(false, false, true));
    }

    @Test
    public void shortcuts_prefKeysAndSelectionTargetEncoding() {
        assertEquals(
                BottomBarShortcuts.ButtonId.BACK.prefKey,
                BottomBarShortcuts.prefKeyForNormalItem(new Item(Kind.NAV, "back"))
        );
        assertEquals(
                BottomBarShortcuts.DYNAMIC_NORMAL_PREFIX + "right:filter",
                BottomBarShortcuts.prefKeyForNormalItem(new Item(Kind.RIGHT, "filter"))
        );
        assertEquals(
                BottomBarShortcuts.DYNAMIC_NORMAL_PREFIX + "left:tool:editor",
                BottomBarShortcuts.prefKeyForNormalItem(new Item(Kind.LEFT, "tool:editor"))
        );
        assertNull(BottomBarShortcuts.prefKeyForNormalItem(null));

        assertEquals(
                BottomBarShortcuts.SELECTION_SHORTCUT_PREFIX + "sel:select_all",
                BottomBarShortcuts.prefKeyForSelectionItem(new Item(Kind.SEL, "select_all"))
        );
        assertEquals(
                BottomBarShortcuts.SELECTION_SHORTCUT_PREFIX + "file:copy",
                BottomBarShortcuts.prefKeyForSelectionItem(new Item(Kind.FILE, "copy"))
        );
        assertNull(BottomBarShortcuts.prefKeyForSelectionItem(null));

        Item copyTarget = new Item(Kind.FILE, "copy");
        String encoded = BottomBarShortcuts.encodeSelectionTarget(copyTarget);
        assertEquals("file:copy", encoded);
        assertEquals(copyTarget, BottomBarShortcuts.decodeSelectionTarget(encoded));

        Item selTarget = new Item(Kind.SEL, "invert");
        assertEquals(selTarget, BottomBarShortcuts.decodeSelectionTarget(" sel:invert "));

        assertNull(BottomBarShortcuts.encodeSelectionTarget(new Item(Kind.NAV, "back")));
        assertNull(BottomBarShortcuts.encodeSelectionTarget(new Item(Kind.RIGHT, "filter")));
        assertNull(BottomBarShortcuts.decodeSelectionTarget("nav:back"));
        assertNull(BottomBarShortcuts.decodeSelectionTarget("right:filter"));
        assertNull(BottomBarShortcuts.decodeSelectionTarget(""));
        assertNull(BottomBarShortcuts.decodeSelectionTarget(null));
    }
}
