package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decoded function or chunk instructions together with disassembly model and byte count. */
public final class FunctionCode {
    public final List<ArmInstruction> instructions;
    public final List<DisasmLine> model;
    public final int consumedBytes;

    public FunctionCode(List<ArmInstruction> instructions, List<DisasmLine> model,
                        int consumedBytes) {
        this.instructions = instructions == null
                ? Collections.<ArmInstruction>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(instructions));
        this.model = model == null
                ? Collections.<DisasmLine>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(model));
        this.consumedBytes = consumedBytes;
    }
}
