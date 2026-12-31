package io.github.abdurazaaqmohammed.domain.network.common;

import java.util.Locale;

/**
 * SFTP host-key pin normalizer. Moved verbatim from
 * feature/files/network/NetworkProfile.java:73-93 (NET3 row 7).
 */
public final class SftpHostKeys {
    /**
     * Accepts the OpenSSH {@code SHA256:base64} (padding optional) and the legacy
     * {@code MD5:aa:bb:...} forms, returning an unpadded SHA-256 or lowercase MD5 value.
     */
    public static String fingerprintOf(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("SHA256:")) {
            String body = value.substring("SHA256:".length());
            if (!body.matches("[A-Za-z0-9+/]{43}=?"))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            byte[] digest = java.util.Base64.getDecoder().decode(body);
            String canonical = java.util.Base64.getEncoder().withoutPadding().encodeToString(digest);
            if (digest.length != 32 || (!body.equals(canonical) && !body.equals(canonical + "=")))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            return "SHA256:" + canonical;
        }
        if (value.startsWith("MD5:")) {
            String body = value.substring("MD5:".length()).toLowerCase(Locale.ROOT);
            if (!body.matches("([0-9a-f]{2}:){15}[0-9a-f]{2}"))
                throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
            return "MD5:" + body;
        }
        throw new IllegalArgumentException("Invalid pinned SFTP host key fingerprint");
    }
}