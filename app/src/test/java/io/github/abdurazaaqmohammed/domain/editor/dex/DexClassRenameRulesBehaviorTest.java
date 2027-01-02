package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexClassRenameRules;

/**
 * Behavior tests for DexClassRenameRules. Each test covers one domain scenario:
 * - Quote escaping inside a rename target string
 * - Descriptor start position after boundary characters
 * - Type variable terminator scan for generic signatures
 * - Name character boundary for descriptor tokens
 */
public class DexClassRenameRulesBehaviorTest {

    private final DexClassRenameRules rules = DexClassRenameRules.defaultInstance;

    /**
     * Verify an escaped quote does not close the string.
     * The scan skips the escaped quote and closes at the next plain quote.
     * An open escape with no plain close maps to -1.
     */
    @Test
    public void findClosingQuoteSkipsQuoteEscapedByBackslash() {
        Assert.assertEquals("escaped quote must not close", 3,
                rules.findClosingQuote("\"\\\"\"", 0));
        Assert.assertEquals("open escape with no close must fail", -1,
                rules.findClosingQuote("\"\\\"", 0));
    }

    /**
     * Verify a doubled backslash acts as one literal backslash.
     * An empty pair of quotes closes at the next index.
     * The quote after the escaped pair closes at index 3.
     */
    @Test
    public void findClosingQuoteClosesAfterEscapedBackslashPair() {
        Assert.assertEquals("empty pair must close at index 1", 1,
                rules.findClosingQuote("\"\"", 0));
        Assert.assertEquals("quote after literal backslash must close", 3,
                rules.findClosingQuote("\"\\\\\"\"", 0));
    }

    /**
     * Verify a descriptor may start at index 0 or after a boundary character.
     * Space, tab, bracket, colon, comma, equals, brace, close paren,
     * semicolon, and annotation sign allow the start.
     * A letter, a digit, or an open paren blocks the start.
     */
    @Test
    public void canStartDescriptorAllowsOnlyAfterBoundaryChars() {
        Assert.assertTrue("index 0 must allow start", rules.canStartDescriptor("", 0));
        Assert.assertTrue("space before must allow start", rules.canStartDescriptor(" a", 1));
        Assert.assertTrue("tab before must allow start", rules.canStartDescriptor("\ta", 1));
        Assert.assertTrue("bracket before must allow start", rules.canStartDescriptor("[I", 1));
        Assert.assertTrue("colon before must allow start", rules.canStartDescriptor(":I", 1));
        Assert.assertTrue("comma before must allow start", rules.canStartDescriptor(",I", 1));
        Assert.assertTrue("equals before must allow start", rules.canStartDescriptor("=I", 1));
        Assert.assertTrue("open brace before must allow start", rules.canStartDescriptor("{I", 1));
        Assert.assertTrue("close paren before must allow start", rules.canStartDescriptor(")V", 1));
        Assert.assertTrue("semicolon before must allow start", rules.canStartDescriptor(";I", 1));
        Assert.assertTrue("annotation before must allow start", rules.canStartDescriptor("@I", 1));
        Assert.assertFalse("letter before must block start", rules.canStartDescriptor("aI", 1));
        Assert.assertFalse("digit before must block start", rules.canStartDescriptor("0I", 1));
        Assert.assertFalse("open paren before must block start", rules.canStartDescriptor("(I", 1));
    }

    /**
     * Verify the scan returns the semicolon index after a type variable name.
     * A bare name ends at its semicolon. A generic signature resolves the
     * terminator of the variable at index 3.
     * An immediate semicolon, a structural character, or a missing end
     * maps to -1.
     */
    @Test
    public void scanTypeVarEndReturnsSemicolonAfterTypeVariableName() {
        Assert.assertEquals("bare name must end at semicolon", 2,
                rules.scanTypeVarEnd("TT;", 0));
        Assert.assertEquals("generic signature must resolve terminator", 3,
                rules.scanTypeVarEnd("<TT;>Ljava/lang/Object;", 0));
        Assert.assertEquals("immediate semicolon must fail", -1,
                rules.scanTypeVarEnd("T;", 0));
        Assert.assertEquals("nested open bracket must fail", -1,
                rules.scanTypeVarEnd("T<T;", 0));
        Assert.assertEquals("method paren must fail", -1,
                rules.scanTypeVarEnd("T(T;", 0));
        Assert.assertEquals("missing end must fail", -1,
                rules.scanTypeVarEnd("TT", 0));
    }

    /**
     * Verify name characters accept letters, digits, slash, dollar, and
     * underscore. Delimiters, quotes, whitespace, and control codes map to
     * false. The slash stays true because it is a package separator.
     */
    @Test
    public void isDescriptorNameCharRejectsDelimitersWhitespaceAndControls() {
        Assert.assertTrue("letter must be a name char", rules.isDescriptorNameChar('a'));
        Assert.assertTrue("digit must be a name char", rules.isDescriptorNameChar('0'));
        Assert.assertTrue("slash must be a name char", rules.isDescriptorNameChar('/'));
        Assert.assertTrue("dollar must be a name char", rules.isDescriptorNameChar('$'));
        Assert.assertTrue("underscore must be a name char", rules.isDescriptorNameChar('_'));
        Assert.assertFalse("semicolon must block", rules.isDescriptorNameChar(';'));
        Assert.assertFalse("bracket must block", rules.isDescriptorNameChar('['));
        Assert.assertFalse("paren must block", rules.isDescriptorNameChar('('));
        Assert.assertFalse("colon must block", rules.isDescriptorNameChar(':'));
        Assert.assertFalse("quote must block", rules.isDescriptorNameChar('"'));
        Assert.assertFalse("single quote must block", rules.isDescriptorNameChar('\''));
        Assert.assertFalse("backslash must block", rules.isDescriptorNameChar('\\'));
        Assert.assertFalse("sharp must block", rules.isDescriptorNameChar('#'));
        Assert.assertFalse("brace must block", rules.isDescriptorNameChar('{'));
        Assert.assertFalse("comma must block", rules.isDescriptorNameChar(','));
        Assert.assertFalse("angle must block", rules.isDescriptorNameChar('<'));
        Assert.assertFalse("space must block", rules.isDescriptorNameChar(' '));
        Assert.assertFalse("tab must block", rules.isDescriptorNameChar('\t'));
        Assert.assertFalse("newline must block", rules.isDescriptorNameChar('\n'));
        Assert.assertFalse("nul must block", rules.isDescriptorNameChar('\0'));
        Assert.assertFalse("control 31 must block", rules.isDescriptorNameChar((char) 31));
        Assert.assertFalse("delete must block", rules.isDescriptorNameChar((char) 127));
    }
}
