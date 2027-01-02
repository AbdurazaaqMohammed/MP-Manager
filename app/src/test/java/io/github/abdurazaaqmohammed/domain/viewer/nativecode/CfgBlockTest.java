package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.viewer.nativecode.CfgBlock;
import io.github.abdu.domain.viewer.nativecode.CfgEdge;
import io.github.abdu.domain.viewer.nativecode.CfgEdgeKind;
import io.github.abdu.domain.viewer.nativecode.DisasmLine;

public class CfgBlockTest {

    @Test
    public void null_defaults() {
        CfgBlock bare = new CfgBlock(16L, 32L, null, null, null);
        assertTrue(bare.instructions.isEmpty());
        assertTrue(bare.outgoing.isEmpty());
        assertTrue(bare.incoming.isEmpty());
        assertEquals(16L, bare.start);
        assertEquals(32L, bare.end);
        try {
            bare.instructions.add(new DisasmLine(16L, 4, "nop"));
            fail("instructions must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void defense_and_rows() {
        List<DisasmLine> lines = new ArrayList<>();
        lines.add(new DisasmLine(4096L, 4, "mov r0, r1"));
        List<CfgEdge> out = new ArrayList<>();
        out.add(new CfgEdge(new CfgEdge.Ref(16L, 32L), new CfgEdge.Ref(32L, 48L),
                CfgEdgeKind.UNCONDITIONAL, true));
        CfgBlock block = new CfgBlock(16L, 32L, lines, out, null);
        lines.clear();
        out.clear();
        assertEquals(1, block.instructions.size());
        assertEquals("mov r0, r1", block.instructions.get(0).text);
        assertEquals(4096L, block.instructions.get(0).address);
        assertEquals(1, block.outgoing.size());
        assertEquals(CfgEdgeKind.UNCONDITIONAL, block.outgoing.get(0).kind);
        assertEquals(true, block.outgoing.get(0).back);
        assertTrue(block.incoming.isEmpty());
    }
}