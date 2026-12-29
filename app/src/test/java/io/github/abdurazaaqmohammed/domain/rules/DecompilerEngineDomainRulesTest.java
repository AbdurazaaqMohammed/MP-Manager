package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DecompilerEngineDomainRulesTest {
    private final DecompilerEngineDomainRules r = DecompilerEngineDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertNull(r.binaryOp(""));
        assertNull(r.binaryOp("a"));
        assertNull(r.binaryOp("abc"));
        assertNull(r.binaryOp("a,b"));
        assertNull(r.binaryOp("/x/y/"));
        assertNull(r.binaryOp(" 42 "));
        assertNull(r.binaryOp("0x1F"));
        assertNull(r.binaryOp("true"));
        assertNull(r.binaryOp("zh-CN"));
        assertNull(r.binaryOp("  "));
        assertEquals("", r.mnemonic(""));
        assertEquals("a", r.mnemonic("a"));
        assertEquals("abc", r.mnemonic("abc"));
        assertEquals("a,b", r.mnemonic("a,b"));
        assertEquals("/x/y/", r.mnemonic("/x/y/"));
        assertEquals("", r.mnemonic(" 42 "));
        assertEquals("0x1f", r.mnemonic("0x1F"));
        assertEquals("true", r.mnemonic("true"));
        assertEquals("zh-cn", r.mnemonic("zh-CN"));
        assertEquals("", r.mnemonic("  "));
        assertEquals("", r.operands(""));
        assertEquals("", r.operands("a"));
        assertEquals("", r.operands("abc"));
        assertEquals("", r.operands("a,b"));
    }

    @Test
    public void cases1() {
        assertEquals("", r.operands("/x/y/"));
        assertEquals("42", r.operands(" 42 "));
        assertEquals("", r.operands("0x1F"));
        assertEquals("", r.operands("true"));
        assertEquals("", r.operands("zh-CN"));
        assertEquals("", r.operands("  "));
        assertNull(r.extractBaseReg(""));
        assertNull(r.extractBaseReg("a"));
        assertNull(r.extractBaseReg("abc"));
        assertNull(r.extractBaseReg("a,b"));
        assertNull(r.extractBaseReg("/x/y/"));
        assertNull(r.extractBaseReg(" 42 "));
        assertNull(r.extractBaseReg("0x1F"));
        assertNull(r.extractBaseReg("true"));
        assertNull(r.extractBaseReg("zh-CN"));
        assertNull(r.extractBaseReg("  "));
        assertEquals("uint64_t", r.loadType("", ""));
        assertEquals("uint64_t", r.loadType("", "a"));
        assertEquals("uint64_t", r.loadType("", "abc"));
        assertEquals("uint64_t", r.loadType("", "a,b"));
        assertEquals("uint64_t", r.loadType("", "/x/y/"));
        assertEquals("uint64_t", r.loadType("", " 42 "));
        assertEquals("uint64_t", r.loadType("", "0x1F"));
        assertEquals("uint64_t", r.loadType("", "true"));
    }

    @Test
    public void cases2() {
        assertEquals("uint64_t", r.loadType("", "zh-CN"));
        assertEquals("uint64_t", r.loadType("", "  "));
        assertEquals("uint64_t", r.loadType("a", ""));
        assertEquals("uint64_t", r.loadType("a", "a"));
    }
}