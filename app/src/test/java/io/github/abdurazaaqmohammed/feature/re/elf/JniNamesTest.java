package io.github.abdurazaaqmohammed.feature.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JniNamesTest {

    @Test
    public void identifiesJniExports() {
        assertTrue(JniNames.isJniExport("Java_com_example_Foo_bar"));
        assertTrue(JniNames.isJniExport("JNI_OnLoad"));
        assertTrue(JniNames.isJniExport("JNI_OnUnload"));
        assertFalse(JniNames.isJniExport("JNI_OnLoad_more"));
        assertFalse(JniNames.isJniExport("native_helper"));
        assertFalse(JniNames.isJniExport(null));
    }

    @Test
    public void decodesClassAndMethodPath() {
        assertEquals("com.example.Foo.bar",
                JniNames.decodePart("com_example_Foo_bar"));
    }

    @Test
    public void decodesEscapedUnderscores() {
        assertEquals("a_b.c",
                JniNames.decodePart("a_1b_c"));
    }

    @Test
    public void decodesObjectArgumentSignature() {
        assertEquals("com.example.Foo.bar(java.lang.String)",
                JniNames.describe("Java_com_example_Foo_bar__Ljava_lang_String_2"));
    }

    @Test
    public void decodesPrimitiveArgumentList() {
        assertEquals("int, int", JniNames.decodeSignature("II"));
    }

    @Test
    public void decodesArrayArgument() {
        assertEquals("int[]", JniNames.decodeSignature("_3I"));
    }

    @Test
    public void keepsSpecialRuntimeExportsAsIs() {
        assertEquals("JNI_OnLoad", JniNames.describe("JNI_OnLoad"));
        assertEquals("JNI_OnUnload", JniNames.describe("JNI_OnUnload"));
    }

    @Test
    public void nonJniNamePassesThrough() {
        assertEquals("plain_symbol", JniNames.describe("plain_symbol"));
    }
}
