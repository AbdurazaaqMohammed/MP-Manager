package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.editor.EditorUiStateRules;

/**
 * Behavior tests for EditorUiStateRules.
 * These tests describe the editor mode, scope, and read-only contracts
 * that the UI layer depends on. They use only primitives and String values,
 * so the same rules run on the JVM without Android or fragment state.
 */
public class EditorUiStateRulesBehaviorTest {

    private final EditorUiStateRules rules = EditorUiStateRules.defaultInstance;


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



}