package io.github.abdurazaaqmohammed.feature.re.pseudocode;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;

/** Structural pseudocode: labels, calls, conditional branches and never bts. */
public class PseudocodeTest {

    @Test
    public void rendersCallsBranchesAndReturns() {
        NativeAnalyzer.Function target = new NativeAnalyzer.Function(
                0x2000, 16, "target", "target", false, false);
        Map<Long, NativeAnalyzer.Function> byAddress = new HashMap<>();
        byAddress.put(0x2000L, target);

        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x1000, 32, "demo", "demo", true, false);
        NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(0x1000);
        block.instructions.add(new DisasmInsn(0x1000, 4, "bl 0x2000"));
        block.instructions.add(new DisasmInsn(0x1004, 4, "cbz x0, 0x1010"));
        block.instructions.add(new DisasmInsn(0x1008, 4, "ret"));
        function.blocks.add(block);
        function.instructionCount = 3;

        String text = Pseudocode.render(function, byAddress);
        assertTrue(text, text.contains("void demo(void) {"));
        assertTrue(text, text.contains("target();"));
        assertTrue(text, text.contains("if (x0 == 0) goto L_1010;"));
        assertTrue(text, text.contains("return;"));
    }

    @Test
    public void x86BitTestIsNotMistakenForABranch() {
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x3000, 8, "bits", "bits", false, false);
        NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(0x3000);
        block.instructions.add(new DisasmInsn(0x3000, 4, "bts rax, 0x1"));
        function.blocks.add(block);

        String text = Pseudocode.render(function, null);
        assertFalse(text, text.contains("cond_ts"));
        assertTrue(text, text.contains("/* bts rax, 0x1 */"));
    }

    @Test
    public void identifiersAreSanitised() {
        assertTrue(Pseudocode.identifier("Java_com_example_Native_run")
                .equals("Java_com_example_Native_run"));
        assertTrue(Pseudocode.identifier("9lives").startsWith("sub_"));
        assertTrue(Pseudocode.identifier("").equals("sub_unknown"));
    }
}
