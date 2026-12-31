package io.github.abdurazaaqmohammed.domain.database.kv;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Byte rendering rules for the key-value editor.
 *
 * <p>No Android types.</p>
 */
public final class KvByteRules {

    private KvByteRules() {
    }

    /** Moved from KeyValueEditor.java:330-339 (A2.md row 25). */
    public static boolean isPrintable(byte[] bytes) {
        if (bytes.length == 0) return true;
        int check = Math.min(bytes.length, 256);
        for (int i = 0; i < check; i++) {
            int b = bytes[i] & 0xff;
            if (b == 0) return false;
            if (b < 0x20 && b != '\n' && b != '\r' && b != '\t') return false;
        }
        return true;
    }

    /** Moved from KeyValueEditor.java:341-349 (A2.md row 26). */
    public static String hex(byte[] bytes, int limit) {
        int count = Math.min(bytes.length, limit);
        StringBuilder out = new StringBuilder(count * 2 + 4);
        for (int i = 0; i < count; i++) {
            out.append(String.format(Locale.ROOT, "%02x", bytes[i] & 0xff));
        }
        if (bytes.length > count) out.append('…');
        return out.toString();
    }

    /** Moved from KeyValueEditor.java:196-202 (A2.md row 23). */
    public static boolean startsWith(byte[] key, byte[] prefix) {
        if (key.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (key[i] != prefix[i]) return false;
        }
        return true;
    }

    /** Moved from KeyValueEditor.java:319-328 (A2.md row 24). */
    public static String preview(@Nullable byte[] bytes) {
        if (bytes == null) return null;
        if (bytes.length == 0) return "(empty)";
        if (isPrintable(bytes)) {
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.length() > 512 ? text.substring(0, 512) + "…" : text;
        }
        return hex(bytes, 64);
    }
}