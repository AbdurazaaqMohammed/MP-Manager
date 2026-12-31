package io.github.abdurazaaqmohammed.data.prefs;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;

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
        List<BottomBarItem> defaults = SelectionBarItems.defaults();
        assertEquals(5, defaults.size());
        assertEquals("sel:select_all", defaults.get(0).rawValue());
        assertEquals("sel:invert", defaults.get(1).rawValue());
        assertEquals("sel:exit", defaults.get(2).rawValue());
        assertEquals("sel:same_type", defaults.get(3).rawValue());
        assertEquals("sel:help", defaults.get(4).rawValue());
        assertTrue(SelectionBarItems.isDefault(defaults));

        List<BottomBarItem> withoutExit = SelectionBarItems.parse("sel:select_all|sel:invert|file:copy");
        assertEquals(3, withoutExit.size());
        assertEquals(new BottomBarItem(BottomBarKind.SEL, "select_all"), withoutExit.get(0));
        assertEquals(new BottomBarItem(BottomBarKind.SEL, "invert"), withoutExit.get(1));
        assertEquals(new BottomBarItem(BottomBarKind.FILE, "copy"), withoutExit.get(2));
        assertFalse(SelectionBarItems.isDefault(withoutExit));

        List<BottomBarItem> singleItem = SelectionBarItems.parse("file:delete");
        assertEquals(1, singleItem.size());
        assertEquals(new BottomBarItem(BottomBarKind.FILE, "delete"), singleItem.get(0));
    }

    @Test
    public void selectionBarItems_allowsUpToTenValidAndRejectsNormalKinds() {
        List<BottomBarItem> tenItems = new ArrayList<>();
        for (String id : BottomBarItemRules.SELECTION_ACTION_IDS) {
            tenItems.add(new BottomBarItem(BottomBarKind.SEL, id));
        }
        for (int i = 0; i < 5; i++) {
            tenItems.add(new BottomBarItem(BottomBarKind.FILE, BottomBarItemRules.FILE_ACTION_IDS.get(i)));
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

        List<BottomBarItem> mixedDirty = Arrays.asList(
                null,
                new BottomBarItem(BottomBarKind.NAV, "back"),
                new BottomBarItem(BottomBarKind.RIGHT, "filter"),
                new BottomBarItem(BottomBarKind.FILE, "copy"),
                new BottomBarItem(BottomBarKind.FILE, "copy"),
                new BottomBarItem(BottomBarKind.SEL, "select_all")
        );
        assertEquals("file:copy|sel:select_all", SelectionBarItems.serialize(mixedDirty));
        assertEquals(SelectionBarItems.serialize(SelectionBarItems.defaults()),
                SelectionBarItems.serialize(Collections.emptyList()));
    }

    @Test
    public void barKindFiltering_andLegacyResetPrompt() {
        assertTrue(BottomBarItemRules.defaultInstance.isAllowedInNormalBar(BottomBarKind.NAV));
        assertTrue(BottomBarItemRules.defaultInstance.isAllowedInNormalBar(BottomBarKind.RIGHT));
        assertTrue(BottomBarItemRules.defaultInstance.isAllowedInNormalBar(BottomBarKind.LEFT));
        assertFalse(BottomBarItemRules.defaultInstance.isAllowedInNormalBar(BottomBarKind.FILE));
        assertFalse(BottomBarItemRules.defaultInstance.isAllowedInNormalBar(BottomBarKind.SEL));

        assertTrue(BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(BottomBarKind.SEL));
        assertTrue(BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(BottomBarKind.FILE));
        assertFalse(BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(BottomBarKind.NAV));
        assertFalse(BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(BottomBarKind.RIGHT));
        assertFalse(BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(BottomBarKind.LEFT));

        assertTrue(BottomBarItemRules.defaultInstance.isKnownSelectionAction("same_type"));
        assertFalse(BottomBarItemRules.defaultInstance.isKnownSelectionAction("copy"));
        assertFalse(BottomBarItemRules.defaultInstance.isKnownSelectionAction(null));

        assertFalse(BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(false, false, false));
        assertFalse(BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(true, true, true));
        assertTrue(BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(false, true, false));
        assertTrue(BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(false, false, true));
    }

    @Test
    public void shortcuts_prefKeysAndSelectionTargetEncoding() {
        assertEquals(
                BottomBarButtonId.BACK.prefKey,
                BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(new BottomBarItem(BottomBarKind.NAV, "back"))
        );
        assertEquals(
                BottomBarShortcutRules.DYNAMIC_NORMAL_PREFIX + "right:filter",
                BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(new BottomBarItem(BottomBarKind.RIGHT, "filter"))
        );
        assertEquals(
                BottomBarShortcutRules.DYNAMIC_NORMAL_PREFIX + "left:tool:editor",
                BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(new BottomBarItem(BottomBarKind.LEFT, "tool:editor"))
        );
        assertNull(BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(null));

        assertEquals(
                BottomBarShortcutRules.SELECTION_SHORTCUT_PREFIX + "sel:select_all",
                BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(new BottomBarItem(BottomBarKind.SEL, "select_all"))
        );
        assertEquals(
                BottomBarShortcutRules.SELECTION_SHORTCUT_PREFIX + "file:copy",
                BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(new BottomBarItem(BottomBarKind.FILE, "copy"))
        );
        assertNull(BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(null));

        BottomBarItem copyTarget = new BottomBarItem(BottomBarKind.FILE, "copy");
        String encoded = BottomBarShortcutRules.defaultInstance.encodeSelectionTarget(copyTarget);
        assertEquals("file:copy", encoded);
        assertEquals(copyTarget, BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(encoded));

        BottomBarItem selTarget = new BottomBarItem(BottomBarKind.SEL, "invert");
        assertEquals(selTarget, BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(" sel:invert "));

        assertNull(BottomBarShortcutRules.defaultInstance.encodeSelectionTarget(new BottomBarItem(BottomBarKind.NAV, "back")));
        assertNull(BottomBarShortcutRules.defaultInstance.encodeSelectionTarget(new BottomBarItem(BottomBarKind.RIGHT, "filter")));
        assertNull(BottomBarShortcutRules.defaultInstance.decodeSelectionTarget("nav:back"));
        assertNull(BottomBarShortcutRules.defaultInstance.decodeSelectionTarget("right:filter"));
        assertNull(BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(""));
        assertNull(BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(null));
    }
}
