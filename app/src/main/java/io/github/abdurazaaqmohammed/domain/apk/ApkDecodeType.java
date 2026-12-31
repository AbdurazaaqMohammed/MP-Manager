package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Decode type for an APK decompile run. The enum carries the engine
 * string the vendored {@code DecompileOptions.type} field expects.
 * AAPT2 is not a REAndroid decode type: it runs the raw engine string
 * and the UI fills resources with the AAPT2 stage.
 */
public enum ApkDecodeType {
    XML("xml"),
    JSON("json"),
    RAW("raw"),
    SIG("sig"),
    AAPT2("raw");

    private final String engineString;

    ApkDecodeType(String engineString) {
        this.engineString = engineString;
    }

    /** Returns the engine string for the vendored decompiler contract. */
    public String toEngineString() {
        return engineString;
    }

    /** Returns true when the UI must run the AAPT2 resource stage. */
    public boolean runsAapt2Stage() {
        return this == AAPT2;
    }

    /** Returns true when the decompiler needs a signatures directory. */
    public boolean setsSignaturesDirectory() {
        return this == SIG;
    }

    /**
     * Maps a stored dropdown position to a decode type. Keep this mapping
     * identical to the historic inline ternary chain: positions 0, 1, 2 and
     * 4 map to their own type, and every other position maps to SIG.
     */
    public static ApkDecodeType fromPosition(int position) {
        switch (position) {
            case 0: return XML;
            case 1: return JSON;
            case 2: return RAW;
            case 4: return AAPT2;
            default: return SIG;
        }
    }
}