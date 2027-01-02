package io.github.abdurazaaqmohammed.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.re.elf.JniNames;

public class JniNamesTest {

    @Test
    public void parsesPlainEntryPoint() {
        JniNames.Parsed parsed = JniNames.parse("Java_com_example_Foo_bar");
        assertNotNull(parsed);
        assertEquals("com.example.Foo", parsed.className);
        assertEquals("bar", parsed.methodName);
        assertEquals("com.example.Foo.bar()", parsed.display());
        assertNull(parsed.signature);
        assertTrue(parsed.parameterTypes.isEmpty());
    }

    @Test
    public void decodesEscapes() {
        JniNames.Parsed parsed = JniNames.parse("Java_com_example_Foo_my_1native_1method");
        assertNotNull(parsed);
        assertEquals("com.example.Foo", parsed.className);
        assertEquals("my_native_method", parsed.methodName);
    }

    @Test
    public void decodesOverloadSignature() {
        JniNames.Parsed parsed = JniNames.parse(
                "Java_com_example_Foo_bar__Ljava_lang_String_2I");
        assertNotNull(parsed);
        assertEquals("com.example.Foo", parsed.className);
        assertEquals("bar", parsed.methodName);
        assertEquals("Ljava/lang/String;I", parsed.signature);
        assertEquals(Arrays.asList("java.lang.String", "int"), parsed.parameterTypes);
        assertNull(parsed.returnType);
        assertEquals("com.example.Foo.bar(java.lang.String, int)", parsed.display());
    }

    @Test
    public void keepsRawSignatureForArrays() {
        JniNames.Parsed parsed = JniNames.parse("Java_a_B_c___3I");
        assertNotNull(parsed);
        assertEquals("[I", parsed.signature);
        assertEquals(Arrays.asList("int[]"), parsed.parameterTypes);
        assertNull(parsed.returnType);
    }

    @Test
    public void specialEntryPoints() {
        JniNames.Parsed onLoad = JniNames.parse("JNI_OnLoad");
        assertNotNull(onLoad);
        assertTrue(onLoad.special);
        assertEquals("JNI_OnLoad", onLoad.display());
        assertEquals("jint", onLoad.returnType);
        assertEquals("void", JniNames.parse("JNI_OnUnload").returnType);
        assertNull(JniNames.parse("Java_"));
        assertNull(JniNames.parse("native_entry"));
        assertNull(JniNames.parse(null));
    }

    @Test
    public void oneArgumentIsNeverTreatedAsAReturnType() {
        JniNames.Parsed parsed = JniNames.parse("Java_x_Y_z__I");
        assertNotNull(parsed);
        assertEquals(Arrays.asList("int"), parsed.parameterTypes);
        assertNull(parsed.returnType);
    }

    @Test
    public void specificationLongNameKeepsAllArguments() {
        JniNames.Parsed parsed = JniNames.parse("Java_pkg_Cls_f__ILjava_lang_String_2");
        assertNotNull(parsed);
        assertEquals(Arrays.asList("int", "java.lang.String"), parsed.parameterTypes);
        assertEquals("pkg.Cls.f(int, java.lang.String)", parsed.display());
        assertNull(parsed.returnType);
    }

    @Test
    public void emptyOverloadDescribesZeroArguments() {
        JniNames.Parsed parsed = JniNames.parse("Java_pkg_Cls_f__");
        assertNotNull(parsed);
        assertEquals("", parsed.signature);
        assertTrue(parsed.parameterTypes.isEmpty());
        assertNull(parsed.returnType);
    }

    @Test
    public void multiDimensionalArraysAndUnicodeNames() {
        JniNames.Parsed parsed = JniNames.parse(
                "Java_pkg_Outer_00024Inner__1run___3_3Ljava_lang_String_2_3J");
        assertNotNull(parsed);
        assertEquals("pkg.Outer$Inner", parsed.className);
        assertEquals("_run", parsed.methodName);
        assertEquals(Arrays.asList("java.lang.String[][]", "long[]"), parsed.parameterTypes);
        assertNull(parsed.returnType);
    }

    @Test
    public void rejectsVoidAndIncompleteParameterDescriptors() {
        for (String suffix : Arrays.asList("V", "_3V", "I_3", "Ljava_lang_String", "L_2")) {
            assertNull(suffix, JniNames.parse("Java_pkg_Cls_f__" + suffix));
        }
    }
}
