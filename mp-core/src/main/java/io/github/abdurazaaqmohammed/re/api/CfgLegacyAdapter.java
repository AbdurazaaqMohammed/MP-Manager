package io.github.abdurazaaqmohammed.re.api;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;

/**
 * Legacy conversion helpers between {@link CfgGraph} and
 * {@link NativeAnalyzer}. The conversions live here, so the graph data class
 * stays free of analyzer walk logic.
 */
public final class CfgLegacyAdapter {

    private CfgLegacyAdapter() {
    }

    /** Builds a graph from the blocks already discovered by {@link NativeAnalyzer}. */
    public static CfgGraph fromFunction(NativeAnalyzer.Function function) {
        if (function == null) return CfgGraph.empty();
        List<DisasmInsn> flat = new ArrayList<>();
        for (NativeAnalyzer.BasicBlock block : function.blocks) {
            if (block == null) continue;
            for (DisasmInsn insn : block.instructions) {
                if (insn != null) flat.add(insn);
            }
        }
        return CfgGraph.fromInstructions(0L, flat);
    }

    /**
     * Builds the analyzer function model from the graph. The pseudocode
     * renderer formats the graph instructions without a second block walker.
     */
    public static NativeAnalyzer.Function asFunction(CfgGraph graph, String name) {
        if (graph.nodes.isEmpty()) {
            return new NativeAnalyzer.Function(0, 0,
                    name == null ? "sub_0" : name, name == null ? "sub_0" : name,
                    false, false);
        }
        long start = graph.nodes.get(0).start;
        long end = graph.nodes.get(graph.nodes.size() - 1).end;
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(start,
                Math.max(0, end - start), name, name, false, false);
        for (CfgGraph.Node node : graph.nodes) {
            NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(node.start);
            block.instructions.addAll(node.instructions);
            block.end = node.end;
            function.blocks.add(block);
            function.instructionCount += node.instructions.size();
        }
        return function;
    }
}
