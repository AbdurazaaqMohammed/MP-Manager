package io.github.abdurazaaqmohammed.feature.hardening;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableField;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction22t;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import dalvik.system.DexClassLoader;

/** Executes the injected helper and rewritten const-string sites on ART. */
public class StringEncryptorInstrumentedTest {
    private static final String TYPE = "Lfixture/StringIdentity;";
    private static final String SHARED = "identity-\uD800x\uDC00\u0000\uFFFF";
    private static final int PUBLIC_STATIC = AccessFlags.PUBLIC.getValue()
            | AccessFlags.STATIC.getValue();

    private static File work;
    private static List<String> values;
    private static Class<?> original;
    private static Class<?> patched;
    private static Method injectedDecoder;

    @BeforeClass public static void prepareRewrittenDex() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        work = new File(context.getCodeCacheDir(), "string-encryptor-" + System.nanoTime());
        assertTrue(work.mkdirs());
        values = new ArrayList<>(List.of("", "\u0000", "a\u0000b", "\t\r\n",
                "\u007F\u0080\u07FF\u0800\uD7FF\uE000\uFFFE\uFFFF",
                "\uD800", "\uDBFF", "\uDC00", "\uDFFF", "\uD83D\uDE00",
                "\uD800\uDC00", "\uDBFF\uDFFF", "\uDC00\uD800",
                "\uD800\uD800\uDC00\uDFFF", "x\uD800y\uDC00z"));
        char[] allUnits = new char[0x10000];
        for (int i = 0; i < allUnits.length; i++) allUnits[i] = (char) i;
        values.add(new String(allUnits));
        Random random = new Random(0x198C0DEL);
        for (int sample = 0; sample < 128; sample++) {
            char[] units = new char[random.nextInt(129)];
            for (int i = 0; i < units.length; i++) units[i] = (char) random.nextInt(0x10000);
            values.add(new String(units));
        }

