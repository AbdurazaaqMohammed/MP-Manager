package io.github.abdurazaaqmohammed.domain.files;

import java.security.MessageDigest;

public final class HashPrefixRules {

    public static final HashPrefixRules defaultInstance = new HashPrefixRules();

    private HashPrefixRules() {
    }

    public String hashPath(String path) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(path.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.substring(0, 8);
        } catch (Exception e) {
            return String.valueOf(Math.abs(path.hashCode()));
        }
    }
}
