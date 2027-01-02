package io.github.abdurazaaqmohammed.domain.re;

import org.junit.Test;
import org.junit.Assert;
import io.github.abdu.domain.re.ArscLabelFormatRules;

/**
 * JUnit4 tests for ArscLabelFormatRules.
 *
 * <p>Each method has ≥ 4 test cases covering null, empty-string, and normal
 * inputs.  The full test class contains ≥ 8 @Test methods.</p>
 */
public class ArscLabelFormatRulesTest {

    private final ArscLabelFormatRules rules = ArscLabelFormatRules.defaultInstance;

    // ====================================================================
    // isTextSearchType  —  9 test cases
    // ====================================================================

    @Test
    public void isTextSearchType_nullType_returnsFalse() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertFalse(rules.isTextSearchType(null, types));
    }

    @Test
    public void isTextSearchType_nullArray_returnsFalse() {
        Assert.assertFalse(rules.isTextSearchType("string", null));
    }

    @Test
    public void isTextSearchType_arrayTooShort_returnsFalse() {
        String[] types = new String[]{"xml", "binary"}; // length 2
        Assert.assertFalse(rules.isTextSearchType("string", types));
    }

    @Test
    public void isTextSearchType_emptyStringType_returnsFalse() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertFalse(rules.isTextSearchType("", types));
    }

    @Test
    public void isTextSearchType_typeMatchesSearchType0_returnsTrue() {
        // searchTypes[0] == "XML" so "xml" matches case-insensitively
        String[] types = new String[]{"XML", "binary", "string"};
        Assert.assertTrue(rules.isTextSearchType("xml", types));
    }

    @Test
    public void isTextSearchType_typeMatchesSearchType2_returnsTrue() {
        String[] types = new String[]{"xml", "binary", "STRING"};
        Assert.assertTrue(rules.isTextSearchType("string", types));
    }

    @Test
    public void isTextSearchType_typeEqualsLabelString_returnsTrue() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertTrue(rules.isTextSearchType("string", types));
    }

    @Test
    public void isTextSearchType_unmatchedType_returnsFalse() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertFalse(rules.isTextSearchType("drawable", types));
    }

    @Test
    public void isTextSearchType_nullTypeNullArray_returnsFalse() {
        Assert.assertFalse(rules.isTextSearchType(null, null));
    }

    // ====================================================================
    // findSearchTypePos  —  9 test cases
    // ====================================================================

    @Test
    public void findSearchTypePos_nullTarget_returnsZero() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertEquals(0, rules.findSearchTypePos(types, null));
    }

    @Test
    public void findSearchTypePos_nullArrayNullTarget_returnsZero() {
        Assert.assertEquals(0, rules.findSearchTypePos(null, null));
    }

    @Test
    public void findSearchTypePos_nullArrayNonNullOriginalTarget_returnsZero() {
        // searchTypes is null; "drawable" is not a known label → default 0
        Assert.assertEquals(0, rules.findSearchTypePos(null, "drawable"));
    }

    @Test
    public void findSearchTypePos_targetInArray_returnsIndex() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertEquals(1, rules.findSearchTypePos(types, "binary"));
    }

    @Test
    public void findSearchTypePos_targetFirstElement_returnsZero() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertEquals(0, rules.findSearchTypePos(types, "xml"));
    }

    @Test
    public void findSearchTypePos_targetLastElement_returnsLastIndex() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertEquals(2, rules.findSearchTypePos(types, "string"));
    }

    @Test
    public void findSearchTypePos_targetIsNullLabel_returnsZero() {
        String[] types = new String[]{"xml", "binary", "string"};
        // "xml" is a well-known label but also in the array → returns 0
        Assert.assertEquals(0, rules.findSearchTypePos(types, "xml"));
    }

    @Test
    public void findSearchTypePos_targetStringLabelNotInArray_returnsTwo() {
        // Array has only xml, binary — "string" not in array
        String[] types = new String[]{"xml", "binary"};
        // length < 3, but the method still checks labels for non-null target
        // searchTypes[0] == "xml", no match for "string"; falls through to label check
        // → returns 2
        Assert.assertEquals(2, rules.findSearchTypePos(types, "string"));
    }

    @Test
    public void findSearchTypePos_unmatchedTarget_returnsZero() {
        String[] types = new String[]{"xml", "binary", "string"};
        Assert.assertEquals(0, rules.findSearchTypePos(types, "mipmap"));
    }
}
