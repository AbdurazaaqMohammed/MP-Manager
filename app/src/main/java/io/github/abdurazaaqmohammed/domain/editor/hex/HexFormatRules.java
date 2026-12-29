package io.github.abdurazaaqmohammed.domain.editor.hex;

import java.util.Locale;

/** Hex formatting expressions extracted verbatim from HexEditorActivity. */
public final class HexFormatRules {

    public static final HexFormatRules defaultInstance = new HexFormatRules();

    private HexFormatRules() {
    }

    /** Line 1367 format expression with unsigned byte value. */
    public String formatByteHex(byte value) {
        return String.format(Locale.US, "%02X", value & 0xFF);
    }

    /** Line 1355 formatOffset hex branch expression. */
    public String formatOffsetHex(long value) {
        return String.format(Locale.US, "%X", value);
    }

    /** Line 2177 row offset format expression. */
    public String formatRowOffsetHex(long value) {
        return String.format(Locale.US, "%04X", value);
    }
}
