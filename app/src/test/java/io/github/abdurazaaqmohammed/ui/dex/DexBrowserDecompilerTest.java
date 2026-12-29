package io.github.abdurazaaqmohammed.ui.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.re.dex.DexBrowserDecompiler;

public class DexBrowserDecompilerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static final String SMALI_MAIN =
            ".class public Lcom/browser/DemoMain;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static greet()Ljava/lang/String;\n"
            + "    .registers 1\n"
            + "    const-string v0, \"dex1\"\n"
            + "    return-object v0\n"
            + ".end method\n";

    private static final String SMALI_SECONDARY =
            ".class public Lcom/browser/SecondFeature;\n"
            + ".super Ljava/lang/Object;\n"
            + ".method public static value()I\n"
            + "    .registers 1\n"
            + "    const/16 v0, 0x2a\n"
            + "    return v0\n"
            + ".end method\n";

    @Test
    public void decompilesClassFromStandaloneDexAndMultiDexApkEntry() throws Exception {
        File dex1 = tempFolder.newFile("classes.dex");
        DexPool pool1 = new DexPool(Opcodes.forDexVersion(35));
        pool1.internClass(Smali.assemble(SMALI_MAIN, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool1.writeTo(new FileDataStore(dex1));

        File dex2 = tempFolder.newFile("classes2.dex");
        DexPool pool2 = new DexPool(Opcodes.forDexVersion(35));
        pool2.internClass(Smali.assemble(SMALI_SECONDARY, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool2.writeTo(new FileDataStore(dex2));

        String singleJava = DexBrowserDecompiler.decompileDexEntryClass(dex1, null, "Lcom/browser/DemoMain;");
        assertTrue(singleJava.contains("class DemoMain"));
        assertTrue(singleJava.contains("\"dex1\""));
        assertFalse(singleJava.contains("Fallback structured view"));
        assertTrue(singleJava.contains("return \"dex1\";"));

        File apk = tempFolder.newFile("multi.apk");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apk))) {
            zos.putNextEntry(new ZipEntry("classes.dex"));
            zos.write(Files.readAllBytes(dex1.toPath()));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("classes2.dex"));
            zos.write(Files.readAllBytes(dex2.toPath()));
            zos.closeEntry();
        }

        String apkSecondClass = DexBrowserDecompiler.decompileDexEntryClass(
                apk, "classes2.dex", "Lcom/browser/SecondFeature;");
        assertTrue(apkSecondClass.contains("class SecondFeature"));
        assertTrue(apkSecondClass.contains("42"));
        assertFalse(apkSecondClass.contains("Fallback structured view"));
        assertTrue(apkSecondClass.contains("return 42;"));
    }

    @Test
    public void missingInnerClassDoesNotDecompileOuterClass() throws Exception {
        File dex = tempFolder.newFile("outer.dex");
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        pool.internClass(Smali.assemble(SMALI_MAIN, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35));
        pool.writeTo(new FileDataStore(dex));

        String missing = DexBrowserDecompiler.decompileDexEntryClass(
                dex, null, "Lcom/browser/DemoMain$Missing;");
        assertTrue(missing.startsWith("// Class not found:"));
        assertFalse(missing.contains("class DemoMain"));

        String missingFromBytes = DexBrowserDecompiler.decompileDexBytesClass(
                Files.readAllBytes(dex.toPath()), "classes.dex", "Lcom/browser/DemoMain$Missing;");
        assertTrue(missingFromBytes.startsWith("// Class not found:"));
        assertFalse(missingFromBytes.contains("class DemoMain"));
    }

    @Test
    public void formatsSafeOutputFileAndPseudoJavaFallback() throws Exception {
        File outDir = tempFolder.newFolder("out");
        File f = DexBrowserDecompiler.buildSafeOutputFile(outDir, "Lcom/browser/../../Evil$Inner;");
        assertEquals(outDir, f.getParentFile());
        assertEquals("Evil$Inner.java", f.getName());

        ClassDef def = Smali.assemble(SMALI_MAIN, SharedSmaliUtils.ASSEMBLE_OPTIONS, 35);
        String fallback = DexBrowserDecompiler.buildPseudoJavaFallback(def, new RuntimeException("No JADX plugin"));
        assertTrue(fallback.contains("package com.browser;"));
        assertTrue(fallback.contains("public class DemoMain"));
        assertTrue(fallback.contains(".method public static greet()"));

        String oversized = "x".repeat(128);
        String truncated = DexBrowserDecompiler.truncateForPreview(oversized, 32);
        assertTrue(truncated.startsWith("x".repeat(32)));
        assertTrue(truncated.contains("Output truncated for UI preview"));

        File missingDir = new File(outDir, "nonexistent");
        File fallbackDir = new File(outDir, "writable_fallback");
        File chosen = DexBrowserDecompiler.resolveWritableOutputDir(missingDir, fallbackDir);
        assertEquals(fallbackDir, chosen);
        assertTrue(fallbackDir.isDirectory());
    }
}
