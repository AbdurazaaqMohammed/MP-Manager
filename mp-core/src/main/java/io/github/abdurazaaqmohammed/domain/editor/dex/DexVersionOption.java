package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * DEX version choice for compilation. KEEP keeps the loaded dex version.
 * The persisted preference format stays unchanged: "Keep the same",
 * "35", "37", "38", or "39". Use {@link #prefValue()} and
 * {@link #fromPrefValue(String)} at the preference boundary only.
 */
public enum DexVersionOption {
    KEEP(0),
    V35(35),
    V37(37),
    V38(38),
    V39(39);

    private final int dexVersion;

    DexVersionOption(int dexVersion) {
        this.dexVersion = dexVersion;
    }

    /** Returns the dex API level, or 0 when the choice keeps the loaded version. */
    public int dexVersion() {
        return dexVersion;
    }

    /** Returns true when this choice rewrites the dex version. */
    public boolean rewritesVersion() {
        return this != KEEP;
    }

    /** Returns the persisted preference value for this choice. */
    public String prefValue() {
        return this == KEEP ? "Keep the same" : String.valueOf(dexVersion);
    }

    /** Parses a persisted preference value. Unknown values map to KEEP. */
    public static DexVersionOption fromPrefValue(String value) {
        for (DexVersionOption option : values()) {
            if (option.prefValue().equals(value)) {
                return option;
            }
        }
        return KEEP;
    }
}