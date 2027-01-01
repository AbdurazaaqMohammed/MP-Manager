package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import org.objectweb.asm.Opcodes;
import java.io.IOException;

public final class AccessFlagRulesImpl implements AccessFlagRules {

    public AccessFlagRulesImpl() {}

    @Override
        public int[] editableBits(Target target) {
            switch (target) {
                case CLASS:
                    return new int[]{
                            Opcodes.ACC_PUBLIC,
                            Opcodes.ACC_FINAL,
                            Opcodes.ACC_SYNTHETIC
                    };
                case FIELD:
                    return new int[]{
                            Opcodes.ACC_PUBLIC,
                            Opcodes.ACC_PRIVATE,
                            Opcodes.ACC_PROTECTED,
                            Opcodes.ACC_VOLATILE,
                            Opcodes.ACC_TRANSIENT,
                            Opcodes.ACC_SYNTHETIC
                    };
                default:
                    return new int[]{
                            Opcodes.ACC_PUBLIC,
                            Opcodes.ACC_PRIVATE,
                            Opcodes.ACC_PROTECTED,
                            Opcodes.ACC_FINAL,
                            Opcodes.ACC_SYNCHRONIZED,
                            Opcodes.ACC_BRIDGE,
                            Opcodes.ACC_VARARGS,
                            Opcodes.ACC_STRICT,
                            Opcodes.ACC_SYNTHETIC
                    };
            }
        }

    @Override
        public int editableMask(Target target) {
            int mask = 0;
            for (int bit : editableBits(target)) mask |= bit;
            return mask;
        }

    @Override
        public boolean isVisibility(int bit) {
            return bit == Opcodes.ACC_PUBLIC || bit == Opcodes.ACC_PRIVATE
                    || bit == Opcodes.ACC_PROTECTED;
        }

    @Override
        public boolean hasCode(int access) {
            return (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0;
        }

    @Override
        public int merge(Target target, int original, int requested) throws IOException {
            int mask = editableMask(target);
            int merged = (original & ~mask) | (requested & mask);
            if (Integer.bitCount(merged & VISIBILITY_MASK) > 1) {
                throw new IOException(
                        "Choose at most one of public, private or protected.");
            }
            // JVMS-invalid combinations the loader rejects: a final class may
            // not be an interface, abstract, annotation or module, and a field
            // may not be both final and volatile.
            if (target == Target.CLASS && (merged & Opcodes.ACC_FINAL) != 0
                    && (merged & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT
                            | Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
                throw new IOException(
                        "A final class cannot be an interface, abstract, annotation or module.");
            }
            if (target == Target.FIELD && (merged & Opcodes.ACC_FINAL) != 0
                    && (merged & Opcodes.ACC_VOLATILE) != 0) {
                throw new IOException("A field cannot be both final and volatile.");
            }
            return merged;
        }

}
