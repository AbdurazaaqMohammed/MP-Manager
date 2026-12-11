package io.github.abdurazaaqmohammed.feature.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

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
        assertEquals(Arrays.asList("java.lang.String"), parsed.parameterTypes);
        assertEquals("int", parsed.returnType);
    }

    @Test
    public void keepsRawSignatureForArrays() {
        JniNames.Parsed parsed = JniNames.parse("Java_a_B_c___3I");
        assertNotNull(parsed);
        assertEquals("[I", parsed.signature);
        assertEquals(0, parsed.parameterTypes.size());
        assertEquals("int[]", parsed.returnType);
    }

    @Test
    public void specialEntryPoints() {
        JniNames.Parsed onLoad = JniNames.parse("JNI_OnLoad");
        assertNotNull(onLoad);
        assertTrue(onLoad.special);
        assertEquals("JNI_OnLoad", onLoad.display());
        assertNull(JniNames.parse("Java_"));
        assertNull(JniNames.parse("native_entry"));
        assertNull(JniNames.parse(null));
    }

    @Test
    public void overloadsWithOnlyReturnTypeParse() {
        JniNames.Parsed parsed = JniNames.parse("Java_x_Y_z__I");
        assertNotNull(parsed);
        assertTrue(parsed.parameterTypes.isEmpty());
        assertEquals("int", parsed.returnType);
    }
}
