package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decoded view of one JNI symbol name. */
public final class JniNameInfo {
    public final String rawName;
    public final String className;
    public final String methodName;
    public final String signature;
    public final List<String> parameterTypes;
    public final String returnType;
    public final boolean special;
    private final String displayText;
    private final String shortClassNameText;

    public JniNameInfo(String rawName, String className, String methodName,
                       String signature, List<String> parameterTypes,
                       String returnType, boolean special, String displayText,
                       String shortClassNameText) {
        this.rawName = rawName;
        this.className = className;
        this.methodName = methodName;
        this.signature = signature;
        this.parameterTypes = parameterTypes == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(parameterTypes));
        this.returnType = returnType;
        this.special = special;
        this.displayText = displayText == null ? "" : displayText;
        this.shortClassNameText = shortClassNameText == null ? "" : shortClassNameText;
    }

    /** Java-side display form such as {@code pkg.Class.method(args)}. */
    public String display() {
        return displayText;
    }

    /** Short class label without the package prefix. */
    public String shortClassName() {
        return shortClassNameText;
    }
}
