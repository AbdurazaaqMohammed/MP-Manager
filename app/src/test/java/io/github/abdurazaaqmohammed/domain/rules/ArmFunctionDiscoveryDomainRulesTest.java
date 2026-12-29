package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ArmFunctionDiscoveryDomainRulesTest {
    private final ArmFunctionDiscoveryDomainRules r = ArmFunctionDiscoveryDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertFalse(r.isArm64Prologue(0));
        assertFalse(r.isArm64Prologue(1));
        assertFalse(r.isArm64Prologue(-1));
        assertFalse(r.isArm64Prologue(10));
        assertFalse(r.isArm64Prologue(255));
        assertFalse(r.isArm64Prologue(-16));
        assertFalse(r.isArm64Epilogue(0));
        assertFalse(r.isArm64Epilogue(1));
        assertFalse(r.isArm64Epilogue(-1));
        assertFalse(r.isArm64Epilogue(10));
        assertFalse(r.isArm64Epilogue(255));
        assertFalse(r.isArm64Epilogue(-16));
        assertEquals(0, r.signExtend(0, 0));
        assertEquals(0, r.signExtend(0, 1));
        assertEquals(0, r.signExtend(0, -1));
        assertEquals(0, r.signExtend(0, 10));
        assertEquals(0, r.signExtend(0, 255));
        assertEquals(0, r.signExtend(0, -16));
        assertEquals(1, r.signExtend(1, 0));
        assertEquals(-1, r.signExtend(1, 1));
        assertEquals(1, r.signExtend(1, -1));
        assertEquals(1, r.signExtend(1, 10));
        assertEquals(1, r.signExtend(1, 255));
        assertEquals(1, r.signExtend(1, -16));
    }
}
