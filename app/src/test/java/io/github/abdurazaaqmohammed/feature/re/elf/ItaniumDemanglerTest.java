package io.github.abdurazaaqmohammed.feature.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ItaniumDemanglerTest {

    @Test
    public void freeFunctionWithNoArgs() {
        assertEquals("foo()", ItaniumDemangler.demangle("_Z3foov"));
    }

    @Test
    public void freeFunctionWithPrimitiveArgs() {
        assertEquals("add(int, int)", ItaniumDemangler.demangle("_Z3addii"));
    }

    @Test
    public void nestedNameWithArg() {
        assertEquals("Foo::bar(int)", ItaniumDemangler.demangle("_ZN3Foo3barEi"));
    }

    @Test
    public void constMemberFunction() {
        assertEquals("Test::get() const", ItaniumDemangler.demangle("_ZNK4Test3getEv"));
    }

    @Test
    public void pointerToConstChar() {
        assertEquals("print(char const*)", ItaniumDemangler.demangle("_Z5printPKc"));
    }

    @Test
    public void pointerToVoid() {
        assertEquals("test(void*)", ItaniumDemangler.demangle("_Z4testPv"));
    }

    @Test
    public void plainCNamePassesThrough() {
        assertEquals("memcpy", ItaniumDemangler.demangle("memcpy"));
    }

    @Test
    public void unsupportedShapeFallsBackToRawName() {
        String raw = "_ZN3FooC1Ev";
        assertEquals(raw, ItaniumDemangler.demangle(raw));
    }

    @Test
    public void looksMangledOnlyForItaniumPrefix() {
        assertTrue(ItaniumDemangler.looksMangled("_Z3foov"));
        assertFalse(ItaniumDemangler.looksMangled("Java_com_example_Foo_bar"));
        assertFalse(ItaniumDemangler.looksMangled("_init"));
    }
}
