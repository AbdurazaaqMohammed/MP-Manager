package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import io.github.abdu.domain.editor.bytecode.AccessFlagRules;
import io.github.abdu.domain.editor.bytecode.AccessFlagRulesImpl;

/** Pure JVM tests for {@link AccessFlagRules}. */
public class AccessFlagRulesTest {
    private static final io.github.abdu.domain.editor.bytecode.AccessFlagRules svc_accessFlagRules = new io.github.abdu.domain.editor.bytecode.AccessFlagRulesImpl();


    @Test
    public void editableBitsMatchTargetsInCheckboxOrder() {
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_FINAL, Opcodes.ACC_SYNTHETIC},
                svc_accessFlagRules.editableBits(AccessFlagRules.Target.CLASS));
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE, Opcodes.ACC_PROTECTED,
                        Opcodes.ACC_VOLATILE, Opcodes.ACC_TRANSIENT, Opcodes.ACC_SYNTHETIC},
                svc_accessFlagRules.editableBits(AccessFlagRules.Target.FIELD));
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE, Opcodes.ACC_PROTECTED,
                        Opcodes.ACC_FINAL, Opcodes.ACC_SYNCHRONIZED, Opcodes.ACC_BRIDGE,
                        Opcodes.ACC_VARARGS, Opcodes.ACC_STRICT, Opcodes.ACC_SYNTHETIC},
                svc_accessFlagRules.editableBits(AccessFlagRules.Target.METHOD));
    }

    @Test
    public void editableMaskIsExactUnionOfEditableBits() {
        for (AccessFlagRules.Target target : AccessFlagRules.Target.values()) {
            int union = 0;
            for (int bit : svc_accessFlagRules.editableBits(target)) union |= bit;
            assertEquals(union, svc_accessFlagRules.editableMask(target));
        }
        assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                svc_accessFlagRules.editableMask(AccessFlagRules.Target.CLASS));
        // static, abstract, native and code-shape bits are never editable.
        int methodMask = svc_accessFlagRules.editableMask(AccessFlagRules.Target.METHOD);
        assertEquals(0, methodMask & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT
                | Opcodes.ACC_NATIVE));
    }

    @Test
    public void isVisibilityMatchesOnlySingleVisibilityBits() {
        assertTrue(svc_accessFlagRules.isVisibility(Opcodes.ACC_PUBLIC));
        assertTrue(svc_accessFlagRules.isVisibility(Opcodes.ACC_PRIVATE));
        assertTrue(svc_accessFlagRules.isVisibility(Opcodes.ACC_PROTECTED));
        assertFalse(svc_accessFlagRules.isVisibility(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE));
        assertFalse(svc_accessFlagRules.isVisibility(Opcodes.ACC_FINAL));
        assertFalse(svc_accessFlagRules.isVisibility(Opcodes.ACC_STATIC));
        assertFalse(svc_accessFlagRules.isVisibility(0));
        assertFalse(svc_accessFlagRules.isVisibility(-1));
    }

    @Test
    public void mergePreservesNonEditableBitsAndIgnoresNonEditableRequestedBits()
            throws Exception {
        int originalField = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_ENUM;
        int mergedField = svc_accessFlagRules.merge(AccessFlagRules.Target.FIELD,
                originalField, Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT);
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT
                        | Opcodes.ACC_STATIC | Opcodes.ACC_ENUM, mergedField);

        // Package-private (zero visibility) is valid.
        assertEquals(0, svc_accessFlagRules.merge(
                AccessFlagRules.Target.CLASS, 0, 0));
        // ACC_SUPER on a class is outside CLASS_MASK and survives.
        assertEquals(Opcodes.ACC_SUPER | Opcodes.ACC_FINAL,
                svc_accessFlagRules.merge(AccessFlagRules.Target.CLASS,
                        Opcodes.ACC_SUPER, Opcodes.ACC_FINAL | Opcodes.ACC_STATIC));
    }

    @Test
    public void mergeRejectsMultipleVisibilityFlags() throws Exception {
        assertMergeFails(AccessFlagRules.Target.METHOD, Opcodes.ACC_PUBLIC,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE,
                "Choose at most one of public, private or protected.");
        assertMergeFails(AccessFlagRules.Target.FIELD, 0,
                Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED,
                "Choose at most one of public, private or protected.");
        // Class mask only exposes ACC_PUBLIC: private/protected are masked out.
        assertEquals(Opcodes.ACC_PUBLIC, svc_accessFlagRules.merge(
                AccessFlagRules.Target.CLASS, 0,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    public void mergeRejectsFinalClassConflictsAndAllowsPlainFinalClass() throws Exception {
        int[] conflicts = {
                Opcodes.ACC_INTERFACE, Opcodes.ACC_ABSTRACT,
                Opcodes.ACC_ANNOTATION, Opcodes.ACC_MODULE
        };
        for (int conflict : conflicts) {
            assertMergeFails(AccessFlagRules.Target.CLASS,
                    Opcodes.ACC_PUBLIC | conflict, Opcodes.ACC_FINAL | Opcodes.ACC_PUBLIC,
                    "A final class cannot be an interface, abstract, annotation or module.");
        }
        assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                svc_accessFlagRules.merge(AccessFlagRules.Target.CLASS,
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_FINAL | Opcodes.ACC_PUBLIC));
    }

    @Test
    public void mergeRejectsFinalVolatileOnlyOnFields() throws Exception {
        // ACC_FINAL is preserved from original field (not in FIELD_MASK), so
        // requesting ACC_VOLATILE on a final field creates the JVMS conflict.
        assertMergeFails(AccessFlagRules.Target.FIELD,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_VOLATILE,
                "A field cannot be both final and volatile.");
        assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, svc_accessFlagRules.merge(
                AccessFlagRules.Target.FIELD, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL));
        assertEquals(Opcodes.ACC_VOLATILE, svc_accessFlagRules.merge(
                AccessFlagRules.Target.FIELD, 0, Opcodes.ACC_VOLATILE));
        // 0x40 is ACC_BRIDGE on methods, not ACC_VOLATILE: allowed with final.
        assertEquals(Opcodes.ACC_FINAL | Opcodes.ACC_BRIDGE,
                svc_accessFlagRules.merge(AccessFlagRules.Target.METHOD, 0,
                        Opcodes.ACC_FINAL | Opcodes.ACC_BRIDGE));
    }

    @Test
    public void hasCodeBoundaryFlags() {
        assertTrue(svc_accessFlagRules.hasCode(0));
        assertTrue(svc_accessFlagRules.hasCode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC));
        assertTrue(svc_accessFlagRules.hasCode(Opcodes.ACC_BRIDGE | Opcodes.ACC_VARARGS));
        assertFalse(svc_accessFlagRules.hasCode(Opcodes.ACC_ABSTRACT));
        assertFalse(svc_accessFlagRules.hasCode(Opcodes.ACC_NATIVE));
        assertFalse(svc_accessFlagRules.hasCode(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE));
    }

    private static void assertMergeFails(AccessFlagRules.Target target, int original,
                                         int requested, String expectedMessage)
            throws IOException {
        try {
            svc_accessFlagRules.merge(target, original, requested);
            fail("Expected merge rejection: " + expectedMessage);
        } catch (IOException expected) {
            assertEquals(expectedMessage, expected.getMessage());
        }
    }
}
