package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.Assert;

public class DocumentTransformRulesTest {

    private final DocumentTransformRules rules = DocumentTransformRules.DEFAULT_INSTANCE;

    // -- isCompressMode --

    @Test
    public void testIsCompressModeTrue() {
        Assert.assertTrue("compress mode flag true should return true",
                rules.isCompressMode(true));
    }

    @Test
    public void testIsCompressModeFalse() {
        Assert.assertFalse("format mode flag false should return false",
                rules.isCompressMode(false));
    }

    // -- computeIndentLength --

    @Test
    public void testComputeIndentLengthCompress() {
        Assert.assertEquals("compress mode must yield zero indent",
                0, rules.computeIndentLength(true, 4));
    }

    @Test
    public void testComputeIndentLengthFormat() {
        Assert.assertEquals("format mode must yield configured tab size",
                8, rules.computeIndentLength(false, 8));
    }

    @Test
    public void testComputeIndentLengthFormatZero() {
        Assert.assertEquals("format mode with zero tab size yields zero",
                0, rules.computeIndentLength(false, 0));
    }

    // -- resolveName --

    @Test
    public void testResolveNameFileName() {
        Assert.assertEquals("file name should be returned when present",
                "Main.java", rules.resolveName("Main.java", "Title"));
    }

    @Test
    public void testResolveNameTitleFallback() {
        Assert.assertEquals("title used when file name is null",
                "untitled", rules.resolveName(null, "untitled"));
    }

    @Test
    public void testResolveNameBothNull() {
        Assert.assertEquals("both null yields unknown",
                "unknown", rules.resolveName(null, null));
    }

    @Test
    public void testResolveNameEmptyFileName() {
        Assert.assertEquals("empty file name falls back to title",
                "backup", rules.resolveName("", "backup"));
    }

    // -- buildIndent --

    @Test
    public void testBuildIndentFourSpaces() {
        String indent = rules.buildIndent(4);
        Assert.assertEquals("four spaces expected", 4, indent.length());
        Assert.assertEquals("all spaces", "    ", indent);
    }

    @Test
    public void testBuildIndentZero() {
        Assert.assertEquals("zero length yields empty string",
                "", rules.buildIndent(0));
    }

    // -- isEmptyCode --

    @Test
    public void testIsEmptyCodeNull() {
        Assert.assertTrue("null code is empty",
                rules.isEmptyCode(null));
    }

    @Test
    public void testIsEmptyCodeNonEmpty() {
        Assert.assertFalse("non-empty code is not empty",
                rules.isEmptyCode("hello"));
    }

    @Test
    public void testIsEmptyCodeEmptyString() {
        Assert.assertTrue("empty string is empty",
                rules.isEmptyCode(""));
    }

    // -- hasChanges --

    @Test
    public void testHasChangesDifferent() {
        Assert.assertTrue("different result means changes",
                rules.hasChanges("old", "new"));
    }

    @Test
    public void testHasChangesSame() {
        Assert.assertFalse("same code means no changes",
                rules.hasChanges("same", "same"));
    }

    @Test
    public void testHasChangesNullResult() {
        Assert.assertFalse("null result means no changes",
                rules.hasChanges("code", null));
    }

    @Test
    public void testHasChangesOriginalNull() {
        Assert.assertTrue("null original with non-null result means changes",
                rules.hasChanges(null, "new"));
    }
}
