package com.luoye.dpt;

/**
 * Entry points that the ported dpt-shell processor needs.
 *
 * <p>Ported from luoyesiqiu/dpt-shell v2.23.0 (MIT). The build key below must
 * match the shell library in the downloaded dpt-shell runtime pack. The native
 * shell derives the config AES key from the package name and this build key.</p>
 */
public final class Dpt {

    private static final String BUILD_KEY = "19eeab32db4b34c5";
    private static final String VERSION = "2.23.0";

    private Dpt() {
    }

    public static String getVersion() {
        return VERSION;
    }

    public static String getBuildKey() {
        return BUILD_KEY;
    }
}
