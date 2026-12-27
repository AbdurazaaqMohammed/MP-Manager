package io.github.abdurazaaqmohammed.ui.editor.hex;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Real-time byte & offset decoder for {@link HexEditorActivity}'s Live Data Inspector.
 * Decodes Int8, Int16 LE/BE, Int32 LE/BE, Float32, 8-bit Binary, and ASCII representations.
 */
public final class HexDataDecoder {

    public static final class DecodedValues {
        @NonNull public final String offsetHexAndDec;
        @NonNull public final String int8;
        @NonNull public final String uint8;
        @NonNull public final String int16;
        @NonNull public final String uint16;
        @NonNull public final String int16Le;
        @NonNull public final String int32;
        @NonNull public final String uint32;
        @NonNull public final String int32Le;
        @NonNull public final String int64;
        @NonNull public final String uint64;
        @NonNull public final String float32;
        @NonNull public final String float64;
        @NonNull public final String binary8;
        @NonNull public final String ascii;

        public DecodedValues(@NonNull String offsetHexAndDec,
                             @NonNull String int8,
                             @NonNull String uint8,
                             @NonNull String int16,
                             @NonNull String uint16,
                             @NonNull String int16Le,
                             @NonNull String int32,
                             @NonNull String uint32,
                             @NonNull String int32Le,
                             @NonNull String int64,
                             @NonNull String uint64,
                             @NonNull String float32,
                             @NonNull String float64,
                             @NonNull String binary8,
                             @NonNull String ascii) {
            this.offsetHexAndDec = offsetHexAndDec;
            this.int8 = int8;
            this.uint8 = uint8;
            this.int16 = int16;
            this.uint16 = uint16;
            this.int16Le = int16Le;
            this.int32 = int32;
            this.uint32 = uint32;
            this.int32Le = int32Le;
            this.int64 = int64;
            this.uint64 = uint64;
            this.float32 = float32;
            this.float64 = float64;
            this.binary8 = binary8;
            this.ascii = ascii;
        }
    }

    private static final String DASH = "—";

    private HexDataDecoder() {
    }

    /**
     * Decodes up to 8 bytes starting at {@code offset}. Entries in {@code b} with value
     * {@code < 0} denote EOF / unavailable bytes.
     */
    @NonNull
    public static DecodedValues decode(long offset, @Nullable int[] b, boolean bigEndian) {
        StringBuilder rawHex = new StringBuilder();
        rawHex.append(String.format(Locale.US, "0x%08X (%d) • ", Math.max(0L, offset), Math.max(0L, offset)));
        int[] safe = new int[8];
        for (int i = 0; i < 8; i++) {
            safe[i] = (b != null && i < b.length) ? b[i] : -1;
            if (safe[i] >= 0) {
                rawHex.append(String.format(Locale.US, "%02X ", safe[i] & 0xFF));
            } else {
                rawHex.append("-- ");
            }
        }

        boolean has1 = safe[0] >= 0;
        boolean has2 = has1 && safe[1] >= 0;
        boolean has4 = has2 && safe[2] >= 0 && safe[3] >= 0;
        boolean has8 = has4 && safe[4] >= 0 && safe[5] >= 0 && safe[6] >= 0 && safe[7] >= 0;

        long u16 = has2 ? unsigned(safe, 2, bigEndian) : 0L;
        long u32 = has4 ? unsigned(safe, 4, bigEndian) : 0L;
        long u64 = has8 ? unsigned(safe, 8, bigEndian) : 0L;
        long u16Le = has2 ? unsigned(safe, 2, false) : 0L;
        long u32Le = has4 ? unsigned(safe, 4, false) : 0L;

        return new DecodedValues(
                rawHex.toString().trim(),
                has1 ? String.valueOf((byte) safe[0]) : DASH,
                has1 ? String.valueOf(safe[0] & 0xFF) : DASH,
                has2 ? String.valueOf((short) u16) : DASH,
                has2 ? Long.toUnsignedString(u16) : DASH,
                has2 ? String.valueOf((short) u16Le) : DASH,
                has4 ? String.valueOf((int) u32) : DASH,
                has4 ? Long.toUnsignedString(u32) : DASH,
                has4 ? String.valueOf((int) u32Le) : DASH,
                has8 ? String.valueOf(u64) : DASH,
                has8 ? Long.toUnsignedString(u64) : DASH,
                has4 ? String.valueOf(Float.intBitsToFloat((int) u32)) : DASH,
                has8 ? String.valueOf(Double.longBitsToDouble(u64)) : DASH,
                has1 ? formatBinary8(safe[0] & 0xFF) : DASH,
                formatAscii(safe)
        );
    }

    @NonNull
    public static String formatBinary8(int byteVal) {
        String bin = Integer.toBinaryString(byteVal & 0xFF);
        if (bin.length() < 8) {
            return "00000000".substring(bin.length()) + bin;
        }
        return bin;
    }

    @NonNull
    public static String formatAscii(@Nullable int[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes[0] < 0) return DASH;
        int first = bytes[0] & 0xFF;
        String firstDesc;
        if (first >= 0x20 && first <= 0x7E) {
            firstDesc = "'" + (char) first + "'";
        } else if (first < 0x20 || first == 0x7F) {
            firstDesc = "0x" + String.format(Locale.US, "%02X", first) + " (ctrl)";
        } else {
            firstDesc = "0x" + String.format(Locale.US, "%02X", first) + " (ext)";
        }
        StringBuilder preview = new StringBuilder();
        for (int b : bytes) {
            if (b < 0) break;
            int v = b & 0xFF;
            preview.append((v >= 0x20 && v <= 0x7E) ? (char) v : '.');
        }
        return firstDesc + "  |\"" + preview + "\"|";
    }

    private static long unsigned(@NonNull int[] b, int len, boolean bigEndian) {
        long v = 0L;
        for (int i = 0; i < len; i++) {
            int by = b[i];
            if (by < 0) return v;
            v |= (by & 0xFFL) << (8 * (bigEndian ? len - 1 - i : i));
        }
        return v;
    }
}
