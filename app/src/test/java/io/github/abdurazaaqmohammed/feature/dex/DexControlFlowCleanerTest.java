package io.github.abdurazaaqmohammed.feature.dex;


import org.junit.Test;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

}
