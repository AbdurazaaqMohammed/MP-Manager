package io.github.abdurazaaqmohammed.domain.re;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.abdu.ui.viewer.elf.InstructionSemanticsText;
import io.github.abdu.domain.re.InstructionFormatRules;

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

    // ---- explainInstruction (typed semantics contract) ----

    @Test
    public void explainInstruction_null_isEmptyInput() {
        InstructionFormatRules.Explanation e = rules.explainInstruction(null);
        assertEquals(InstructionFormatRules.Kind.EMPTY_INPUT, e.kind());
        assertEquals("Enter an ARM64 instruction.", InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_empty_isEmptyInput() {
        assertEquals(InstructionFormatRules.Kind.EMPTY_INPUT,
                rules.explainInstruction("").kind());
    }

    @Test
    public void explainInstruction_blank_isEmptyInput() {
        assertEquals(InstructionFormatRules.Kind.EMPTY_INPUT,
                rules.explainInstruction("   ").kind());
    }

    @Test
    public void explainInstruction_ret_describesReturn() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("ret");
        assertEquals(InstructionFormatRules.Kind.RETURN, e.kind());
        assertEquals("Returns from the current function via LR.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_stp_withoutWriteback() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("stp x0, x1, [sp]");
        assertEquals(InstructionFormatRules.Kind.PAIR_STORE, e.kind());
        assertEquals(false, e.writeback());
        assertEquals("Stores a pair of registers to memory.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_stp_withPreIndexedWriteback() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("stp x0, x1, [sp, #16]!");
        assertEquals(InstructionFormatRules.Kind.PAIR_STORE, e.kind());
        assertEquals(true, e.writeback());
        assertEquals("Stores a pair of registers to memory with pre-indexed writeback.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_ldp_withPostIndexedWriteback() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("ldp x0, x1, [sp], #16");
        assertEquals(InstructionFormatRules.Kind.PAIR_LOAD, e.kind());
        assertEquals(true, e.writeback());
        assertEquals("Loads a pair of registers from memory with post-indexed writeback.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_ldr_describesLoad() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("ldr x0, [x1]");
        assertEquals(InstructionFormatRules.Kind.SINGLE_LOAD, e.kind());
        assertEquals("Loads a value from memory into a register.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_bl_describesCall() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("bl #0x10");
        assertEquals(InstructionFormatRules.Kind.CALL, e.kind());
        assertEquals("Calls a subroutine and saves the return address in LR.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_unconditionalBranch() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("b #0x20");
        assertEquals(InstructionFormatRules.Kind.BRANCH, e.kind());
        assertEquals("Unconditionally branches to the target address.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_conditionalBranch() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("b.eq #0x10");
        assertEquals(InstructionFormatRules.Kind.CONDITIONAL_BRANCH, e.kind());
        assertEquals("Conditionally branches to the target address based on flags.",
                InstructionSemanticsText.describe(e));
    }

    @Test
    public void explainInstruction_unknownOpcode_uppercased() {
        InstructionFormatRules.Explanation e = rules.explainInstruction("xyz");
        assertEquals(InstructionFormatRules.Kind.UNKNOWN, e.kind());
        assertEquals("XYZ", e.mnemonic());
        assertEquals("ARM64 instruction: XYZ", InstructionSemanticsText.describe(e));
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
