package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.objectweb.asm.Opcodes;

import java.io.IOException;

/** Pure JVM tests for {@link AccessFlagRules}. */
public class AccessFlagRulesTest {

    @Test
    public void editableBitsMatchTargetsInCheckboxOrder() {
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_FINAL, Opcodes.ACC_SYNTHETIC},
                AccessFlagRules.editableBits(AccessFlagRules.Target.CLASS));
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE, Opcodes.ACC_PROTECTED,
                        Opcodes.ACC_VOLATILE, Opcodes.ACC_TRANSIENT, Opcodes.ACC_SYNTHETIC},
                AccessFlagRules.editableBits(AccessFlagRules.Target.FIELD));
        assertArrayEquals(new int[]{
                        Opcodes.ACC_PUBLIC, Opcodes.ACC_PRIVATE, Opcodes.ACC_PROTECTED,
                        Opcodes.ACC_FINAL, Opcodes.ACC_SYNCHRONIZED, Opcodes.ACC_BRIDGE,
                        Opcodes.ACC_VARARGS, Opcodes.ACC_STRICT, Opcodes.ACC_SYNTHETIC},
                AccessFlagRules.editableBits(AccessFlagRules.Target.METHOD));
    }

    @Test
    public void editableMaskIsExactUnionOfEditableBits() {
        for (AccessFlagRules.Target target : AccessFlagRules.Target.values()) {
            int union = 0;
            for (int bit : AccessFlagRules.editableBits(target)) union |= bit;
            assertEquals(union, AccessFlagRules.editableMask(target));
        }
        assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                AccessFlagRules.editableMask(AccessFlagRules.Target.CLASS));
        // static, abstract, native and code-shape bits are never editable.
        int methodMask = AccessFlagRules.editableMask(AccessFlagRules.Target.METHOD);
        assertEquals(0, methodMask & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT
                | Opcodes.ACC_NATIVE));
    }

    @Test
    public void isVisibilityMatchesOnlySingleVisibilityBits() {
        assertTrue(AccessFlagRules.isVisibility(Opcodes.ACC_PUBLIC));
        assertTrue(AccessFlagRules.isVisibility(Opcodes.ACC_PRIVATE));
        assertTrue(AccessFlagRules.isVisibility(Opcodes.ACC_PROTECTED));
        assertFalse(AccessFlagRules.isVisibility(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE));
        assertFalse(AccessFlagRules.isVisibility(Opcodes.ACC_FINAL));
        assertFalse(AccessFlagRules.isVisibility(Opcodes.ACC_STATIC));
        assertFalse(AccessFlagRules.isVisibility(0));
        assertFalse(AccessFlagRules.isVisibility(-1));
    }

    @Test
    public void mergePreservesNonEditableBitsAndIgnoresNonEditableRequestedBits()
            throws Exception {
        int originalField = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_ENUM;
        int mergedField = AccessFlagRules.merge(AccessFlagRules.Target.FIELD,
                originalField, Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT);
        assertEquals(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT
                        | Opcodes.ACC_STATIC | Opcodes.ACC_ENUM, mergedField);

        // Package-private (zero visibility) is valid.
        assertEquals(0, AccessFlagRules.merge(
                AccessFlagRules.Target.CLASS, 0, 0));
        // ACC_SUPER on a class is outside CLASS_MASK and survives.
        assertEquals(Opcodes.ACC_SUPER | Opcodes.ACC_FINAL,
                AccessFlagRules.merge(AccessFlagRules.Target.CLASS,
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
        assertEquals(Opcodes.ACC_PUBLIC, AccessFlagRules.merge(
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
                AccessFlagRules.merge(AccessFlagRules.Target.CLASS,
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
        assertEquals(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, AccessFlagRules.merge(
                AccessFlagRules.Target.FIELD, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL));
        assertEquals(Opcodes.ACC_VOLATILE, AccessFlagRules.merge(
                AccessFlagRules.Target.FIELD, 0, Opcodes.ACC_VOLATILE));
        // 0x40 is ACC_BRIDGE on methods, not ACC_VOLATILE: allowed with final.
        assertEquals(Opcodes.ACC_FINAL | Opcodes.ACC_BRIDGE,
                AccessFlagRules.merge(AccessFlagRules.Target.METHOD, 0,
                        Opcodes.ACC_FINAL | Opcodes.ACC_BRIDGE));
    }

    @Test
    public void hasCodeBoundaryFlags() {
        assertTrue(AccessFlagRules.hasCode(0));
        assertTrue(AccessFlagRules.hasCode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC));
        assertTrue(AccessFlagRules.hasCode(Opcodes.ACC_BRIDGE | Opcodes.ACC_VARARGS));
        assertFalse(AccessFlagRules.hasCode(Opcodes.ACC_ABSTRACT));
        assertFalse(AccessFlagRules.hasCode(Opcodes.ACC_NATIVE));
        assertFalse(AccessFlagRules.hasCode(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE));
    }

    private static void assertMergeFails(AccessFlagRules.Target target, int original,
                                         int requested, String expectedMessage)
            throws IOException {
        try {
            AccessFlagRules.merge(target, original, requested);
            fail("Expected merge rejection: " + expectedMessage);
        } catch (IOException expected) {
            assertEquals(expectedMessage, expected.getMessage());
        }
    }
}
