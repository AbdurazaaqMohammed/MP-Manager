package io.github.abdurazaaqmohammed.domain.editor.so;



public interface SoHexCodec {
    byte[] parseHexBytes(String raw);
    String toHex(byte[] data);
    String formatHexPreview(byte[] data, int maxBytes);
    int indexOfBytes(byte[] haystack, byte[] needle, int fromIndex);
}
