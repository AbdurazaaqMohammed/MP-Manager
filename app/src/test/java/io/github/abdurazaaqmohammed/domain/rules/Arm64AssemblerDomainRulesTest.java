package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class Arm64AssemblerDomainRulesTest {
    private final Arm64AssemblerDomainRules r = Arm64AssemblerDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertFalse(r.isRegisterToken(""));
        assertFalse(r.isRegisterToken("a"));
        assertFalse(r.isRegisterToken("abc"));
        assertFalse(r.isRegisterToken("a,b"));
        assertFalse(r.isRegisterToken("/x/y/"));
        assertFalse(r.isRegisterToken(" 42 "));
        assertFalse(r.isRegisterToken("0x1F"));
        assertFalse(r.isRegisterToken("true"));
        assertFalse(r.isRegisterToken("zh-CN"));
        assertFalse(r.isRegisterToken("  "));
        assertEquals(167772160, r.logicalRegBase("", true));
        assertEquals(-1979711488, r.logicalRegBase("", false));
        assertEquals(167772160, r.logicalRegBase("a", true));
        assertEquals(-1979711488, r.logicalRegBase("a", false));
        assertEquals(167772160, r.logicalRegBase("abc", true));
        assertEquals(-1979711488, r.logicalRegBase("abc", false));
        assertEquals(167772160, r.logicalRegBase("a,b", true));
        assertEquals(-1979711488, r.logicalRegBase("a,b", false));
        assertEquals(167772160, r.logicalRegBase("/x/y/", true));
        assertEquals(-1979711488, r.logicalRegBase("/x/y/", false));
        assertEquals(167772160, r.logicalRegBase(" 42 ", true));
        assertEquals(-1979711488, r.logicalRegBase(" 42 ", false));
        assertFalse(r.isLoadStoreMnemonic(""));
        assertFalse(r.isLoadStoreMnemonic("a"));
    }

    @Test
    public void cases1() {
        assertFalse(r.isLoadStoreMnemonic("abc"));
        assertFalse(r.isLoadStoreMnemonic("a,b"));
        assertFalse(r.isLoadStoreMnemonic("/x/y/"));
        assertFalse(r.isLoadStoreMnemonic(" 42 "));
        assertFalse(r.isLoadStoreMnemonic("0x1F"));
        assertFalse(r.isLoadStoreMnemonic("true"));
        assertFalse(r.isLoadStoreMnemonic("zh-CN"));
        assertFalse(r.isLoadStoreMnemonic("  "));
        assertEquals("", r.stripComment(""));
        assertEquals("a", r.stripComment("a"));
        assertEquals("abc", r.stripComment("abc"));
        assertEquals("a,b", r.stripComment("a,b"));
        assertEquals("/x/y/", r.stripComment("/x/y/"));
        assertEquals(" 42 ", r.stripComment(" 42 "));
        assertEquals("0x1F", r.stripComment("0x1F"));
        assertEquals("true", r.stripComment("true"));
        assertEquals("zh-CN", r.stripComment("zh-CN"));
        assertEquals("  ", r.stripComment("  "));
        assertFalse(r.isRawHex(""));
        assertFalse(r.isRawHex("a"));
        assertFalse(r.isRawHex("abc"));
        assertFalse(r.isRawHex("a,b"));
        assertFalse(r.isRawHex("/x/y/"));
        assertTrue(r.isRawHex(" 42 "));
    }

    @Test
    public void cases2() {
        assertTrue(r.isRawHex("0x1F"));
        assertFalse(r.isRawHex("true"));
        assertFalse(r.isRawHex("zh-CN"));
        assertFalse(r.isRawHex("  "));
        assertFalse(r.isExtendToken(""));
        assertFalse(r.isExtendToken("a"));
        assertFalse(r.isExtendToken("abc"));
        assertFalse(r.isExtendToken("a,b"));
        assertFalse(r.isExtendToken("/x/y/"));
        assertFalse(r.isExtendToken(" 42 "));
        assertFalse(r.isExtendToken("0x1F"));
        assertFalse(r.isExtendToken("true"));
        assertFalse(r.isExtendToken("zh-CN"));
        assertFalse(r.isExtendToken("  "));
        assertEquals(0L, r.rotateRightWidth(0L, 0, 1));
        assertEquals(0L, r.rotateRightWidth(0L, 0, -1));
        assertEquals(0L, r.rotateRightWidth(0L, 0, 10));
        assertEquals(0L, r.rotateRightWidth(0L, 0, 255));
        assertEquals(0L, r.rotateRightWidth(0L, 0, -16));
        assertEquals(0L, r.rotateRightWidth(0L, 1, 1));
        assertEquals(0L, r.rotateRightWidth(0L, 1, -1));
        assertEquals(0L, r.rotateRightWidth(0L, 1, 10));
        assertEquals(0L, r.rotateRightWidth(0L, 1, 255));
        assertEquals(0L, r.rotateRightWidth(0L, 1, -16));
    }

    @Test
    public void cases3() {
        assertEquals(0L, r.rotateRightWidth(0L, -1, 1));
        assertEquals(0L, r.rotateRightWidth(0L, -1, -1));
        assertFalse(r.isCondBranchMnemonic(""));
        assertFalse(r.isCondBranchMnemonic("a"));
        assertFalse(r.isCondBranchMnemonic("abc"));
        assertFalse(r.isCondBranchMnemonic("a,b"));
        assertFalse(r.isCondBranchMnemonic("/x/y/"));
        assertFalse(r.isCondBranchMnemonic(" 42 "));
        assertFalse(r.isCondBranchMnemonic("0x1F"));
        assertFalse(r.isCondBranchMnemonic("true"));
        assertFalse(r.isCondBranchMnemonic("zh-CN"));
        assertFalse(r.isCondBranchMnemonic("  "));
    }
}
