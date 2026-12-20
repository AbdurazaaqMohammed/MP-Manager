package io.github.ratul.topactivity.analysis;

/**
 * Structured UI issue reported by the analysis engine.
 */
public final class UiFinding {

    public enum Severity {
        ERROR,
        WARNING,
        INFO
    }

    public enum Type {
        ZERO_SIZE_VISIBLE,
        OFFSCREEN_VISIBLE,
        SMALL_TOUCH_TARGET,
        UNLABELED_CLICKABLE,
        DISABLED_CLICKABLE,
        PASSWORD_FIELD,
        DEEP_NESTING,
        TRUNCATED_SNAPSHOT,
        IMAGE_WITHOUT_LABEL,
        EMPTY_EDITABLE,
        DUPLICATE_ID
    }

    public final Type type;
    public final Severity severity;
    public final int nodeIndex;
    public final int value1;
    public final int value2;

    public UiFinding(Type type, Severity severity, int nodeIndex, int value1, int value2) {
        this.type = type;
        this.severity = severity;
        this.nodeIndex = nodeIndex;
        this.value1 = value1;
        this.value2 = value2;
    }

    public String code() {
        return type.name().toLowerCase(java.util.Locale.ROOT);
    }
}
