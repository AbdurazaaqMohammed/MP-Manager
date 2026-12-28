package io.github.abdurazaaqmohammed.domain.compare.dex;

/** One compared class (or mapped entry) in a DEX or unified comparison list. */
public final class ComparedClass {
    public enum Status { ADDED, REMOVED, CHANGED }

    public final String type;
    public final Status status;

    public ComparedClass(String type, Status status) {
        this.type = type == null ? "" : type;
        this.status = status == null ? Status.CHANGED : status;
    }

    /** Human readable class name without the smali L...; decoration. */
    public String displayName() {
        if (type.length() > 2 && type.charAt(0) == 'L' && type.endsWith(";")) {
            return type.substring(1, type.length() - 1);
        }
        return type;
    }
}
