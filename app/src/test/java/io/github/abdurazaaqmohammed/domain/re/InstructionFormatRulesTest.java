package io.github.abdurazaaqmohammed.domain.re;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Unit tests for {@link InstructionFormatRules}.
 * Every case was checked by hand against the implementation.
 */
public class InstructionFormatRulesTest {

    private final InstructionFormatRules rules = InstructionFormatRules.defaultInstance;

    // ---- formatDartStyleAsm (原方法，原类第 2094 行) ----

    @Test
    public void formatDartStyleAsm_null_returnsEmpty() {
        assertEquals("", rules.formatDartStyleAsm(null, false));
    }

    @Test
    public void formatDartStyleAsm_empty_returnsEmpty() {
        assertEquals("", rules.formatDartStyleAsm("", true));
    }

    @Test
    public void formatDartStyleAsm_convertsDecimalImmediateToHex() {
        assertEquals("0x48", rules.formatDartStyleAsm("#72", false));
    }

    @Test
    public void formatDartStyleAsm_convertsNegativeDecimalImmediateToHex() {
        assertEquals("-0x10", rules.formatDartStyleAsm("#-16", false));
    }

    @Test
    public void formatDartStyleAsm_lowercasesTextAndConvertsImmediate() {
        assertEquals("mov x0, 0xff", rules.formatDartStyleAsm("MOV X0, #255", false));
    }

    @Test
    public void formatDartStyleAsm_dartMode_replacesRegisterAliases() {
        assertEquals("add xFP, xLR, 0x8", rules.formatDartStyleAsm("add x29, x30, #8", true));
    }

    @Test
    public void formatDartStyleAsm_nonDartMode_keepsRegisterNames() {
        assertEquals("x29", rules.formatDartStyleAsm("x29", false));
    }

    @Test
    public void formatDartStyleAsm_overflowingImmediate_isKeptAsIs() {
        String raw = "#99999999999999999999";
        assertEquals(raw, rules.formatDartStyleAsm(raw, false));
    }

    // ---- describeInstructionSemantics (原方法，原类第 3400 行) ----

    @Test
    public void describeInstructionSemantics_null_returnsPrompt() {
        assertEquals("Enter an ARM64 instruction.", rules.describeInstructionSemantics(null));
    }

    @Test
    public void describeInstructionSemantics_empty_returnsPrompt() {
        assertEquals("Enter an ARM64 instruction.", rules.describeInstructionSemantics(""));
    }

    @Test
    public void describeInstructionSemantics_blank_returnsPrompt() {
        assertEquals("Enter an ARM64 instruction.", rules.describeInstructionSemantics("   "));
    }

    @Test
    public void describeInstructionSemantics_ret_describesReturn() {
        assertEquals("Returns from the current function via LR.",
                rules.describeInstructionSemantics("ret"));
    }

    @Test
    public void describeInstructionSemantics_stp_withoutWriteback() {
        assertEquals("Stores a pair of registers to memory.",
                rules.describeInstructionSemantics("stp x0, x1, [sp]"));
    }

    @Test
    public void describeInstructionSemantics_stp_withPreIndexedWriteback() {
        assertEquals("Stores a pair of registers to memory with pre-indexed writeback.",
                rules.describeInstructionSemantics("stp x0, x1, [sp, #16]!"));
    }

    @Test
    public void describeInstructionSemantics_ldp_withPostIndexedWriteback() {
        assertEquals("Loads a pair of registers from memory with post-indexed writeback.",
                rules.describeInstructionSemantics("ldp x0, x1, [sp], #16"));
    }

    @Test
    public void describeInstructionSemantics_ldr_describesLoad() {
        assertEquals("Loads a value from memory into a register.",
                rules.describeInstructionSemantics("ldr x0, [x1]"));
    }

    @Test
    public void describeInstructionSemantics_bl_describesCall() {
        assertEquals("Calls a subroutine and saves the return address in LR.",
                rules.describeInstructionSemantics("bl #0x10"));
    }

    @Test
    public void describeInstructionSemantics_unconditionalBranch() {
        assertEquals("Unconditionally branches to the target address.",
                rules.describeInstructionSemantics("b #0x20"));
    }

    @Test
    public void describeInstructionSemantics_conditionalBranch() {
        assertEquals("Conditionally branches to the target address based on flags.",
                rules.describeInstructionSemantics("b.eq #0x10"));
    }

    @Test
    public void describeInstructionSemantics_unknownOpcode_uppercased() {
        assertEquals("ARM64 instruction: XYZ", rules.describeInstructionSemantics("xyz"));
    }

    // ---- formatHex (原方法，原类第 3427 行) ----

    @Test
    public void formatHex_zero_isEightDigits() {
        assertEquals("00000000", rules.formatHex(0L));
    }

    @Test
    public void formatHex_smallValue_isZeroPadded() {
        assertEquals("000000FF", rules.formatHex(255L));
    }

    @Test
    public void formatHex_deadbeef_isPaddedUpperCase() {
        assertEquals("DEADBEEF", rules.formatHex(0xDEADBEEFL));
    }

    @Test
    public void formatHex_negativeOne_isAllOnes() {
        assertEquals("FFFFFFFFFFFFFFFF", rules.formatHex(-1L));
    }

    @Test
    public void formatHex_nineDigitValue_isNotTruncated() {
        assertEquals("123456789", rules.formatHex(0x123456789L));
    }
}
