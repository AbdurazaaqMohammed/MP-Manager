package io.github.abdurazaaqmohammed.util.misc;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;

/** Matches one file against an expected SHA-256 digest. */
public final class FileNameMatcher {

    private FileNameMatcher() {
    }

    public static boolean matches(File file, String expectedSha256) {
        if (file == null || expectedSha256 == null || !file.isFile()) return false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest digest = HashUtil.newSha256();
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            return expectedSha256.equals(HashUtil.toHex(digest.digest()));
        } catch (Exception e) {
            return false;
        }
    }
}