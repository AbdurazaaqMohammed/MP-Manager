package io.github.abdurazaaqmohammed.domain.perf;

import org.junit.Assert;
import org.junit.Test;

public class VarNameRulesTest {

    private static final VarNameRules R = VarNameRules.defaultInstance;

    @Test
    public void testIsValidVarName() {
        Assert.assertTrue(R.isValidVarName("_a1"));
        Assert.assertTrue(R.isValidVarName("a_b"));
        Assert.assertFalse(R.isValidVarName("1abc"));
        Assert.assertFalse(R.isValidVarName("-x"));
        Assert.assertFalse(R.isValidVarName(""));
    }

    @Test
    public void testIsAllDigits() {
        Assert.assertTrue(R.isAllDigits("123"));
        Assert.assertFalse(R.isAllDigits("12a"));
        Assert.assertFalse(R.isAllDigits(""));
        Assert.assertFalse(R.isAllDigits(" 1"));
        Assert.assertTrue(R.isAllDigits("007"));
    }
}