        File input = writeFixture();
        File output = new File(work, "patched.dex");
        assertEquals(values.size() + 3, StringEncryptor.encryptDexFile(input, output,
                new StringEncryptor.Options(0)));
        // Android 14+ requires dynamically loaded DEX files to be read-only.
        assertTrue(input.setReadOnly());
        assertTrue(output.setReadOnly());
        DexClassLoader originalLoader = loader(input, "original-opt");
        DexClassLoader patchedLoader = loader(output, "patched-opt");
        original = originalLoader.loadClass("fixture.StringIdentity");
        patched = patchedLoader.loadClass("fixture.StringIdentity");
        assertSame(originalLoader, original.getClassLoader());
        assertSame(patchedLoader, patched.getClassLoader());
        Class<?> helper = patchedLoader.loadClass("mpmanager.inject.AutoCrypt");
        assertSame(patchedLoader, helper.getClassLoader());
        injectedDecoder = helper.getMethod(StringEncryptor.HELPER_NAME, String.class);
    }

    @AfterClass public static void cleanUp() {
        deleteTree(work);
    }

    @Test public void rewrittenDexExecutesExactUtf16AndPreservesOriginalIdentity() throws Exception {
        for (int i = 0; i < values.size(); i++) {
            String baseline = (String) original.getMethod("value" + i).invoke(null);
            Method site = patched.getMethod("value" + i);
            String actual = (String) site.invoke(null);
            assertArrayEquals("original fixture " + i, values.get(i).toCharArray(),
                    baseline.toCharArray());
            assertArrayEquals("rewritten fixture " + i, baseline.toCharArray(), actual.toCharArray());
            assertSame("original const-string identity " + i, baseline, actual);
            assertSame("repeated site " + i, actual, site.invoke(null));
        }
    }

    @Test public void equalSitesStaticFieldAndReferenceComparisonKeepIdentity() throws Exception {
        String originalField = (String) original.getField("literal").get(null);
        String patchedField = (String) patched.getField("literal").get(null);
        assertSame(SHARED, originalField);
        assertSame(originalField, patchedField);
        assertSame(patchedField, patched.getMethod("sharedFirst").invoke(null));
        // This site uses v255, exercising the generated invoke-static/range on ART.
        assertSame(patchedField, patched.getMethod("sharedSecond").invoke(null));
        for (Class<?> fixture : new Class<?>[]{original, patched}) {
            Method compare = fixture.getMethod("isShared", String.class);
            assertEquals(Boolean.TRUE, compare.invoke(null, originalField));
            assertEquals(Boolean.FALSE, compare.invoke(null, new String(originalField.toCharArray())));
        }
    }

    @Test public void injectedDecoderExecutesKnownVectorEveryKeyAndRandomUtf16() throws Exception {
        char[] vector = new char[]{0, 'A', 0x20AC, 0xD800, 0xDC00, 0xFFFF};
        String payload = "3a" + "3a3a" + "3a7b" + "1a96" + "e23a" + "e63a" + "c5c5";
        assertArrayEquals(vector, ((String) injectedDecoder.invoke(null, payload)).toCharArray());
        String edge = new String(new char[]{0, 0x7F, 0x80, 0x7FF, 0x800,
                0xD7FF, 0xD800, 'x', 0xDBFF, 0xDC00, 0xDFFF, 0xE000, 0xFFFF});
        String canonical = edge.intern();
        for (int key = 0; key <= 0xFF; key++) {
            String actual = (String) injectedDecoder.invoke(null, StringEncryptor.encode(edge, key));
            assertArrayEquals("key=" + key, edge.toCharArray(), actual.toCharArray());
            assertSame(canonical, actual);
        }
        Random random = new Random(0xD3C0198L);
        for (int sample = 0; sample < 256; sample++) {
            char[] units = new char[random.nextInt(129)];
            for (int i = 0; i < units.length; i++) units[i] = (char) random.nextInt(0x10000);
            String value = new String(units);
            String actual = (String) injectedDecoder.invoke(null,
                    StringEncryptor.encode(value, random.nextInt()));
            assertArrayEquals("sample=" + sample, units, actual.toCharArray());
            assertSame(value.intern(), actual);
        }
    }

    private static DexClassLoader loader(File dex, String directory) {
        File optimized = new File(work, directory);
        assertTrue(optimized.mkdirs());
        return new DexClassLoader(dex.getAbsolutePath(), optimized.getAbsolutePath(), null,
                StringEncryptorInstrumentedTest.class.getClassLoader());
    }

    private static File writeFixture() throws Exception {
        List<ImmutableMethod> methods = new ArrayList<>();
        // Direct DEX construction avoids UTF-8 fixture encoding corrupting surrogates.
        for (int i = 0; i < values.size(); i++) {
            methods.add(literalMethod("value" + i, values.get(i), 0));
        }
        methods.add(literalMethod("sharedFirst", SHARED, 0));
        methods.add(literalMethod("sharedSecond", SHARED, 255));
        methods.add(new ImmutableMethod(TYPE, "isShared",
                List.of(new ImmutableMethodParameter("Ljava/lang/String;", null, null)),
                "Z", PUBLIC_STATIC, null, null,
                new ImmutableMethodImplementation(2, List.of(
                        new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, 0,
                                new ImmutableStringReference(SHARED)),
                        // if-ne v0, p0, :different (four code units after this branch).
                        new ImmutableInstruction22t(Opcode.IF_NE, 0, 1, 4),
                        new ImmutableInstruction11n(Opcode.CONST_4, 0, 1),
                        new ImmutableInstruction11x(Opcode.RETURN, 0),
                        new ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                        new ImmutableInstruction11x(Opcode.RETURN, 0)), null, null)));
        ImmutableField literal = new ImmutableField(TYPE, "literal", "Ljava/lang/String;",
                PUBLIC_STATIC | AccessFlags.FINAL.getValue(),
                new ImmutableStringEncodedValue(SHARED), null, null);
        DexPool pool = new DexPool(Opcodes.forApi(23));
        pool.internClass(new ImmutableClassDef(TYPE, AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", null, null, null, List.of(literal), methods));
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        File dex = new File(work, "original.dex");
        try (FileOutputStream out = new FileOutputStream(dex)) {
            out.write(store.getData(), 0, store.getSize());
        }
        return dex;
    }

    private static ImmutableMethod literalMethod(String name, String value, int register) {
        return new ImmutableMethod(TYPE, name, null, "Ljava/lang/String;", PUBLIC_STATIC, null, null,
                new ImmutableMethodImplementation(register + 1, List.of(
                        new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, register,
                                new ImmutableStringReference(value)),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, register)), null, null));
    }

    private static void deleteTree(File file) {
        if (file == null) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
