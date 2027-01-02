package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.viewer.nativecode.ArmInstruction;
import io.github.abdu.domain.viewer.nativecode.DisasmLine;
import io.github.abdu.domain.viewer.nativecode.FunctionCode;

public class FunctionCodeTest {

    @Test
    public void null_defaults() {
        FunctionCode bare = new FunctionCode(null, null, 8);
        assertTrue(bare.instructions.isEmpty());
        assertTrue(bare.model.isEmpty());
        assertEquals(8, bare.consumedBytes);
        try {
            bare.instructions.add(null);
            fail("instructions must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertNull(new ArmInstruction(1L, 2L, 0x9000, null, "nop", "nop", false, -1L, null).rawBytes);
    }

    @Test
    public void defense_and_closure_clone() {
        List<ArmInstruction> instructions = new ArrayList<>();
        byte[] raw = {1, 2, 3};
        instructions.add(new ArmInstruction(100L, 16L, 0x9001, raw, "mov", "mov r0, r1", true, 200L, "01 02"));
        List<DisasmLine> model = new ArrayList<>();
        model.add(new DisasmLine(100L, 4, "mov r0, r1"));
        FunctionCode code = new FunctionCode(instructions, model, 12);
        instructions.clear();
        model.clear();
        raw[0] = 9;
        assertEquals(1, code.instructions.size());
        ArmInstruction instr = code.instructions.get(0);
        assertEquals(1, instr.rawBytes[0]);
        assertEquals("01 02", instr.getHexBytes());
        assertEquals(true, instr.isThumb);
        assertEquals(200L, instr.branchTarget);
        assertEquals(-1L, new ArmInstruction(0, 0, 0, null, "nop", "nop", false, -1L, "aa").branchTarget);
        assertEquals("mov r0, r1", code.model.get(0).text);
        assertEquals(12, code.consumedBytes);
    }
}
