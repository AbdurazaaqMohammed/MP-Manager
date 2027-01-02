package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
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
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.hardening.DexDebugGuard;

public class DexDebugGuardTest {

    @Test public void createsClinitAndInjectsGuardWhenAbsent() throws Exception {
        File dir = Files.createTempDirectory("debug-guard-create").toFile();
        File in = assembleApp(dir, false);
        File out = new File(dir, "patched.dex");

        assertTrue(DexDebugGuard.transformDexFile(in, out, "Lfixture/App;"));

        DexBackedDexFile dex = DexFileFactory.loadDexFile(out, null);
        assertNotNull(findClass(dex, DexDebugGuard.HELPER_TYPE));
        ClassDef app = findClass(dex, "Lfixture/App;");
        Method clinit = namedMethod(app, "<clinit>");
        assertEquals(AccessFlags.STATIC.getValue() | AccessFlags.CONSTRUCTOR.getValue(),
                clinit.getAccessFlags());
        List<Instruction> body = instructions(clinit);
        assertEquals(2, body.size());
        assertGuardCall(body.get(0));
        assertEquals(Opcode.RETURN_VOID, body.get(1).getOpcode());

        // A second pass sees the guard and leaves the method alone.
        File again = new File(dir, "patched-again.dex");
        assertTrue(DexDebugGuard.transformDexFile(out, again, "Lfixture/App;"));
        Method twice = namedMethod(findClass(DexFileFactory.loadDexFile(again, null),
                "Lfixture/App;"), "<clinit>");
        assertEquals(2, instructions(twice).size());
    }

    @Test public void prependsGuardToExistingClinit() throws Exception {
        File dir = Files.createTempDirectory("debug-guard-existing").toFile();
        File in = assembleApp(dir, true);
        File out = new File(dir, "patched.dex");

        assertTrue(DexDebugGuard.transformDexFile(in, out, "Lfixture/App;"));

        DexBackedDexFile dex = DexFileFactory.loadDexFile(out, null);
        Method clinit = namedMethod(findClass(dex, "Lfixture/App;"), "<clinit>");
        List<Instruction> body = instructions(clinit);
        assertEquals(4, body.size());
        assertGuardCall(body.get(0));
        assertEquals(Opcode.CONST_4, body.get(1).getOpcode());
        assertEquals(Opcode.SPUT, body.get(2).getOpcode());
        assertEquals(Opcode.RETURN_VOID, body.get(3).getOpcode());
        // The original initializer still runs after the guard.
        assertEquals("ready", ((com.android.tools.smali.dexlib2.iface.reference.FieldReference)
                ((ReferenceInstruction) body.get(2)).getReference()).getName());
    }

    @Test public void absentApplicationClassSkipsWithoutOutput() throws Exception {
        File dir = Files.createTempDirectory("debug-guard-absent").toFile();
        File smali = new File(dir, "Other.smali");
        Files.writeString(smali.toPath(), String.join("\n",
                ".class public Lfixture/Other;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static one()I",
                "    .registers 1",
                "    const/4 v0, 0x1",
                "    return v0",
                ".end method",
                ""));
        File in = new File(dir, "other.dex");
        assemble(smali, in);
        File out = new File(dir, "patched.dex");

        assertFalse(DexDebugGuard.transformDexFile(in, out, "Lfixture/App;"));
        assertFalse(out.exists());

        DexDebugGuard.Result result = DexDebugGuard.apply(
                writeApk(dir, in), new File(dir, "hardened.apk"), "Lfixture/App;");
        assertEquals(null, result.output());
        assertFalse(new File(dir, "hardened.apk").exists());
    }

    @Test public void apkRoundTripReplacesDexAndKeepsAssets() throws Exception {
        File dir = Files.createTempDirectory("debug-guard-apk").toFile();
        File dex = assembleApp(dir, false);
        File apk = writeApk(dir, dex);
        File output = new File(dir, "hardened.apk");

        DexDebugGuard.Result result = DexDebugGuard.apply(apk, output, "Lfixture/App;");
        assertEquals(output, result.output());
        assertEquals("Lfixture/App;", result.applicationClass());

        try (ZipFile zip = new ZipFile(output)) {
            ZipEntry classes = zip.getEntry("classes.dex");
            assertNotNull(classes);
            File extracted = new File(dir, "classes.dex");
            Files.write(extracted.toPath(), readAll(zip.getInputStream(classes)));
            DexBackedDexFile patched = DexFileFactory.loadDexFile(extracted, null);
            assertNotNull(findClass(patched, DexDebugGuard.HELPER_TYPE));
            Method clinit = namedMethod(findClass(patched, "Lfixture/App;"), "<clinit>");
            assertGuardCall(instructions(clinit).get(0));
            ZipEntry note = zip.getEntry("assets/note.txt");
            assertNotNull(note);
            assertEquals("keep-me", new String(readAll(zip.getInputStream(note)),
                    StandardCharsets.UTF_8));
        }
    }

    private static void assertGuardCall(Instruction instruction) {
        assertEquals(Opcode.INVOKE_STATIC, instruction.getOpcode());
        MethodReference reference = (MethodReference)
                ((ReferenceInstruction) instruction).getReference();
        assertEquals(DexDebugGuard.HELPER_TYPE, reference.getDefiningClass());
        assertEquals(DexDebugGuard.HELPER_METHOD, reference.getName());
        assertTrue(reference.getParameterTypes().isEmpty());
        assertEquals("V", reference.getReturnType());
    }

    private static File assembleApp(File dir, boolean withExistingClinit) throws IOException {
        File smali = new File(dir, "App.smali");
        StringBuilder source = new StringBuilder(String.join("\n",
                ".class public Lfixture/App;",
                ".super Landroid/app/Application;",
                "",
                ".field static ready:Z",
                "",
                ".method public constructor <init>()V",
                "    .registers 1",
                "    invoke-direct {p0}, Landroid/app/Application;-><init>()V",
                "    return-void",
                ".end method",
                ""));
        if (withExistingClinit) {
            source.append(String.join("\n",
                    "",
                    ".method static constructor <clinit>()V",
                    "    .registers 1",
                    "    const/4 v0, 0x1",
                    "    sput v0, Lfixture/App;->ready:Z",
                    "    return-void",
                    ".end method",
                    ""));
        }
        Files.writeString(smali.toPath(), source.toString());
        File dex = new File(dir, "app.dex");
        assemble(smali, dex);
        return dex;
    }

    private static File writeApk(File dir, File dex) throws IOException {
        File apk = new File(dir, "fixture.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(Files.readAllBytes(dex.toPath()));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("assets/note.txt"));
            zip.write("keep-me".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return apk;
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
