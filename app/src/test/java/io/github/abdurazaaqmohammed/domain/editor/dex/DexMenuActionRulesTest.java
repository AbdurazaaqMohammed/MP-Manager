package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexMenuActionRules;

public class DexMenuActionRulesTest {

    private final DexMenuActionRules rules = DexMenuActionRules.defaultInstance;

    // shouldUseTabScopedActions (guard at line 1168)

    @Test
    public void tabScopedActionsAllowValidTab() {
        Assert.assertTrue(rules.shouldUseTabScopedActions(true, 0, 3));
    }

    @Test
    public void tabScopedActionsRejectNegativeIndex() {
        Assert.assertFalse(rules.shouldUseTabScopedActions(true, -1, 3));
    }

    @Test
    public void tabScopedActionsRejectHiddenTabArea() {
        Assert.assertFalse(rules.shouldUseTabScopedActions(false, 0, 3));
    }

    @Test
    public void tabScopedActionsRejectIndexAtTabCount() {
        Assert.assertFalse(rules.shouldUseTabScopedActions(true, 3, 3));
    }

    @Test
    public void tabScopedActionsAllowLastTab() {
        Assert.assertTrue(rules.shouldUseTabScopedActions(true, 2, 3));
    }

    @Test
    public void tabScopedActionsRejectHiddenAreaWithNegativeIndex() {
        Assert.assertFalse(rules.shouldUseTabScopedActions(false, -1, 0));
    }

    // shouldDelegateToSuper (graph tab type 2, missing fragment)

    @Test
    public void graphTabDelegatesToSuper() {
        Assert.assertTrue(rules.shouldDelegateToSuper(2, true));
    }

    @Test
    public void graphTabWithoutFragmentDelegatesToSuper() {
        Assert.assertTrue(rules.shouldDelegateToSuper(2, false));
    }

    @Test
    public void missingFragmentDelegatesToSuper() {
        Assert.assertTrue(rules.shouldDelegateToSuper(1, false));
    }

    @Test
    public void normalTabWithFragmentStaysInEditor() {
        Assert.assertFalse(rules.shouldDelegateToSuper(1, true));
    }

    @Test
    public void zeroTypeWithFragmentStaysInEditor() {
        Assert.assertFalse(rules.shouldDelegateToSuper(0, true));
    }

    @Test
    public void graphTypeConstantMatchesGraphTab() {
        Assert.assertEquals(2, DexMenuActionRules.GRAPH_TAB_TYPE);
    }

    // nextToggleState (checkable items, lines 1274 and 1281)

    @Test
    public void toggleFlipsTrueToFalse() {
        Assert.assertFalse(rules.nextToggleState(true));
    }

    @Test
    public void toggleFlipsFalseToTrue() {
        Assert.assertTrue(rules.nextToggleState(false));
    }

    @Test
    public void doubleToggleReturnsOriginalState() {
        Assert.assertTrue(rules.nextToggleState(rules.nextToggleState(true)));
    }

    @Test
    public void doubleToggleFromFalseReturnsFalse() {
        Assert.assertFalse(rules.nextToggleState(rules.nextToggleState(false)));
    }

    @Test
    public void toggleCombinesWithTabGuard() {
        boolean wrapText = true;
        Assert.assertTrue(rules.shouldUseTabScopedActions(true, 1, 2));
        Assert.assertFalse(rules.nextToggleState(wrapText));
    }

    // canOpenClassInSmali (guard at line 1297)

    @Test
    public void smaliOpenAllowsFirstTab() {
        Assert.assertTrue(rules.canOpenClassInSmali(0, 3));
    }

    @Test
    public void smaliOpenRejectsNegativeIndex() {
        Assert.assertFalse(rules.canOpenClassInSmali(-1, 3));
    }

    @Test
    public void smaliOpenRejectsIndexAtTabCount() {
        Assert.assertFalse(rules.canOpenClassInSmali(3, 3));
    }

    @Test
    public void smaliOpenAllowsLastTab() {
        Assert.assertTrue(rules.canOpenClassInSmali(2, 3));
    }

    @Test
    public void smaliOpenRejectsZeroTabCount() {
        Assert.assertFalse(rules.canOpenClassInSmali(0, 0));
    }

    @Test
    public void smaliOpenCombinesWithTabGuard() {
        Assert.assertTrue(rules.canOpenClassInSmali(1, 4));
        Assert.assertTrue(rules.shouldUseTabScopedActions(true, 1, 4));
    }

    // nextEditorTitle (title format, lines 1149-1152)

    @Test
    public void javaModeTitleShowsModeLabel() {
        Assert.assertEquals("Editor [Java]", rules.nextEditorTitle("Editor", "Java", true));
    }

    @Test
    public void nonJavaTitleKeepsBaseTitle() {
        Assert.assertEquals("Editor", rules.nextEditorTitle("Editor", "Java", false));
    }

    @Test
    public void javaModeTitleWithEmptyLabelShowsBrackets() {
        Assert.assertEquals("Editor []", rules.nextEditorTitle("Editor", "", true));
    }

    @Test
    public void javaModeTitleWithOtherLabelUsesIt() {
        Assert.assertEquals("Editor [Smali]", rules.nextEditorTitle("Editor", "Smali", true));
    }

    @Test
    public void titleCombinesWithToggleState() {
        boolean javaMode = rules.nextToggleState(false);
        Assert.assertEquals("Editor [Java]", rules.nextEditorTitle("Editor", "Java", javaMode));
    }
}
