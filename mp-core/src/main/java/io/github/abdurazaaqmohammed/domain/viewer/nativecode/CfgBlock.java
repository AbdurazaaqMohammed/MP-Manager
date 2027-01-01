package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One basic block inside a control-flow snapshot. */
public final class CfgBlock {
    public final long start;
    public final long end;
    public final List<DisasmLine> instructions;
    public final List<CfgEdge> outgoing;
    public final List<CfgEdge> incoming;

    public CfgBlock(long start, long end, List<DisasmLine> instructions,
                    List<CfgEdge> outgoing, List<CfgEdge> incoming) {
        this.start = start;
        this.end = end;
        this.instructions = instructions == null
                ? Collections.<DisasmLine>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(instructions));
        this.outgoing = outgoing == null
                ? Collections.<CfgEdge>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(outgoing));
        this.incoming = incoming == null
                ? Collections.<CfgEdge>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(incoming));
    }
}
