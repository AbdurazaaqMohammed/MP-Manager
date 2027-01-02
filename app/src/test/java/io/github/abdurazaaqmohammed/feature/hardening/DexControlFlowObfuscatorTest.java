package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.hardening.DexControlFlowObfuscator;

public class DexControlFlowObfuscatorTest {

    @Test public void wrapsEntryAndEveryReturn() throws Exception {
        File dir = Files.createTempDirectory("control-flow").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");

        assertEquals(1, DexControlFlowObfuscator.transformDexFile(in, out));
        assertTrue(out.isFile());

        DexBackedDexFile before = DexFileFactory.loadDexFile(in, null);
        DexBackedDexFile after = DexFileFactory.loadDexFile(out, null);
        Method original = namedMethod(findClass(before, "Lfixture/Flow;"), "value");
        Method rewritten = namedMethod(findClass(after, "Lfixture/Flow;"), "value");

        List<Instruction> beforeIns = instructions(original);
        List<Instruction> afterIns = instructions(rewritten);
        // Three entry instructions and three before each of the two returns.
        assertEquals(beforeIns.size() + 9, afterIns.size());
        assertEquals(Opcode.CONST_16, afterIns.get(0).getOpcode());
        assertEquals(Opcode.IF_EQZ, afterIns.get(1).getOpcode());
        assertEquals(Opcode.NOP, afterIns.get(2).getOpcode());
        assertEquals(Opcode.CONST_4, afterIns.get(3).getOpcode());
        assertTrue(((OffsetInstruction) afterIns.get(1)).getCodeOffset() > 0);
        // The opaque branch skips the one unreachable nop and lands on the original first instruction: 2 units for const/16 + 2 for if-eqz.
        assertEquals(3, ((OffsetInstruction) afterIns.get(1)).getCodeOffset());
        // Both branches use the spare local v2, never the return register v1.
        com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction pred =
                (com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction)
                        afterIns.get(1);
        assertEquals(2, pred.getRegisterA());
        com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction compare =
                (com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction)
                        afterIns.get(0);
        assertEquals(2, compare.getRegisterA());

        // Every return still reads the original return register.
        for (Instruction instruction : afterIns) {
            if (instruction.getOpcode() != Opcode.RETURN
                    && instruction.getOpcode() != Opcode.RETURN_OBJECT
                    && instruction.getOpcode() != Opcode.RETURN_WIDE) continue;
            assertEquals(1, ((com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction)
                    instruction).getRegisterA());
        }

        // Register count and the reachable body shape are preserved.
        assertEquals(original.getImplementation().getRegisterCount(),
                rewritten.getImplementation().getRegisterCount());
        assertEquals("value", rewritten.getName());
        assertTrue(rewritten.getImplementation().getInstructions().iterator()
                .hasNext());
    }

    @Test public void keepsMethodsWithoutSpareRegistersOrCode() throws Exception {
        File dir = Files.createTempDirectory("control-flow-skips").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");
        DexControlFlowObfuscator.transformDexFile(in, out);

        DexBackedDexFile before = DexFileFactory.loadDexFile(in, null);
        DexBackedDexFile after = DexFileFactory.loadDexFile(out, null);
        ClassDef beforeClass = findClass(before, "Lfixture/Flow;");
        ClassDef afterClass = findClass(after, "Lfixture/Flow;");

        Method tinyBefore = namedMethod(beforeClass, "tiny");
        Method tinyAfter = namedMethod(afterClass, "tiny");
        assertEquals(snapshot(tinyBefore), snapshot(tinyAfter));

        // The only local carries the return value: no scratch register is free.
        Method onlyReturnBefore = namedMethod(beforeClass, "onlyReturn");
        Method onlyReturnAfter = namedMethod(afterClass, "onlyReturn");
        assertEquals(snapshot(onlyReturnBefore), snapshot(onlyReturnAfter));

        Method abstractBefore = namedMethod(beforeClass, "skip");
        Method abstractAfter = namedMethod(afterClass, "skip");
        assertNull(abstractBefore.getImplementation());
        assertNull(abstractAfter.getImplementation());
    }

