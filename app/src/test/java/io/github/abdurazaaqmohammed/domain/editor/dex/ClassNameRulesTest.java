package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.editor.dex.ClassNameRules;

public class ClassNameRulesTest {

    private final ClassNameRules rules = ClassNameRules.defaultInstance;

    // ================================================================
    // descriptorToTypeName  — original ClassTree.java lines 588,641,1114,1129
    // ================================================================

    @Test
    public void descriptorToTypeName_standardPackage() {
        // "Lcom/foo/Bar;" → substring(1, 14) = "com/foo/Bar"
        Assert.assertEquals("com/foo/Bar", rules.descriptorToTypeName("Lcom/foo/Bar;"));
    }

    @Test
    public void descriptorToTypeName_nullInput() {
        Assert.assertNull(rules.descriptorToTypeName(null));
    }

    @Test
    public void descriptorToTypeName_noPackage() {
        // "LBar;" → substring(1, 4) = "Bar"
        Assert.assertEquals("Bar", rules.descriptorToTypeName("LBar;"));
    }

    @Test
    public void descriptorToTypeName_nestedClass() {
        // "Lcom/foo/Bar$Inner;" → substring(1, 18) = "com/foo/Bar$Inner"
        Assert.assertEquals("com/foo/Bar$Inner", rules.descriptorToTypeName("Lcom/foo/Bar$Inner;"));
    }

    // ================================================================
    // typeNameToDescriptor  — original ClassTree.java lines 651,1087,1182,1209,1280
    // ================================================================

    @Test
    public void typeNameToDescriptor_standardPackage() {
        Assert.assertEquals("Lcom/foo/Bar;", rules.typeNameToDescriptor("com/foo/Bar"));
    }

    @Test
    public void typeNameToDescriptor_nullInput() {
        Assert.assertNull(rules.typeNameToDescriptor(null));
    }

    @Test
    public void typeNameToDescriptor_noPackage() {
        Assert.assertEquals("LBar;", rules.typeNameToDescriptor("Bar"));
    }

    @Test
    public void typeNameToDescriptor_nestedClass() {
        Assert.assertEquals("Lcom/foo/Bar$Inner;", rules.typeNameToDescriptor("com/foo/Bar$Inner"));
    }

    // ================================================================
    // splitPathBySlash  — original ClassTree.java lines 1852,1902,2134
    // ================================================================

    @Test
    public void splitPathBySlash_standardPackage() {
        String[] parts = rules.splitPathBySlash("com/foo/Bar");
        Assert.assertNotNull(parts);
        Assert.assertEquals(3, parts.length);
        Assert.assertEquals("com", parts[0]);
        Assert.assertEquals("foo", parts[1]);
        Assert.assertEquals("Bar", parts[2]);
    }

    @Test
    public void splitPathBySlash_nullInput() {
        Assert.assertNull(rules.splitPathBySlash(null));
    }

    @Test
    public void splitPathBySlash_noPackage() {
        String[] parts = rules.splitPathBySlash("Bar");
        Assert.assertNotNull(parts);
        Assert.assertEquals(1, parts.length);
        Assert.assertEquals("Bar", parts[0]);
    }

    @Test
    public void splitPathBySlash_nestedClass() {
        String[] parts = rules.splitPathBySlash("com/foo/Bar$Inner");
        Assert.assertNotNull(parts);
        Assert.assertEquals(3, parts.length);
        Assert.assertEquals("Bar$Inner", parts[2]);
    }

    // ================================================================
    // getSimpleNameFromPath  — original ClassTree.java lines 2156-2157
    // ================================================================

    @Test
    public void getSimpleNameFromPath_standardPackage() {
        Assert.assertEquals("Bar", rules.getSimpleNameFromPath("com/foo/Bar"));
    }

    @Test
    public void getSimpleNameFromPath_nullInput() {
        Assert.assertNull(rules.getSimpleNameFromPath(null));
    }

    @Test
    public void getSimpleNameFromPath_noPackage() {
        // no '/' present → returns the whole string
        Assert.assertEquals("Bar", rules.getSimpleNameFromPath("Bar"));
    }

    @Test
    public void getSimpleNameFromPath_nestedClass() {
        Assert.assertEquals("Bar$Inner", rules.getSimpleNameFromPath("com/foo/Bar$Inner"));
    }
}
