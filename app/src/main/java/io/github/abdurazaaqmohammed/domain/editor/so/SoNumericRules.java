package io.github.abdurazaaqmohammed.domain.editor.so;



public interface SoNumericRules {
    long UINT32_MAX = 0xFFFFFFFFL;
    long parseHexAddress(String raw);
    long parseIntegerLiteral(String query);
    long parseIntegerInRange(String query, long minValue, long maxValue);
    int integerByteWidth(long value);
    byte[] toLittleEndianBytes(long value, int byteCount);
}
