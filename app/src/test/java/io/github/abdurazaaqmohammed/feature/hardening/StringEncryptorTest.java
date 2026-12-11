package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class StringEncryptorTest {

    @Test public void encryptsEveryLiteralAndInjectsHelper() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");

        int encrypted = StringEncryptor.encryptDexFile(in, out, StringEncryptor.Options.defaults());
        assertEquals(4, encrypted);
        assertTrue(out.isFile());

        byte[] bytes = Files.readAllBytes(out.toPath());
        assertFalse(new String(bytes, StandardCharsets.ISO_8859_1).contains("hello-bench-6767"));
        assertFalse(new String(bytes, StandardCharsets.ISO_8859_1).contains("branch-string"));
        assertFalse(new String(bytes, StandardCharsets.ISO_8859_1).contains("main-string"));

        DexBackedDexFile dex = DexFileFactory.loadDexFile(out, null);
        assertNotNull(findClass(dex, StringEncryptor.HELPER_TYPE));
        assertEquals(4, countPayloadInstructions(dex));
    }

    @Test public void encryptsLiteralsHeldInHighRegisters() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-wide").toFile();
        File in = assembleHighRegisterFixture(dir);
        File out = new File(dir, "patched.dex");

        // Regression: a 35c invoke cannot address v21; the range form must.
        assertEquals(1, StringEncryptor.encryptDexFile(in, out, null));

        DexBackedDexFile dex = DexFileFactory.loadDexFile(out, null);
        assertEquals(1, countPayloadInstructions(dex));
        boolean sawRangeInvoke = false;
        for (ClassDef classDef : dex.getClasses()) {
            if (StringEncryptor.HELPER_TYPE.equals(classDef.getType())) continue;
            for (Method method : allMethods(classDef)) {
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (Instruction instruction : impl.getInstructions()) {
                    if (instruction.getOpcode() == Opcode.INVOKE_STATIC_RANGE) sawRangeInvoke = true;
                }
            }
        }
        assertTrue(sawRangeInvoke);
    }

    @Test public void payloadDecodesToOriginalWithUnicode() {
        String value = "bench-6767 — h\u00e9llo \u043f\u0440\u0438\u0432\u0435\u0442 \ud83d\ude00";
        String payload = StringEncryptor.encode(value, 0x3A);
        assertTrue(payload.startsWith("3a"));
        assertFalse(payload.contains("bench"));
        assertEquals(value, StringEncryptor.decode(payload));
    }

    @Test public void payloadChangesWithKey() {
        String value = "same literal";
        String first = StringEncryptor.encode(value, 0x11);
        String second = StringEncryptor.encode(value, 0x22);
        assertFalse(first.substring(2).equals(second.substring(2)));
        assertEquals(value, StringEncryptor.decode(first));
        assertEquals(value, StringEncryptor.decode(second));
    }

    @Test public void minLengthLeavesShortLiteralsAlone() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-min").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");
        assertEquals(0, StringEncryptor.encryptDexFile(in, out,
                new StringEncryptor.Options(32)));
        assertFalse(out.exists());
    }

    @Test public void secondPassIsRefused() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-twice").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");
        assertEquals(4, StringEncryptor.encryptDexFile(in, out, null));
        IOException error = assertThrows(IOException.class,
                () -> StringEncryptor.encryptDexFile(out, new File(dir, "again.dex"), null));
        assertTrue(error.getMessage().contains("already contains"));
    }

    @Test public void helperClassKeepsItsSingleRegisterDecoder() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-helper").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");
        StringEncryptor.encryptDexFile(in, out, null);
        DexBackedDexFile dex = DexFileFactory.loadDexFile(out, null);
        ClassDef helper = findClass(dex, StringEncryptor.HELPER_TYPE);
        assertNotNull(helper);
        Method decode = null;
        for (Method method : helper.getDirectMethods()) {
            if (StringEncryptor.HELPER_NAME.equals(method.getName())) decode = method;
        }
        assertNotNull(decode);
        MethodImplementation impl = decode.getImplementation();
        assertNotNull(impl);
        assertTrue(impl.getRegisterCount() >= 8);
    }

    @Test public void apkRoundTripReplacesDexAndKeepsOtherEntries() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-apk").toFile();
        File dex = assembleFixture(dir);
        File apk = new File(dir, "fixture.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            ZipEntry manifest = new ZipEntry("AndroidManifest.xml");
            manifest.setMethod(ZipEntry.STORED);
            byte[] manifestBytes = new byte[64];
            manifest.setSize(manifestBytes.length);
            manifest.setCrc(crc32(manifestBytes));
            zip.putNextEntry(manifest);
            zip.write(manifestBytes);
            zip.closeEntry();

            ZipEntry classes = new ZipEntry("classes.dex");
            zip.putNextEntry(classes);
            zip.write(Files.readAllBytes(dex.toPath()));
            zip.closeEntry();

            ZipEntry extra = new ZipEntry("assets/note.txt");
            zip.putNextEntry(extra);
            zip.write("keep-me".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        File output = new File(dir, "fixture-encrypted.apk");
        StringEncryptor.Result result = StringEncryptor.apply(apk, output, null);
        assertEquals(4, result.encrypted());
        assertEquals(3, result.methods());
        assertEquals(1, result.dexFiles());
        assertEquals(output, result.output());

        try (ZipFile zip = new ZipFile(output)) {
            ZipEntry classes = zip.getEntry("classes.dex");
            assertNotNull(classes);
            byte[] patched = readAll(zip.getInputStream(classes));
            String text = new String(patched, StandardCharsets.ISO_8859_1);
            assertFalse(text.contains("hello-bench-6767"));
            assertFalse(text.contains("branch-string"));
            assertFalse(text.contains("main-string"));
            ZipEntry extra = zip.getEntry("assets/note.txt");
            assertNotNull(extra);
            assertEquals("keep-me", new String(readAll(zip.getInputStream(extra)),
                    StandardCharsets.UTF_8));
        }

        IOException error = assertThrows(IOException.class,
                () -> StringEncryptor.apply(output, new File(dir, "again.apk"), null));
        assertTrue(error.getMessage().contains("already contains"));
    }

    private static File assembleHighRegisterFixture(File dir) throws IOException {
        File wide = new File(dir, "Wide.smali");
        Files.writeString(wide.toPath(), String.join("\n",
                ".class public final Lfixture/Wide;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static take()Ljava/lang/String;",
                "    .registers 22",
                "    const-string v21, \"wide-register-string\"",
                "    return-object v21",
                ".end method",
                ""));
        File dex = new File(dir, "wide.dex");
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dex.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        assertTrue(Smali.assemble(options, wide.getPath()));
        return dex;
    }

    private static long crc32(byte[] bytes) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(bytes);
        return crc.getValue();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        return out.toByteArray();
    }

    private static int countPayloadInstructions(DexBackedDexFile dex) {
        int count = 0;
        for (ClassDef classDef : dex.getClasses()) {
            if (StringEncryptor.HELPER_TYPE.equals(classDef.getType())) continue;
            for (Method method : allMethods(classDef)) {
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (Instruction instruction : impl.getInstructions()) {
                    Opcode opcode = instruction.getOpcode();
                    if (opcode == Opcode.CONST_STRING_JUMBO && instruction instanceof ReferenceInstruction) {
                        Object ref = ((ReferenceInstruction) instruction).getReference();
                        if (ref instanceof StringReference
                                && isHexPayload(((StringReference) ref).getString())) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }

    private static boolean isHexPayload(String value) {
        if (value == null || value.length() < 2 || (value.length() - 2) % 2 != 0) return false;
        for (int i = 0; i < value.length(); i++) {
            if (Character.digit(value.charAt(i), 16) < 0) return false;
        }
        return true;
    }

    private static List<Method> allMethods(ClassDef classDef) {
        java.util.ArrayList<Method> methods = new java.util.ArrayList<>();
        for (Method method : classDef.getDirectMethods()) methods.add(method);
        for (Method method : classDef.getVirtualMethods()) methods.add(method);
        return methods;
    }

    private static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return classDef;
        }
        return null;
    }

    private static File assembleFixture(File dir) throws IOException {
        File greeter = new File(dir, "Greeter.smali");
        Files.writeString(greeter.toPath(), String.join("\n",
                ".class public final Lfixture/Greeter;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static greet()Ljava/lang/String;",
                "    .registers 1",
                "    const-string v0, \"hello-bench-6767\"",
                "    return-object v0",
                ".end method",
                "",
                ".method public static branchy(Ljava/lang/String;)Ljava/lang/String;",
                "    .registers 2",
                "    const-string v0, \"branch-string\"",
                "    if-eqz p0, :skip",
                "    const-string v0, \"other-branch\"",
                "    :skip",
                "    return-object v0",
                ".end method",
                ""));
        File main = new File(dir, "Main.smali");
        Files.writeString(main.toPath(), String.join("\n",
                ".class public final Lfixture/Main;",
                ".super Ljava/lang/Object;",
                "",
                ".method public static main([Ljava/lang/String;)V",
                "    .registers 2",
                "    sget-object v0, Ljava/lang/System;->out:Ljava/io/PrintStream;",
                "    const-string v1, \"main-string\"",
                "    invoke-virtual {v0, v1}, Ljava/io/PrintStream;->println(Ljava/lang/String;)V",
                "    return-void",
                ".end method",
                ""));
        File dex = new File(dir, "fixture.dex");
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dex.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        assertTrue(Smali.assemble(options, greeter.getPath(), main.getPath()));
        return dex;
    }
}
