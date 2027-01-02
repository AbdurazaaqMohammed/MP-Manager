package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.editor.EditorUiStateRules;

/**
 * JUnit4 tests for EditorUiStateRules using only primitive and String arguments.
 */
public class EditorUiStateRulesTest {

    private final EditorUiStateRules rules = EditorUiStateRules.defaultInstance;

    // --- isSmaliEditor ---



    // --- isJavaEditor ---

    @Test
    public void isJavaEditor_type1() {
        Assert.assertTrue(rules.isJavaEditor(1));
    }

    @Test
    public void isJavaEditor_type0() {
        Assert.assertFalse(rules.isJavaEditor(0));
    }

    @Test
    public void isJavaEditor_type2() {
        Assert.assertFalse(rules.isJavaEditor(2));
    }

    // --- hasSmaliScope ---

    @Test
    public void hasSmaliScope_smali_string() {
        Assert.assertTrue(rules.hasSmaliScope("source.smali"));
    }

    @Test
    public void hasSmaliScope_null() {
        Assert.assertFalse(rules.hasSmaliScope(null));
    }

    @Test
    public void hasSmaliScope_java_string() {
        Assert.assertFalse(rules.hasSmaliScope("source.java"));
    }

    @Test
    public void hasSmaliScope_empty() {
        Assert.assertFalse(rules.hasSmaliScope(""));
    }

    // --- resolveSmaliScope ---





    // --- isHeaderVisible ---



    // --- isEditorEditable ---



}