    @Test public void noEligibleMethodLeavesOutputAbsent() throws Exception {
        File dir = Files.createTempDirectory("control-flow-none").toFile();
        File smali = new File(dir, "Tiny.smali");
        Files.writeString(smali.toPath(), String.join("\n",
                ".class public final Lfixture/Tiny;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static nothing()V",
                "    .registers 0",
                "    return-void",
                ".end method",
                ""));
        File in = new File(dir, "tiny.dex");
        assemble(smali, in);
        File out = new File(dir, "patched.dex");

        assertEquals(0, DexControlFlowObfuscator.transformDexFile(in, out));
        assertFalse(out.exists());
    }

    @Test public void apkRoundTripReplacesDexAndKeepsAssets() throws Exception {
        File dir = Files.createTempDirectory("control-flow-apk").toFile();
        File dex = assembleFixture(dir);
        File apk = new File(dir, "fixture.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(Files.readAllBytes(dex.toPath()));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("assets/note.txt"));
            zip.write("keep-me".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        File output = new File(dir, "fixture-hardened.apk");
        DexControlFlowObfuscator.Result result =
                DexControlFlowObfuscator.apply(apk, output);
        assertEquals(output, result.output());
        assertEquals(1, result.methods());
        assertEquals(1, result.dexFiles());

        try (ZipFile zip = new ZipFile(output)) {
            ZipEntry classes = zip.getEntry("classes.dex");
            assertNotNull(classes);
            File extracted = new File(dir, "classes.dex");
            Files.write(extracted.toPath(), readAll(zip.getInputStream(classes)));
            DexBackedDexFile patched = DexFileFactory.loadDexFile(extracted, null);
            assertNotNull(findClass(patched, "Lfixture/Flow;"));
            ZipEntry note = zip.getEntry("assets/note.txt");
            assertNotNull(note);
            assertEquals("keep-me", new String(readAll(zip.getInputStream(note)),
                    StandardCharsets.UTF_8));
        }
    }

    private static File assembleFixture(File dir) throws IOException {
        File smali = new File(dir, "Flow.smali");
        Files.writeString(smali.toPath(), String.join("\n",
                ".class public Lfixture/Flow;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static value(I)I",
                "    .registers 4",
                "    const/4 v1, 0x1",
                "    if-eqz p0, :zero",
                "    add-int v1, v1, p0",
                "    return v1",
                "    :zero",
                "    const/4 v1, 0x0",
                "    return v1",
                ".end method",
                "",
                ".method public static onlyReturn(I)I",
                "    .registers 2",
                "    const/4 v0, 0x1",
                "    return v0",
                ".end method",
                "",
                ".method public static tiny()V",
                "    .registers 0",
                "    return-void",
                ".end method",
                "",
                ".method public abstract skip()V",
                ".end method",
                ""));
        File dex = new File(dir, "fixture.dex");
        assemble(smali, dex);
        return dex;
    }

    private static void assemble(File smali, File dex) throws IOException {
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dex.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        assertTrue(Smali.assemble(options, smali.getPath()));
    }

    private static List<Instruction> instructions(Method method) {
        List<Instruction> instructions = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            instructions.add(instruction);
        }
        return instructions;
    }

    private static List<String> snapshot(Method method) {
        List<String> snapshot = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            String value = instruction.getOpcode().name;
            if (instruction instanceof OffsetInstruction offset) {
                value += ":" + offset.getCodeOffset();
            }
            snapshot.add(value);
        }
        return snapshot;
    }

    private static Method namedMethod(ClassDef classDef, String name) {
        for (Method method : classDef.getMethods()) {
            if (method.getName().equals(name)) return method;
        }
        throw new AssertionError("Missing " + name);
    }

    private static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return classDef;
        }
        return null;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }
}
