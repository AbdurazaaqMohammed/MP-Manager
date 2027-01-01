package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable control-flow graph snapshot for read-only rendering. */
public final class CfgSnapshot {
    public final List<CfgBlock> nodes;
    public final int backEdgeCount;
    public final int edgeCount;
    public final long baseAddress;

    public CfgSnapshot(List<CfgBlock> nodes, int backEdgeCount, int edgeCount,
                       long baseAddress) {
        this.nodes = nodes == null
                ? Collections.<CfgBlock>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(nodes));
        this.backEdgeCount = backEdgeCount;
        this.edgeCount = edgeCount;
        this.baseAddress = baseAddress;
    }

    public int edgeCount() {
        return edgeCount;
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }
}
