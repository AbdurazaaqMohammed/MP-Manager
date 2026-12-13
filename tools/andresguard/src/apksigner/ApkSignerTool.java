package apksigner;

/** Signing is disabled in this build; keep the call site compiling. */
public final class ApkSignerTool {
    private ApkSignerTool() {
    }

    public static void main(String[] args) {
        throw new UnsupportedOperationException("signing disabled");
    }
}
