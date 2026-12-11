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

    @Test
    public void supportedCompareAndZeroFlagTestsUseTheirOperands() {
        assertContains(render("cmp w0, #7", "b.eq 0x2000"), "if (w0 == 7)");
        assertContains(render("cmp w0, w1", "b.ne 0x2000"), "if (w0 != w1)");
        assertContains(render("tst w0, #3", "b.eq 0x2000"), "if ((w0 & 3) == 0)");
        assertContains(render("tst w0, w1", "b.ne 0x2000"), "if ((w0 & w1) != 0)");
        assertContains(render("test eax, eax", "jz 0x2000"), "if ((eax & eax) == 0)");
        assertContains(render("test eax, eax", "jnz 0x2000"), "if ((eax & eax) != 0)");
    }

    @Test
    public void unsupportedTestFlagsStaySymbolic() {
        for (String cond : new String[]{"gt", "ge", "lt", "mi", "pl", "cs", "vs", "vc"}) {
            String text = render("tst w0, w1", "b." + cond + " 0x2000");
            assertContains(text, "if (cond_" + cond + "())");
            assertFalse(text, text.contains("(w0 & w1) != 0"));
        }
        assertContains(render("cmp w0, w1", "b.mi 0x2000"), "if (cond_mi())");
        assertContains(render("cmp w0, w1", "b.pl 0x2000"), "if (cond_pl())");
    }

    @Test
    public void teqAndCmnAreNotAndOrSubtractComparisons() {
        for (String mnemonic : new String[]{"teq", "cmn"}) {
            String text = render(mnemonic + " r0, r1", "beq 0x2000");
            assertContains(text, "/* " + mnemonic + " r0, r1 */");
            assertContains(text, "if (cond_eq())");
            assertFalse(text, text.contains("r0 & r1"));
            assertFalse(text, text.contains("r0 == r1"));
        }
    }

    @Test
    public void clobbersCallsAndUnmodelledCompareOperandsInvalidateFlags() {
        for (String middle : new String[]{"adds w2, w2, #1", "bl 0x3000",
                "mov w0, #9", "unknown w3", "cmn w2, w3", "teq w2, w3"}) {
            assertContains(render("cmp w0, w1", middle, "b.eq 0x2000"), "if (cond_eq())");
        }
        assertContains(render("cmp w0, w1, lsl #2", "b.eq 0x2000"), "if (cond_eq())");
        assertContains(render("tst w0, w1, lsl #2", "b.ne 0x2000"), "if (cond_ne())");
    }

    @Test
    public void flagsDoNotCrossBlockBoundaries() {
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x1000, 8, "demo", "demo", false, false);
        NativeAnalyzer.BasicBlock first = new NativeAnalyzer.BasicBlock(0x1000);
        first.instructions.add(new DisasmInsn(0x1000, 4, "cmp w0, w1"));
        NativeAnalyzer.BasicBlock second = new NativeAnalyzer.BasicBlock(0x1004);
        second.instructions.add(new DisasmInsn(0x1004, 4, "b.eq 0x2000"));
        function.blocks.add(first);
        function.blocks.add(second);
        assertContains(Pseudocode.render(function, null), "if (cond_eq())");
    }

    private static String render(String... instructions) {
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x1000, instructions.length * 4, "demo", "demo", false, false);
        NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(0x1000);
        for (int i = 0; i < instructions.length; i++) {
            block.instructions.add(new DisasmInsn(0x1000 + i * 4, 4, instructions[i]));
        }
        function.blocks.add(block);
        return Pseudocode.render(function, null);
    }

    private static void assertContains(String text, String expected) {
        assertTrue(text, text.contains(expected));
    }
}
