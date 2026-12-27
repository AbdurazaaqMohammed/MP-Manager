package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import org.objectweb.asm.Type;
import java.io.IOException;
import java.util.Locale;

public interface AnnotationValueRules {
    boolean isScalar(Object value);
    String valueText(Object value);
    String typeText(Type type);
    String kindName(Object value);
    Object parseValue(Object current, String text) throws IOException;
    boolean isValidClassTypeDescriptor(String desc);
    /** Domain-owned default factory for non-Android callers; returns the interface type. */
    static AnnotationValueRules defaultInstance() {
        return new AnnotationValueRulesImpl();
    }
}
