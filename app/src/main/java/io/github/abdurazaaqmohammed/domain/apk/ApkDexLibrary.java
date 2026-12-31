package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Dex library backend for a decompile run. The enum carries the engine
 * string the vendored {@code DecompileOptions.dexLib} field expects.
 */
public enum ApkDexLibrary {
    INTERNAL("internal"),
    JF("jf");

    private final String engineString;

    ApkDexLibrary(String engineString) {
        this.engineString = engineString;
    }

    /** Returns the engine string for the vendored decompiler contract. */
    public String toEngineString() {
        return engineString;
    }

    /**
     * Maps a stored dropdown position to a dex library. Keep this mapping
     * identical to the historic check: position 0 is INTERNAL, and every
     * other position is JF.
     */
    public static ApkDexLibrary fromPosition(int position) {
        return position == 0 ? INTERNAL : JF;
    }
}