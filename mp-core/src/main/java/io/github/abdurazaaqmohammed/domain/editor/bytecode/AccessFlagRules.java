package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import org.objectweb.asm.Opcodes;
import java.io.IOException;

public interface AccessFlagRules {

    enum Target { CLASS, FIELD, METHOD }

    int VISIBILITY_MASK = Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED;
    int[] editableBits(Target target);
    int editableMask(Target target);
    boolean isVisibility(int bit);
    boolean hasCode(int access);
    int merge(Target target, int original, int requested) throws IOException;
    /** Domain-owned default factory for non-Android callers; returns the interface type. */
    static AccessFlagRules defaultInstance() {
        return new AccessFlagRulesImpl();
    }
}
