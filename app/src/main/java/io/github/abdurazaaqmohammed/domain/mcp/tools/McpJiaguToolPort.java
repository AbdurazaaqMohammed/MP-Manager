package io.github.abdurazaaqmohammed.domain.mcp.tools;

import java.io.File;

/** Port for protected APK dump, offline rebuild and package metadata queries. */
public interface McpJiaguToolPort {

    boolean isValidPackage(String packageName);

    boolean isRootAvailable();

    boolean isRootMode();

    McpJiaguDumpResult dumpPackage(String packageName, int waitSeconds, McpToolLogListener logListener);

    McpJiaguRebuildResult rebuildFromDump(File apk, File dumpDir, File outDir,
                                         McpToolLogListener logListener);

    File latestDumpDir(String packageName);

    File dumpRootDir(String packageName);

    /** Package name read from the APK manifest, or null when unreadable. */
    String readApkPackageName(File apk);
}
