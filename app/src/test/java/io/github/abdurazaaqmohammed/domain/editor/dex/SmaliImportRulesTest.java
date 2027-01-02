package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.dex.SmaliImportRules;

/** Unit tests for {@link SmaliImportRules}. JUnit4 only. */
public class SmaliImportRulesTest {

    // --- isSmaliFile ---





    // --- isArchiveFile ---





    // --- stripSmaliSuffix ---





    // --- cleanPackage ---





    // --- buildTargetPath ---





    // --- isDexTypeDescriptor ---

    @Test
    public void isDexTypeDescriptor_acceptsValid() {
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("La0;"));
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("Lcom/example/Foo;"));
    }

    @Test
    public void isDexTypeDescriptor_rejectsPlain() {
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("a0;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("La0"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("la0;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(""));
    }

    @Test
    public void isDexTypeDescriptor_null() {
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(null));
    }

    @Test
    public void isDexTypeDescriptor_boundary() {
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("L;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("L"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(";"));
    }

    // --- buildTypeDescriptor ---




}
