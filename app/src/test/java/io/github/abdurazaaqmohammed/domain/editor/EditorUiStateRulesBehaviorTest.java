package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Assert;
import org.junit.Test;

/**
 * Behavior tests for EditorUiStateRules.
 * These tests describe the editor mode, scope, and read-only contracts
 * that the UI layer depends on. They use only primitives and String values,
 * so the same rules run on the JVM without Android or fragment state.
 */
public class EditorUiStateRulesBehaviorTest {

    private final EditorUiStateRules rules = EditorUiStateRules.defaultInstance;

    /**
     * Mode and read-only contract: only smali mode makes the editor editable.
     * A java editor type never grants edit access on its own.
     */
    @Test
    public void smali_mode_is_the_only_editable_mode() {
        Assert.assertTrue(rules.isSmaliEditor(true));
        Assert.assertTrue(rules.isEditorEditable(true, 1));
        Assert.assertTrue(rules.isEditorEditable(true, 0));
        Assert.assertFalse(rules.isEditorEditable(false, 1));
        Assert.assertFalse(rules.isEditorEditable(false, 0));
        Assert.assertFalse(rules.isEditorEditable(false, 2));
    }

    /**
     * Scope contract: a scope string counts as smali only when it contains
     * the smali marker. Null, empty, and java scopes are not smali scopes.
     */
    @Test
    public void smali_scope_string_is_recognized_only_for_smali_targets() {
        Assert.assertTrue(rules.hasSmaliScope("source.smali"));
        Assert.assertTrue(rules.hasSmaliScope("res/layout/smali_main.xml"));
        Assert.assertFalse(rules.hasSmaliScope("source.java"));
        Assert.assertFalse(rules.hasSmaliScope(""));
        Assert.assertFalse(rules.hasSmaliScope(null));
    }

    /**
     * Scope resolution contract: an existing generation keeps the requested
     * scope. A first generation falls back to the default smali scope, unless
     * the built-in scope is hidden, which resolves to no scope.
     */
    @Test
    public void smali_scope_resolves_by_generation_and_hidden_flag() {
        Assert.assertEquals("custom.smali",
                rules.resolveSmaliScope(1, "custom.smali", false));
        Assert.assertEquals("custom.smali",
                rules.resolveSmaliScope(2, "custom.smali", true));
        Assert.assertNull(rules.resolveSmaliScope(1, null, false));
        Assert.assertNull(rules.resolveSmaliScope(0, "ignored", true));
        Assert.assertEquals("source.smali",
                rules.resolveSmaliScope(0, "ignored", false));
    }

    /**
     * Mode contract: the java editor is recognized only at editor type 1.
     * Other types stay in the default mode, and smali mode is a separate flag.
     */
    @Test
    public void java_editor_type_is_detected_only_at_type_one() {
        Assert.assertTrue(rules.isJavaEditor(1));
        Assert.assertFalse(rules.isJavaEditor(0));
        Assert.assertFalse(rules.isJavaEditor(2));
        Assert.assertFalse(rules.isJavaEditor(-1));
        Assert.assertTrue(rules.isSmaliEditor(true));
        Assert.assertFalse(rules.isSmaliEditor(false));
    }

    /**
     * Header and editability contract: the linear header and edit access
     * follow the same smali mode flag. Non-smali modes hide the header and
     * stay read-only, so one mode flag drives both view states.
     */
    @Test
    public void header_and_editability_follow_the_same_smali_mode() {
        Assert.assertTrue(rules.isHeaderVisible(true));
        Assert.assertFalse(rules.isHeaderVisible(false));
        Assert.assertEquals(rules.isHeaderVisible(true), rules.isSmaliEditor(true));
        Assert.assertEquals(rules.isHeaderVisible(false), rules.isSmaliEditor(false));
        Assert.assertTrue(rules.isEditorEditable(rules.isSmaliEditor(true), 1));
        Assert.assertFalse(rules.isEditorEditable(rules.isSmaliEditor(false), 1));
    }
}