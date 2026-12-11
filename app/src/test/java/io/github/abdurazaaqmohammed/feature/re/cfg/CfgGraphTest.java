package io.github.abdurazaaqmohammed.feature.re.cfg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;

public class CfgGraphTest {

    private static DisasmInsn insn(long address, String text) {
        return new DisasmInsn(address, 4, text);
    }

    private static CfgGraph graph(DisasmInsn... instructions) {
        List<DisasmInsn> list = new ArrayList<>();
        for (DisasmInsn instruction : instructions) list.add(instruction);
        return CfgGraph.fromInstructions(0, list);
    }

    @Test
    public void linearFunctionHasSingleBlock() {
        CfgGraph graph = graph(insn(0x1000, "nop"), insn(0x1004, "ret"));
        assertEquals(1, graph.nodes.size());
        assertEquals(0x1000, graph.nodes.get(0).start);
        assertEquals(2, graph.nodes.get(0).instructions.size());
        assertEquals(0, graph.edgeCount());
        assertTrue(graph.nodes.get(0).reachable);
        assertEquals(0, graph.backEdgeCount);
    }

    @Test
    public void conditionalBranchProducesTrueAndFalseEdges() {
        CfgGraph graph = graph(
                insn(0x1000, "cmp w0, #0"),
                insn(0x1004, "b.eq 0x1010"),
                insn(0x1008, "mov w0, #1"),
                insn(0x100c, "ret"),
                insn(0x1010, "mov w0, #0"),
                insn(0x1014, "ret"));
        assertEquals(3, graph.nodes.size());
        CfgGraph.Node head = graph.byStart.get(0x1000L);
        assertNotNull(head);
        assertEquals(2, head.outgoing.size());
        boolean trueEdge = false;
        boolean falseEdge = false;
        for (CfgGraph.Edge edge : head.outgoing) {
            if (edge.kind == CfgGraph.EdgeKind.TRUE) {
                trueEdge = true;
                assertEquals(0x1010, edge.to.start);
            }
            if (edge.kind == CfgGraph.EdgeKind.FALSE) {
                falseEdge = true;
                assertEquals(0x1008, edge.to.start);
            }
        }
        assertTrue(trueEdge);
        assertTrue(falseEdge);
        assertEquals(2, graph.edgeCount());
        assertEquals(0, graph.backEdgeCount);
    }

    @Test
    public void selfLoopIsMarkedAsBackEdge() {
        CfgGraph graph = graph(
                insn(0x1000, "nop"),
                insn(0x1004, "b 0x1000"),
                insn(0x1008, "ret"));
        assertEquals(2, graph.nodes.size());
        assertEquals(1, graph.backEdgeCount);
        CfgGraph.Node loop = graph.byStart.get(0x1000L);
        assertNotNull(loop);
        assertEquals(1, loop.outgoing.size());
        assertTrue(loop.outgoing.get(0).back);
    }

    @Test
    public void callDoesNotEndBlock() {
        CfgGraph graph = graph(
                insn(0x1000, "bl 0x2000"),
                insn(0x1004, "ret"));
        assertEquals(1, graph.nodes.size());
        assertEquals(2, graph.nodes.get(0).instructions.size());
    }

    @Test
    public void unknownBranchTargetBecomesExit() {
        CfgGraph graph = graph(insn(0x1000, "b 0x9000"));
        assertEquals(1, graph.nodes.size());
        assertEquals(0, graph.edgeCount());
        assertEquals(1, graph.exitEdgeCount);
    }

    @Test
    public void asFunctionRoundTripsBlocks() {
        CfgGraph graph = graph(
                insn(0x1000, "cbz x0, 0x100c"),
                insn(0x1004, "mov w0, #1"),
                insn(0x1008, "ret"),
                insn(0x100c, "mov w0, #0"),
                insn(0x1010, "ret"));
        NativeAnalyzer.Function function = graph.asFunction("demo");
        assertEquals("demo", function.rawName);
        assertEquals(3, function.blocks.size());
        assertEquals(5, function.instructionCount);
        assertFalse(function.jni);
        assertNotNull(graph.toDot("demo"));
        assertEquals(graph.nodes.size(), graph.blockStarts().size());
    }
}
