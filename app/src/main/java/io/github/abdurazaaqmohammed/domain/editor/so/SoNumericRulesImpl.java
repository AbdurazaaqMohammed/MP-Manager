package io.github.abdurazaaqmohammed.domain.editor.so;



public final class SoNumericRulesImpl implements SoNumericRules {

    public SoNumericRulesImpl() {}

    @Override
        public long parseHexAddress(String raw) {
            if (raw == null) return -1;
            String s = raw.trim();
            if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
            if (s.isEmpty()) return 0;
            try {
                return Long.parseUnsignedLong(s, 16);
            } catch (NumberFormatException e) {
                return -1;
            }
        }

    @Override
        public long parseIntegerLiteral(String query) {
            if (query == null) {
                throw new IllegalArgumentException("Invalid integer: null");
            }
            boolean isHex = query.startsWith("0x") || query.startsWith("0X");
            String numStr = isHex ? query.substring(2) : query;
            try {
                return isHex ? Long.parseLong(numStr, 16) : Long.parseLong(numStr);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid integer: " + query, e);
            }
        }

    @Override
        public long parseIntegerInRange(String query, long minValue, long maxValue) {
            if (minValue > maxValue) {
                throw new IllegalArgumentException("minValue must not exceed maxValue");
            }
            long value = parseIntegerLiteral(query);
            if (value < minValue || value > maxValue) {
                throw new IllegalArgumentException(
                        "Integer out of range [" + minValue + ", " + maxValue + "]: " + query);
            }
            return value;
        }

    @Override
        public int integerByteWidth(long value) {
            return value > UINT32_MAX ? 8 : 4;
        }

    @Override
        public byte[] toLittleEndianBytes(long value, int byteCount) {
            if (byteCount < 1 || byteCount > 8) {
                throw new IllegalArgumentException("byteCount must be in [1, 8]: " + byteCount);
            }
            byte[] pattern = new byte[byteCount];
            for (int i = 0; i < byteCount; i++) {
                pattern[i] = (byte) ((value >> (i * 8)) & 0xFF);
            }
            return pattern;
        }

}
