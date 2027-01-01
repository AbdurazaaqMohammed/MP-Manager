package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/** Non-interactive APK signing, key password checks, and signing-block preservation. */
public interface ApkSigningTools {

    ApkSignOptions defaultSignOptions();

    boolean defaultAutoSign();

    boolean requiresPassword(File keyFile);

    boolean verifyKeyPassword(File keyFile, String password);

    String resolveVerifiedPassword(File keyFile, String password);

    boolean isPk8OrPemPath(String path);

    /** Signs inputApk into outputApk (in place when outputApk is null or equal) and returns the signed file. */
    File signApk(File inputApk, File outputApk, ApkSignOptions options) throws Exception;

    byte[] extractSigningBlock(File apk);

    boolean injectSigningBlock(File apk, byte[] block);
}
