package io.github.abdu.ui.editor.hex;

import android.util.Base64;

import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.HexPageCache;

import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.CRC32;

// HexEditorActivity Hostless static byte formatting: hex/dec/bin/ascii/b64/digests. Bodies move verbatim from HexEditorActivity.
public final class HexEditorFormatOps {
    private HexEditorFormatOps() {}

    static String formatBytesAs(byte[] data, int format) {
        return formatBytesAs(data, format, null, null);
    }

    static String formatBytesAs(
            byte[] data,
            int format,
            java.util.function.IntConsumer onProgress,
            java.util.function.BooleanSupplier cancelled) {
        switch (format) {
            case 0: { // Hex text
                if (onProgress == null && cancelled == null) return HexPageCache.hex(data);
                StringBuilder sb = new StringBuilder(data.length * 3);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    int v = data[i] & 0xFF;
                    sb.append(Character.forDigit((v >>> 4) & 0xF, 16))
                            .append(Character.forDigit(v & 0xF, 16));
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString().toUpperCase(Locale.ROOT);
            }
            case 1: { // Decimal text
                StringBuilder sb = new StringBuilder(data.length * 4);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    sb.append(data[i] & 0xFF);
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 2: { // Binary text
                StringBuilder sb = new StringBuilder(data.length * 9);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    for (int bit = 7; bit >= 0; bit--) sb.append((data[i] >>> bit) & 1);
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 3: { // ASCII
                StringBuilder sb = new StringBuilder(data.length);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    int v = data[i] & 0xFF;
                    sb.append(v >= 0x20 && v <= 0x7E ? (char) v : '.');
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 4: // Base64
                if (onProgress != null) onProgress.accept(data.length);
                return Base64.encodeToString(data, Base64.NO_WRAP);
            case 5: // SHA1
                if (onProgress != null) onProgress.accept(data.length);
                return digestHex("SHA-1", data);
            case 6: // MD5
                if (onProgress != null) onProgress.accept(data.length);
                return digestHex("MD5", data);
            case 7: { // CRC32
                CRC32 crc = new CRC32();
                crc.update(data);
                if (onProgress != null) onProgress.accept(data.length);
                return String.format(Locale.US, "%08X", crc.getValue());
            }
            default:
                return "";
        }
    }

    static String digestHex(String algorithm, byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] digest = md.digest(data);
            return HexPageCache.hex(digest);
        } catch (Exception e) {
            return "";
        }
    }
}
