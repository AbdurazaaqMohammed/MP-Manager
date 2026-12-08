package io.github.abdurazaaqmohammed.feature.dex;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import modder.hub.dexeditor.smali.SharedSmaliUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DexControlFlowCleanerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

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
    public void searchesMultipleDexFilesWithAutomaticDeduplication() throws Exception {
        String sharedClass = ".class public Lcom/dup/SharedClass;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public static secretToken()Ljava/lang/String;\n"
                + "    .registers 1\n"
                + "    const-string v0, \"needle_value\"\n"
                + "    return-object v0\n"
                + ".end method\n";
        String uniqueClass = ".class public Lcom/dup/UniqueSecond;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public static other()Ljava/lang/String;\n"
                + "    .registers 1\n"
                + "    const-string v0, \"needle_value\"\n"
                + "    return-object v0\n"
                + ".end method\n";

        File dex1 = tempFolder.newFile("classes.dex");
        DexPool pool1 = new DexPool(Opcodes.forDexVersion(35));
        pool1.internClass(Smali.assemble(sharedClass, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool1.writeTo(new FileDataStore(dex1));

        File dex2 = tempFolder.newFile("classes2.dex");
        DexPool pool2 = new DexPool(Opcodes.forDexVersion(35));
        pool2.internClass(Smali.assemble(sharedClass, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool2.internClass(Smali.assemble(uniqueClass, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool2.writeTo(new FileDataStore(dex2));

        List<DexControlFlowCleaner.SearchHit> hits =
                DexControlFlowCleaner.searchMultiDexDeduplicated(Arrays.asList(dex1, dex2), "needle_value");
        assertEquals(2, hits.size());
        assertEquals("classes.dex", hits.get(0).dexName);
        assertEquals("Lcom/dup/SharedClass;", hits.get(0).classDescriptor);
        assertEquals("classes2.dex", hits.get(1).dexName);
        assertEquals("Lcom/dup/UniqueSecond;", hits.get(1).classDescriptor);
    }
}
