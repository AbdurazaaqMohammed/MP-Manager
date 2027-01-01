package io.github.abdurazaaqmohammed.ui.viewer.elf;

import io.github.abdurazaaqmohammed.domain.re.InstructionFormatRules;

/**
 * Renders a typed ARM64 instruction explanation as helper text.
 * This class holds the user-visible prose for instruction semantics.
 * The domain layer returns machine fields only.
 */
public final class InstructionSemanticsText {

    private InstructionSemanticsText() {
    }

    /** Maps one typed explanation to its exact helper text. */
    public static String describe(InstructionFormatRules.Explanation explanation) {
        switch (explanation.kind()) {
            case EMPTY_INPUT:
                return "Enter an ARM64 instruction.";
            case PAIR_STORE:
                return "Stores a pair of registers to memory"
                        + (explanation.writeback() ? " with pre-indexed writeback." : ".");
            case PAIR_LOAD:
                return "Loads a pair of registers from memory"
                        + (explanation.writeback() ? " with post-indexed writeback." : ".");
            case SINGLE_STORE:
                return "Stores a register value to memory.";
            case SINGLE_LOAD:
                return "Loads a value from memory into a register.";
            case MOVE:
                return "Moves or sets a value in the destination register.";
            case ADD:
                return "Adds two operands and stores the result.";
            case SUBTRACT:
                return "Subtracts the second operand from the first.";
            case COMPARE:
                return "Compares two values and updates condition flags.";
            case CALL:
                return "Calls a subroutine and saves the return address in LR.";
            case BRANCH:
                return "Unconditionally branches to the target address.";
            case RETURN:
                return "Returns from the current function via LR.";
            case NOP:
                return "No operation (padding / neutralizes an instruction).";
            case BREAKPOINT:
                return "Triggers a breakpoint / runtime trap stub.";
            case CONDITIONAL_BRANCH:
                return "Conditionally branches to the target address based on flags.";
            case UNKNOWN:
            default:
                return "ARM64 instruction: " + explanation.mnemonic();
        }
    }
}