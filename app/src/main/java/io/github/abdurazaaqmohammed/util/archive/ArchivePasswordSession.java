package io.github.abdurazaaqmohammed.util.archive;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java in-memory session password store and error-message classifier shared
 * by archive browsing, entry extraction, and write-back flows.
 */
public final class ArchivePasswordSession {

    private static final int MAX_CACHE_SIZE = 16;

    private static final class CachedPassword {
        final long lastModified;
        final long length;
        final char[] password;

        CachedPassword(long lastModified, long length, char[] password) {
            this.lastModified = lastModified;
            this.length = length;
            this.password = password;
        }
    }

    private static final Map<String, CachedPassword> CACHE = Collections.synchronizedMap(
            new LinkedHashMap<String, CachedPassword>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedPassword> eldest) {
                    return size() > MAX_CACHE_SIZE;
                }
            }
    );

    private ArchivePasswordSession() {
    }

    /** Returns a defensive copy of the cached password for {@code archive}, or {@code null}. */
    public static char[] get(File archive) {
        if (archive == null) return null;
        CachedPassword entry = CACHE.get(archive.getAbsolutePath());
        if (entry == null || entry.lastModified != archive.lastModified() || entry.length != archive.length()) {
            return null;
        }
        return entry.password.clone();
    }

    /** Stores a defensive copy of {@code password} for the current version of {@code archive}. */
    public static void put(File archive, char[] password) {
        if (archive == null) return;
        String key = archive.getAbsolutePath();
        if (password == null || password.length == 0) {
            CACHE.remove(key);
            return;
        }
        CACHE.put(key, new CachedPassword(archive.lastModified(), archive.length(), password.clone()));
    }

    /** Removes any cached password for {@code archive}. */
    public static void remove(File archive) {
        if (archive != null) CACHE.remove(archive.getAbsolutePath());
    }

    /** Clears all cached session passwords. */
    public static void clear() {
        CACHE.clear();
    }

    /** Matches library exception messages that specifically indicate a missing or wrong archive password. */
    public static boolean isKnownPasswordMessage(String message) {
        if (message == null || message.isEmpty()) return false;
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("please verify password")
                || lower.contains("wrong password")
                || lower.contains("empty or null password")
                || lower.contains("aes decryption")
                || lower.contains("encrypted entry requires password")
                || lower.contains("encrypted entries need a password");
    }
}
