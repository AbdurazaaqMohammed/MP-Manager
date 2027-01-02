package io.github.abdurazaaqmohammed.domain.re;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import io.github.abdu.domain.re.ArmFunctionDiscoveryRules;

public class ArmFunctionDiscoveryRulesTest {
    private final ArmFunctionDiscoveryRules r = ArmFunctionDiscoveryRules.defaultInstance;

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
