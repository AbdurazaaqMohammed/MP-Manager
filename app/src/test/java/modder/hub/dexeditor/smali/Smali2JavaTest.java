package modder.hub.dexeditor.smali;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

public class Smali2JavaTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static final String CALC_SMALI =
            ".class public Lcom/example/Calc;\n"
            + ".super Ljava/lang/Object;\n"
            + ".field private seed:I\n"
            + ".method public static sum(II)I\n"
            + "    .registers 3\n"
            + "    add-int v0, p0, p1\n"
            + "    return v0\n"
            + ".end method\n";

    private static final String MSG_SMALI =
            ".class public Lcom/example/Msg;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static text()Ljava/lang/String;\n"
            + "    .registers 1\n"
            + "    const-string v0, \"ok\"\n"
            + "    return-object v0\n"
            + ".end method\n";

    @Test
    public void translatesSmaliAcrossDexVersionsWithoutLeaking() throws Exception {
        String java35 = Smali2Java.translate(CALC_SMALI, 35);
        assertNotNull(java35);
        assertTrue(java35.contains("package com.example;"));
        assertTrue(java35.contains("class Calc"));
        assertTrue(java35.contains("sum("));

        String java39 = Smali2Java.translate(CALC_SMALI, 39);
        assertTrue(java39.contains("class Calc"));
    }

    @Test
    public void translatesClassDefAndDecompilesSingleClassFromDexFile() throws Exception {
        ClassDef calcDef = Smali.assemble(CALC_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        ClassDef msgDef = Smali.assemble(MSG_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);

        String direct = Smali2Java.translate(calcDef, 35);
        assertTrue(direct.contains("class Calc"));

        File dexFile = tempFolder.newFile("test.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        pool.internClass(calcDef);
        pool.internClass(msgDef);
        pool.writeTo(new FileDataStore(dexFile));

        String picked = Smali2Java.decompileClassFromFile(dexFile, "com.example.Msg");
        assertTrue(picked.contains("class Msg"));
        assertTrue(picked.contains("\"ok\""));

        String missing = Smali2Java.decompileClassFromFile(dexFile, "com.example.DoesNotExist");
        assertTrue(missing.startsWith("// Class not found:"));
    }

    @Test
    public void buildsReadablePseudoJavaFallbackWhenJadxFails() throws Exception {
        ClassDef calcDef = Smali.assemble(CALC_SMALI, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        String fallback = Smali2Java.buildPseudoJavaFallback(
                calcDef, new IllegalStateException("Simulated ART ServiceLoader failure"));
        assertTrue(fallback.contains("package com.example;"));
        assertTrue(fallback.contains("public class Calc"));
        assertTrue(fallback.contains("private int seed;"));
        assertTrue(fallback.contains("public static int sum(int arg0, int arg1)"));
        assertTrue(fallback.contains("Simulated ART ServiceLoader failure"));
        assertTrue(fallback.contains(".method public static sum(II)I"));
    }
}
