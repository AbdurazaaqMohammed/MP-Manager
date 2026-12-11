package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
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
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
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

    @Test public void payloadUsesFourHexDigitsPerUtf16CodeUnit() {
        String value = new String(new char[]{0, 'A', 0x20AC, 0xD800, 0xDC00, 0xFFFF});
        // Independent format vector: key, then XORed high/low bytes for each char.
        String payload = "3a" + "3a3a" + "3a7b" + "1a96" + "e23a" + "e63a" + "c5c5";
        assertEquals(payload, StringEncryptor.encode(value, 0x3A));
        assertArrayEquals(value.toCharArray(), StringEncryptor.decode(payload).toCharArray());
    }

    @Test public void utf16EdgesSurviveEveryByteKey() {
        for (String value : utf16Edges()) {
            for (int key = 0; key <= 0xFF; key++) {
                String payload = StringEncryptor.encode(value, key);
                assertEquals(2 + value.length() * 4, payload.length());
                assertArrayEquals("key=" + key, value.toCharArray(),
                        StringEncryptor.decode(payload).toCharArray());
            }
        }
    }

    @Test public void everyUtf16CodeUnitSurvivesTransport() {
        String value = everyCodeUnit();
        for (int key : new int[]{0, 0x5A, 0x80, 0xFF}) {
            assertArrayEquals(value.toCharArray(),
                    StringEncryptor.decode(StringEncryptor.encode(value, key)).toCharArray());
        }
    }

    @Test public void randomUtf16SequencesRoundTripWithoutNormalizingSurrogates() {
        Random random = new Random(0x198C0DEL);
        for (int sample = 0; sample < 1024; sample++) {
            char[] units = new char[random.nextInt(257)];
            for (int i = 0; i < units.length; i++) units[i] = (char) random.nextInt(0x10000);
            String value = new String(units);
            int key = random.nextInt(); // Also exercises byte masking of negative/wide keys.
            assertArrayEquals("sample=" + sample, units,
                    StringEncryptor.decode(StringEncryptor.encode(value, key)).toCharArray());
        }
    }

    @Test public void decodedValuesRetainInternedIdentityAcrossKeysAndCalls() {
        for (String value : utf16Edges()) {
            String canonical = new String(value.toCharArray()).intern();
            String firstPayload = StringEncryptor.encode(value, 0x11);
            String secondPayload = StringEncryptor.encode(value, 0xE2);
            String first = StringEncryptor.decode(firstPayload);
            assertSame(canonical, first);
            assertSame(first, StringEncryptor.decode(firstPayload));
            assertSame(first, StringEncryptor.decode(secondPayload));
        }
        assertSame("literal-identity", StringEncryptor.decode(
                StringEncryptor.encode("literal-identity", 0x5A)));
    }

    @Test public void rewrittenDexPreservesExactUtf16IncludingIsolatedSurrogates() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-code-units").toFile();
        List<String> values = new ArrayList<>(utf16Edges());
        values.add(everyCodeUnit());
        // Build the DEX from char[] values directly. UTF-8 smali fixture files
        // would replace isolated surrogates before the encryptor sees them.
        File in = codeUnitFixture(dir, values);
        DexBackedDexFile original = DexFileFactory.loadDexFile(in, null);
        for (Method method : findClass(original, "Lfixture/CodeUnits;").getDirectMethods()) {
            int index = Integer.parseInt(method.getName().substring(5));
            assertArrayEquals(values.get(index).toCharArray(), methodString(method).toCharArray());
        }
        File out = new File(dir, "patched.dex");
        assertEquals(values.size(), StringEncryptor.encryptDexFile(in, out,
                new StringEncryptor.Options(0)));
        DexBackedDexFile patched = DexFileFactory.loadDexFile(out, null);
        for (Method method : findClass(patched, "Lfixture/CodeUnits;").getDirectMethods()) {
            int index = Integer.parseInt(method.getName().substring(5));
            String payload = methodString(method);
            assertEquals(2 + values.get(index).length() * 4, payload.length());
            assertArrayEquals(values.get(index).toCharArray(),
                    StringEncryptor.decode(payload).toCharArray());
        }
    }

    @Test public void minLengthLeavesShortLiteralsAlone() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-min").toFile();
        File in = assembleFixture(dir);
        File out = new File(dir, "patched.dex");
        assertEquals(0, StringEncryptor.encryptDexFile(in, out,
                new StringEncryptor.Options(32)));
        assertFalse(out.exists());
    }

    @Test public void branchOverflowKeepsWholeMethodsWhileSupportedNeighborsSerialize() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-branches").toFile();
        File in = assembleBranchFixture(dir);
        File out = new File(dir, "patched.dex");
        // Only fits (two literals) and neighbor (one literal) count. The tentative
        // rewrites of both signed16 boundary methods must be discarded in full.
        assertEquals(3, StringEncryptor.encryptDexFile(in, out, null));
        assertBranchFixture(in, DexFileFactory.loadDexFile(out, null));
    }

    @Test public void apkBranchFallbackReportsOnlyCommittedEncryptionCounts() throws Exception {
        File dir = Files.createTempDirectory("string-encryptor-branches-apk").toFile();
        File in = assembleBranchFixture(dir);
        File apk = new File(dir, "branches.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(apk))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(Files.readAllBytes(in.toPath()));
            zip.closeEntry();
        }
        File output = new File(dir, "encrypted.apk");
        StringEncryptor.Result result = StringEncryptor.apply(apk, output, null);
        assertEquals(output, result.output());
        assertEquals(3, result.encrypted());
        assertEquals(2, result.methods());
        assertEquals(1, result.dexFiles());
        try (ZipFile zip = new ZipFile(output)) {
            assertBranchFixture(in, new DexBackedDexFile(Opcodes.forApi(21),
                    readAll(zip.getInputStream(zip.getEntry("classes.dex")))));
        }
    }

    private static File assembleBranchFixture(File dir) throws IOException {
        File smali = new File(dir, "Branches.smali");
        Files.writeString(smali.toPath(),
                ".class public Lfixture/Branches;\n.super Ljava/lang/Object;\n"
                + ".method public static forward(I)Ljava/lang/String;\n    .locals 1\n"
                + "    if-eqz p0, :far\n    const-string v0, \"x\"\n"
                + "    nop\n".repeat(32763)
                + "    :far\n    const-string v0, \"y\"\n    return-object v0\n.end method\n"
                + ".method public static backward(I)Ljava/lang/String;\n    .locals 1\n"
                + "    :near\n    const-string v0, \"backward\"\n" + "    nop\n".repeat(32766)
                + "    if-nez p0, :near\n    return-object v0\n.end method\n"
                + ".method public static fits(I)Ljava/lang/String;\n    .locals 1\n"
                + "    if-eqz p0, :far\n    const-string v0, \"fits-first\"\n"
                + "    nop\n".repeat(32758)
                + "    :far\n    const-string v0, \"fits-last\"\n    return-object v0\n.end method\n"
                + ".method public static neighbor()Ljava/lang/String;\n    .locals 1\n"
                + "    const-string v0, \"neighbor\"\n    return-object v0\n.end method\n");
        File dex = new File(dir, "branches.dex");
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dex.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        assertTrue(Smali.assemble(options, smali.getPath()));
        return dex;
    }

    private static void assertBranchFixture(File original, DexBackedDexFile patched) throws IOException {
        ClassDef before = findClass(DexFileFactory.loadDexFile(original, null), "Lfixture/Branches;");
        ClassDef after = findClass(patched, "Lfixture/Branches;");
        assertNotNull(after);
        for (String name : List.of("forward", "backward")) {
            Method oldMethod = namedMethod(before, name);
            Method kept = namedMethod(after, name);
            assertEquals(oldMethod.getImplementation().getRegisterCount(), kept.getImplementation().getRegisterCount());
            assertEquals(instructionSnapshot(oldMethod), instructionSnapshot(kept));
        }
        assertEquals(32767, branchOffset(namedMethod(after, "forward")));
        assertEquals(-32768, branchOffset(namedMethod(after, "backward")));
        assertEquals(32767, branchOffset(namedMethod(after, "fits")));
        assertEquals("fits-first", StringEncryptor.decode(methodString(namedMethod(after, "fits"))));
        assertEquals("neighbor", StringEncryptor.decode(methodString(namedMethod(after, "neighbor"))));
        assertEquals(3, countPayloadInstructions(patched));
    }

    private static Method namedMethod(ClassDef classDef, String name) {
        for (Method method : classDef.getMethods()) if (method.getName().equals(name)) return method;
        throw new AssertionError("Missing " + name);
    }

    private static int branchOffset(Method method) {
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            if (instruction.getOpcode().name.startsWith("if-")) {
                return ((OffsetInstruction) instruction).getCodeOffset();
            }
        }
        throw new AssertionError("Missing conditional in " + method.getName());
    }

    private static List<String> instructionSnapshot(Method method) {
        List<String> snapshot = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            String value = instruction.getOpcode().name;
            if (instruction instanceof OffsetInstruction offset) value += ":" + offset.getCodeOffset();
            if (instruction instanceof ReferenceInstruction reference) value += ":" + reference.getReference();
            snapshot.add(value);
        }
        return snapshot;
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

    @Test public void helperClassBuildsCharArrayAndInternsItsResult() throws Exception {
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
        assertEquals(1, decode.getParameterTypes().size());
        assertTrue(impl.getRegisterCount() >= 10);
        boolean sawCharConstructor = false;
        boolean sawIntern = false;
        for (Instruction instruction : impl.getInstructions()) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Object reference = ((ReferenceInstruction) instruction).getReference();
            if (!(reference instanceof MethodReference method)) continue;
            if (!"Ljava/lang/String;".equals(method.getDefiningClass())) continue;
            if ("<init>".equals(method.getName())
                    && method.getParameterTypes().equals(List.of("[C"))) sawCharConstructor = true;
            if ("intern".equals(method.getName()) && method.getParameterTypes().isEmpty()) {
                sawIntern = true;
            }
        }
        assertTrue("helper must construct String(char[])", sawCharConstructor);
        assertTrue("helper must intern the decoded literal", sawIntern);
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

    private static List<String> utf16Edges() {
        return List.of("", "\u0000", "a\u0000b\u0000", "\t\r\n",
                "\u007F\u0080\u07FF\u0800\uD7FF\uE000\uFFFE\uFFFF",
                "\uD800", "\uDBFF", "\uDC00", "\uDFFF", "\uD83D\uDE00",
                "\uD800\uDC00", "\uDBFF\uDFFF", "\uDC00\uD800",
                "\uD800\uD800\uDC00\uDFFF", "x\uD800y\uDC00z");
    }

    private static String everyCodeUnit() {
        char[] units = new char[0x10000];
        for (int i = 0; i < units.length; i++) units[i] = (char) i;
        return new String(units);
    }

    private static File codeUnitFixture(File dir, List<String> values) throws IOException {
        List<ImmutableMethod> methods = new ArrayList<>();
        int flags = AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue();
        for (int i = 0; i < values.size(); i++) {
            methods.add(new ImmutableMethod("Lfixture/CodeUnits;", "value" + i, null,
                    "Ljava/lang/String;", flags, null, null,
                    new ImmutableMethodImplementation(1, List.of(
                            new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, 0,
                                    new ImmutableStringReference(values.get(i))),
                            new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)), null, null)));
        }
        DexPool pool = new DexPool(Opcodes.forApi(21));
        pool.internClass(new ImmutableClassDef("Lfixture/CodeUnits;", AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", null, null, null, null, methods));
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        File dex = new File(dir, "code-units.dex");
        Files.write(dex.toPath(), Arrays.copyOf(store.getData(), store.getSize()));
        return dex;
    }

    private static String methodString(Method method) {
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            if (instruction instanceof ReferenceInstruction reference
                    && reference.getReference() instanceof StringReference string) {
                return string.getString();
            }
        }
        throw new AssertionError("No string constant in " + method.getName());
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
        if (value == null || value.length() < 2 || (value.length() - 2) % 4 != 0) return false;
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
