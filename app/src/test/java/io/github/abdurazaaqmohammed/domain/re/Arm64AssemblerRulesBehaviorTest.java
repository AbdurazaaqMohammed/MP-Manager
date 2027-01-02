package io.github.abdurazaaqmohammed.domain.re;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.re.Arm64AssemblerRules;

public class Arm64AssemblerRulesBehaviorTest {
    private final Arm64AssemblerRules r = Arm64AssemblerRules.defaultInstance;

    @Test
    public void registerToken_acceptsKnownNamesAndNumberedRegisters() {
        assertTrue(r.isRegisterToken("sp"));
        assertTrue(r.isRegisterToken("wsp"));
        assertTrue(r.isRegisterToken("xzr"));
        assertTrue(r.isRegisterToken("wzr"));
        assertTrue(r.isRegisterToken("fp"));
        assertTrue(r.isRegisterToken("lr"));
        assertTrue(r.isRegisterToken("xlr"));
        assertTrue(r.isRegisterToken("xthr"));
        assertTrue(r.isRegisterToken("xheap"));
        assertTrue(r.isRegisterToken("x0"));
        assertTrue(r.isRegisterToken("w0"));
        assertTrue(r.isRegisterToken("x30"));
        assertTrue(r.isRegisterToken("w30"));
        assertTrue(r.isRegisterToken(" X10 "));
        assertTrue(r.isRegisterToken("XZr"));
    }

    @Test
    public void registerToken_rejectsOutOfRangeAndMalformedTokens() {
        assertFalse(r.isRegisterToken(null));
        assertFalse(r.isRegisterToken(""));
        assertFalse(r.isRegisterToken("x"));
        assertFalse(r.isRegisterToken("x31"));
        assertFalse(r.isRegisterToken("w31"));
        assertFalse(r.isRegisterToken("x99"));
        assertFalse(r.isRegisterToken("x123"));
        assertFalse(r.isRegisterToken("v0"));
        assertFalse(r.isRegisterToken("42"));
        assertFalse(r.isRegisterToken("a,b"));
        assertFalse(r.isRegisterToken("0x1F"));
    }

    @Test
    public void stripComment_removesCommentOnlyOutsideQuotes() {
        assertEquals("ldr x0, [x1] ", r.stripComment("ldr x0, [x1] ; load"));
        assertEquals("add x0, x1, x2 ", r.stripComment("add x0, x1, x2 // inc"));
        assertEquals("", r.stripComment("; only comment"));
        assertEquals("mov x0, #\"a;b\"", r.stripComment("mov x0, #\"a;b\""));
        assertEquals("mov x0, #\"a//b\"", r.stripComment("mov x0, #\"a//b\""));
        assertEquals("abc", r.stripComment("abc"));
        assertEquals("abc/", r.stripComment("abc/"));
        assertEquals("div/ide", r.stripComment("div/ide"));
    }

    @Test
    public void isRawHex_acceptsEvenHexDigitsWithOptionalPrefix() {
        assertTrue(r.isRawHex("0x1F"));
        assertTrue(r.isRawHex("0XdeadBEEF"));
        assertTrue(r.isRawHex("DEADBEEF"));
        assertTrue(r.isRawHex("DE AD BE EF"));
        assertTrue(r.isRawHex("0x1F 20"));
        assertTrue(r.isRawHex(" 42 "));
        assertFalse(r.isRawHex(""));
        assertFalse(r.isRawHex("0x"));
        assertFalse(r.isRawHex("0x0"));
        assertFalse(r.isRawHex("a"));
        assertFalse(r.isRawHex("abc"));
        assertFalse(r.isRawHex("DEADBEE"));
        assertFalse(r.isRawHex("xyz"));
        assertFalse(r.isRawHex("12g45"));
        assertFalse(r.isRawHex("-1"));
    }

    @Test
    public void isCondBranchMnemonic_requiresExactThreeCharForm() {
        assertTrue(r.isCondBranchMnemonic("beq"));
        assertTrue(r.isCondBranchMnemonic("bne"));
        assertTrue(r.isCondBranchMnemonic("bcs"));
        assertTrue(r.isCondBranchMnemonic("bhs"));
        assertTrue(r.isCondBranchMnemonic("blo"));
        assertTrue(r.isCondBranchMnemonic("bgt"));
        assertTrue(r.isCondBranchMnemonic("ble"));
        assertTrue(r.isCondBranchMnemonic("bal"));
        assertTrue(r.isCondBranchMnemonic("bnv"));
        assertFalse(r.isCondBranchMnemonic(""));
        assertFalse(r.isCondBranchMnemonic("b"));
        assertFalse(r.isCondBranchMnemonic("bl"));
        assertFalse(r.isCondBranchMnemonic("bzr"));
        assertFalse(r.isCondBranchMnemonic("bxx"));
        assertFalse(r.isCondBranchMnemonic("beqq"));
        assertFalse(r.isCondBranchMnemonic("BEQ"));
        assertFalse(r.isCondBranchMnemonic("b.eq"));
    }
}