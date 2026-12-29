package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Assert;
import org.junit.Test;

/**
 * JUnit4 tests for EditorUiStateRules using only primitive and String arguments.
 */
public class EditorUiStateRulesTest {

    private final EditorUiStateRules rules = EditorUiStateRules.defaultInstance;

    // --- isSmaliEditor ---

    @Test
    public void isSmaliEditor_true() {
        Assert.assertTrue(rules.isSmaliEditor(true));
    }

    @Test
    public void isSmaliEditor_false() {
        Assert.assertFalse(rules.isSmaliEditor(false));
    }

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

    @Test
    public void resolveSmaliScope_generationZero_hidden() {
        Assert.assertNull(rules.resolveSmaliScope(0, "anything", true));
    }

    @Test
    public void resolveSmaliScope_generationZero_notHidden() {
        Assert.assertEquals("source.smali", rules.resolveSmaliScope(0, "anything", false));
    }

    @Test
    public void resolveSmaliScope_generationOne_customScope() {
        Assert.assertEquals("custom.smali", rules.resolveSmaliScope(1, "custom.smali", true));
    }

    @Test
    public void resolveSmaliScope_generationOne_nullRequested() {
        Assert.assertNull(rules.resolveSmaliScope(1, null, false));
    }

    // --- isHeaderVisible ---

    @Test
    public void isHeaderVisible_smali() {
        Assert.assertTrue(rules.isHeaderVisible(true));
    }

    @Test
    public void isHeaderVisible_notSmali() {
        Assert.assertFalse(rules.isHeaderVisible(false));
    }

    // --- isEditorEditable ---

    @Test
    public void isEditorEditable_smali() {
        Assert.assertTrue(rules.isEditorEditable(true, 1));
    }

    @Test
    public void isEditorEditable_notSmali_java() {
        Assert.assertFalse(rules.isEditorEditable(false, 1));
    }

    @Test
    public void isEditorEditable_notSmali_default() {
        Assert.assertFalse(rules.isEditorEditable(false, 0));
    }
}
