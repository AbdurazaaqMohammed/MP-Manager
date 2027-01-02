package io.github.abdurazaaqmohammed.domain.editor;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.editor.DocumentTransformRules;

public class DocumentTransformRulesTest {

    private final DocumentTransformRules rules = DocumentTransformRules.DEFAULT_INSTANCE;

    // -- isCompressMode --



    // -- computeIndentLength --




    // -- resolveName --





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
