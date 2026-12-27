package io.github.abdurazaaqmohammed.domain.editor.so;



public final class SoHexCodecImpl implements SoHexCodec {

    public SoHexCodecImpl() {}

    private static final char[] UPPER_DIGITS = "0123456789ABCDEF".toCharArray();

    @Override
        public byte[] parseHexBytes(String raw) {
            if (raw == null) {
                throw new IllegalArgumentException("Hex string must not be null");
            }
            String s = raw.replaceAll("\\s+", "");
            if (s.startsWith("0x") || s.startsWith("0X")) {
                s = s.substring(2);
            }
            if (s.isEmpty()) {
                throw new IllegalArgumentException("Hex string must not be empty");
            }
            if ((s.length() & 1) != 0) {
                throw new IllegalArgumentException(
                        "Hex string must have an even number of digits");
            }
            byte[] out = new byte[s.length() / 2];
            for (int i = 0; i < out.length; i++) {
                int hi = hexDigit(s.charAt(i * 2));
                int lo = hexDigit(s.charAt(i * 2 + 1));
                out[i] = (byte) ((hi << 4) | lo);
            }
            return out;
        }

    @Override
        public String toHex(byte[] data) {
            if (data == null || data.length == 0) return "";
            StringBuilder sb = new StringBuilder(data.length * 3 - 1);
            for (int i = 0; i < data.length; i++) {
                if (i > 0) sb.append(' ');
                int v = data[i] & 0xFF;
                sb.append(UPPER_DIGITS[v >>> 4]).append(UPPER_DIGITS[v & 0x0F]);
            }
            return sb.toString();
        }

    @Override
        public String formatHexPreview(byte[] data, int maxBytes) {
            if (maxBytes < 0) {
                throw new IllegalArgumentException("maxBytes must be >= 0: " + maxBytes);
            }
            if (data == null || data.length == 0) return "(none)";
            int n = Math.min(data.length, maxBytes);
            byte[] slice = new byte[n];
            System.arraycopy(data, 0, slice, 0, n);
            String hex = toHex(slice);
            return data.length > maxBytes ? hex + " …" : hex;
        }

    @Override
        public int indexOfBytes(byte[] haystack, byte[] needle, int fromIndex) {
            if (haystack == null || needle == null || needle.length == 0
                    || fromIndex < 0 || fromIndex > haystack.length - needle.length) {
                return -1;
            }
            outer:
            for (int i = fromIndex; i <= haystack.length - needle.length; i++) {
                for (int j = 0; j < needle.length; j++) {
                    if (haystack[i + j] != needle[j]) continue outer;
                }
                return i;
            }
            return -1;
        }

    private static int hexDigit(char c) {
                int d = Character.digit(c, 16);
                if (d < 0) {
                    throw new IllegalArgumentException("Invalid hex character: '" + c + "'");
                }
                return d;
            }

}
