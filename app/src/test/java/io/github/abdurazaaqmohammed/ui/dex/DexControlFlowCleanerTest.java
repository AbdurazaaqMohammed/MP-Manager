package io.github.abdurazaaqmohammed.ui.dex;


import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.smali.SmaliOptions;
import com.android.tools.smali.smali2.Smali;

import org.junit.Test;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import io.github.abdurazaaqmohammed.re.dex.DexControlFlowCleaner;

public class DexControlFlowCleanerTest {

    @Test
    public void eliminatesNopSledsGotoChainsFallthroughsAndDeadCode() {
        String obfuscated = ".class public Lcom/test/Obf;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public static run()V\n"
                + "    .registers 1\n"
                + "    nop\n"
                + "    goto :trampoline\n"
                + "    const/4 v0, 0x1\n"
                + "    :trampoline\n"
                + "    goto :real\n"
                + "    :real\n"
                + "    return-void\n"
                + "    const/4 v0, 0x2\n"
                + ".end method\n";

        String cleaned = DexControlFlowCleaner.cleanSmaliControlFlow(obfuscated);
        assertFalse(cleaned.contains("\n    nop\n"));
        assertFalse(cleaned.contains("const/4 v0, 0x1"));
        assertFalse(cleaned.contains("const/4 v0, 0x2"));
        assertTrue(cleaned.contains("goto :real"));
        assertTrue(cleaned.contains("return-void"));
    }

    @Test
    public void preservesWideGotoVariantsWhenCollapsingTrampolines() {
        String obfuscated = ".class public Lcom/test/Obf;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public static run()V\n"
                + "    .registers 1\n"
                + "    goto/16 :trampoline\n"
                + "    :trampoline\n"
                + "    goto/32 :real\n"
                + "    :real\n"
                + "    return-void\n"
                + ".end method\n";

        String cleaned = DexControlFlowCleaner.cleanSmaliControlFlow(obfuscated);

        // Collapsing must not downgrade the width: the farther target may
        // overflow the 8-bit goto form.
        assertTrue(cleaned.contains("goto/16 :real"));
        assertFalse(cleaned.contains("goto :real"));
    }

    @Test
    public void cleanedFarTrampolineStillAssemblesWithBundledAssembler() throws Exception {
        // A plain goto to a near trampoline whose target lies >127 code units
        // away: collapsing the chain rewrites it to the far label as a plain
        // goto. Verified against the bundled smali2 assembler, which widens
        // the instruction to goto/16 at assembly time, so the cleaned text
        // must assemble successfully.
        StringBuilder sb = new StringBuilder();
        sb.append(".class public Lcom/test/Obf;\n");
        sb.append(".super Ljava/lang/Object;\n");
        sb.append(".method public static run()V\n");
        sb.append("    .registers 2\n");
        sb.append("    goto :trampoline\n");
        sb.append("    :trampoline\n");
        sb.append("    goto/16 :real\n");
        sb.append("    :other\n");
        for (int i = 0; i < 200; i++) {
            sb.append("    const/4 v0, 0x1\n");
        }
        sb.append("    :real\n");
        sb.append("    return-void\n");
        sb.append(".end method\n");

        String cleaned = DexControlFlowCleaner.cleanSmaliControlFlow(sb.toString());
        assertTrue(cleaned.contains("goto :real"));

        ClassDef assembled = Smali.assemble(cleaned, new SmaliOptions(), 35);
        assertNotNull(assembled);
    }

}
