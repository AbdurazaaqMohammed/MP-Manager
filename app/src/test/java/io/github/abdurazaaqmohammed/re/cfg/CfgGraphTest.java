package io.github.abdurazaaqmohammed.re.cfg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.CfgLegacyAdapter;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;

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
        NativeAnalyzer.Function function = CfgLegacyAdapter.asFunction(graph, "demo");
        assertEquals("demo", function.rawName);
        assertEquals(3, function.blocks.size());
        assertEquals(5, function.instructionCount);
        assertFalse(function.jni);
        assertNotNull(graph.toDot("demo"));
        assertEquals(graph.nodes.size(), graph.blockStarts().size());
    }

    @Test
    public void diamondHasDominatorsPostDominatorsIncomingEdgesAndMergePoint() {
        CfgGraph graph = graph(
                insn(0x1000, "cmp w0, #0"),
                insn(0x1004, "b.eq 0x1010"),
                insn(0x1008, "mov w0, #1"),
                insn(0x100c, "b 0x1014"),
                insn(0x1010, "mov w0, #0"),
                insn(0x1014, "ret"));
        assertEquals(4, graph.nodes.size());
        CfgGraph.Node entry = graph.byStart.get(0x1000L);
        CfgGraph.Node left = graph.byStart.get(0x1008L);
        CfgGraph.Node right = graph.byStart.get(0x1010L);
        CfgGraph.Node merge = graph.byStart.get(0x1014L);
        assertNotNull(entry);
        assertNotNull(left);
        assertNotNull(right);
        assertNotNull(merge);
        assertSame(entry, left.immediateDominator);
        assertSame(entry, right.immediateDominator);
        assertSame(entry, merge.immediateDominator);
        assertSame(merge, left.immediatePostDominator);
        assertSame(merge, right.immediatePostDominator);
        assertNull(merge.immediatePostDominator);
        assertTrue(merge.mergePoint);
        assertEquals(2, merge.incoming.size());
        assertEquals(0, entry.incoming.size());
        for (CfgGraph.Edge edge : entry.outgoing) {
            assertTrue(edge.to.incoming.contains(edge));
        }
    }

    @Test
    public void naturalLoopBodyExcludesPredecessorAndMarksSelfLatch() {
        CfgGraph graph = graph(
                insn(0x1000, "cbz x0, 0x100c"),
                insn(0x1004, "b 0x1004"),
                insn(0x1008, "nop"),
                insn(0x100c, "ret"));
        CfgGraph.Node header = graph.byStart.get(0x1004L);
        CfgGraph.Node entry = graph.byStart.get(0x1000L);
        assertNotNull(header);
        assertNotNull(entry);
        assertEquals(1, graph.loops.size());
        CfgGraph.NaturalLoop loop = graph.loops.get(0);
        assertSame(header, loop.header);
        assertEquals(1, loop.body.size());
        assertTrue(loop.contains(header));
        assertFalse(loop.contains(entry));
        assertEquals(1, loop.latches.size());
        assertSame(header, loop.latches.get(0));
        assertEquals(1, loop.depth);
        assertTrue(header.loopHeader);
        assertEquals(1, header.loopDepth);
        assertEquals(0, entry.loopDepth);
        assertEquals(1, graph.backEdgeCount);
        assertTrue(header.outgoing.get(0).back);
        assertTrue(header.reachable);
    }

    @Test
    public void nestedLoopsHaveCorrectBodiesLatchesAndDepth() {
        CfgGraph graph = graph(
                insn(0x1000, "mov x0, x0"),
                insn(0x1004, "add x1, x1, #1"),
                insn(0x1008, "cmp x2, #0"),
                insn(0x100c, "b.eq 0x101c"),
                insn(0x1010, "sub x2, x2, #1"),
                insn(0x1014, "cmp x2, #1"),
                insn(0x1018, "b.ne 0x1010"),
                insn(0x101c, "cmp x1, #3"),
                insn(0x1020, "b.lt 0x1004"),
                insn(0x1024, "ret"));
        assertEquals(2, graph.loops.size());
        CfgGraph.NaturalLoop outer = null;
        CfgGraph.NaturalLoop inner = null;
        for (CfgGraph.NaturalLoop loop : graph.loops) {
            if (loop.header.start == 0x1004L) outer = loop;
            if (loop.header.start == 0x1010L) inner = loop;
        }
        assertNotNull(outer);
        assertNotNull(inner);
        assertEquals(1, outer.depth);
        assertEquals(2, inner.depth);
        assertEquals(3, outer.body.size());
        assertTrue(outer.contains(graph.byStart.get(0x1004L)));
        assertTrue(outer.contains(graph.byStart.get(0x1010L)));
        assertTrue(outer.contains(graph.byStart.get(0x101cL)));
        assertFalse(outer.contains(graph.byStart.get(0x1000L)));
        assertFalse(outer.contains(graph.byStart.get(0x1024L)));
        assertEquals(1, inner.body.size());
        assertTrue(inner.contains(graph.byStart.get(0x1010L)));
        assertEquals(2, graph.byStart.get(0x1010L).loopDepth);
        assertEquals(1, graph.byStart.get(0x101cL).loopDepth);
        assertEquals(0, graph.byStart.get(0x1000L).loopDepth);
        assertEquals(2, graph.backEdgeCount);
        assertTrue(graph.byStart.get(0x1010L).outgoing.get(0).back);
        assertTrue(graph.byStart.get(0x101cL).outgoing.get(0).back);
    }

    @Test
    public void switchTableMetadataIsRecovered() {
        CfgGraph graph = graph(
                insn(0x1000, "cmp w0, #3"),
                insn(0x1004, "b.hi 0x1030"),
                insn(0x1008, "adrp x8, 0x2000"),
                insn(0x100c, "add x8, x8, #0x10"),
                insn(0x1010, "ldrsw x9, [x8, x0, lsl #2]"),
                insn(0x1014, "add x9, x8, x9"),
                insn(0x1018, "br x9"),
                insn(0x101c, "ret"));
        assertEquals(1, graph.switches.size());
        CfgGraph.SwitchTable table = graph.switches.get(0);
        assertEquals(0x1018L, table.branchAddress);
        assertEquals(0x2010L, table.tableBase);
        assertEquals(3L, table.bound);
        assertEquals(4, table.entrySize);
        assertEquals("0", table.indexRegister);
        assertEquals("9", table.targetRegister);
        assertTrue(table.boundsChecked);
        CfgGraph.Node branchBlock = graph.byStart.get(0x1008L);
        assertNotNull(branchBlock);
        assertTrue(branchBlock.switchBranch);
        assertTrue(branchBlock.indirectBranch);
        assertTrue(branchBlock.reachable);
        assertEquals(2, graph.exitEdgeCount);
    }

    @Test
    public void callAndTailCallClassification() {
        CfgGraph graph = graph(
                insn(0x1000, "bl 0x2000"),
                insn(0x1004, "b 0x3000"));
        assertEquals(1, graph.nodes.size());
        CfgGraph.Node node = graph.nodes.get(0);
        assertTrue(node.hasCall);
        assertEquals(0x2000L, node.callTarget);
        assertTrue(node.tailCall);
        assertEquals(0x3000L, node.tailCallTarget);
        assertEquals(0, graph.edgeCount());
        assertEquals(1, graph.exitEdgeCount);
        assertTrue(node.reachable);
    }

    @Test
    public void unreachableIslandGetsLoopAndLayerBelowReachableGraph() {
        CfgGraph graph = graph(
                insn(0x1000, "ret"),
                insn(0x1004, "nop"),
                insn(0x1008, "b 0x1004"));
        assertEquals(2, graph.nodes.size());
        CfgGraph.Node entry = graph.byStart.get(0x1000L);
        CfgGraph.Node island = graph.byStart.get(0x1004L);
        assertNotNull(entry);
        assertNotNull(island);
        assertTrue(entry.reachable);
        assertFalse(island.reachable);
        assertTrue(island.layer > entry.layer);
        assertEquals(1, graph.loops.size());
        assertSame(island, graph.loops.get(0).header);
        assertTrue(island.outgoing.get(0).back);
        assertEquals(1, graph.backEdgeCount);
        assertSame(island, island.incoming.get(0).from);
    }
}
