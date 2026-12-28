package io.github.abdurazaaqmohammed.re.impl.mcp;

import android.content.Context;

import com.reandroid.apk.ApkModule;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguDumpResult;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguRebuildResult;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguToolPort;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpToolLogListener;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.apk.JiaguDumpEngine;

/** Gateway bridge for protected dex dumping, offline rebuild and package metadata. */
public final class McpJiaguToolBridge implements McpJiaguToolPort {

    private final Context appContext;

    public McpJiaguToolBridge(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public boolean isValidPackage(String packageName) {
        return JiaguDumpEngine.isValidPackage(packageName);
    }

    @Override
    public boolean isRootAvailable() {
        return PrivilegeManager.Root.isRootAvailable(appContext);
    }

    @Override
    public boolean isRootMode() {
        return PrivilegeManager.Root.isRootMode(appContext);
    }

    @Override
    public McpJiaguDumpResult dumpPackage(String packageName, int waitSeconds,
                                         McpToolLogListener logListener) {
        final List<String> logLines = new ArrayList<>();
        JiaguDumpEngine.LogSink sink = line -> {
            String text = String.valueOf(line);
            logLines.add(text);
            if (logListener != null) logListener.onLog(text);
        };
        File outDir;
        try {
            outDir = JiaguDumpEngine.dump(appContext, packageName, waitSeconds, sink);
        } catch (Exception e) {
            return new JiaguDumpResultView(false, null, new ArrayList<>(), logLines,
                    String.valueOf(e.getMessage()));
        }
        List<String> dexes = new ArrayList<>();
        File[] children = outDir != null ? outDir.listFiles() : null;
        if (children != null) {
            for (File c : children) {
                if (c != null && c.isFile() && c.getName().endsWith(".dex")) dexes.add(c.getName());
            }
        }
        return new JiaguDumpResultView(true, outDir, dexes, logLines, "");
    }

    @Override
    public McpJiaguRebuildResult rebuildFromDump(File apk, File dumpDir, File outDir,
                                                McpToolLogListener logListener) {
        final List<String> logLines = new ArrayList<>();
        JiaguDumpEngine.LogSink sink = line -> {
            String text = String.valueOf(line);
            logLines.add(text);
            if (logListener != null) logListener.onLog(text);
        };
        File rebuilt;
        try {
            rebuilt = JiaguDumpEngine.rebuild(appContext, apk, dumpDir, sink, outDir);
        } catch (Exception e) {
            return new JiaguRebuildResultView(false, null, 0L, logLines,
                    String.valueOf(e.getMessage()));
        }
        return new JiaguRebuildResultView(true, rebuilt,
                rebuilt != null ? rebuilt.length() : 0L, logLines, "");
    }

    @Override
    public File latestDumpDir(String packageName) {
        return JiaguDumpEngine.latestDump(appContext, packageName);
    }

    @Override
    public File dumpRootDir(String packageName) {
        return JiaguDumpEngine.dumpRoot(appContext, packageName);
    }

    @Override
    public String readApkPackageName(File apk) {
        if (apk == null) return null;
        try (ApkModule module = ApkModule.loadApkFile(apk)) {
            module.setLoadDefaultFramework(false);
            return module.getPackageName();
        } catch (Exception e) {
            return null;
        }
    }

    private static final class JiaguDumpResultView implements McpJiaguDumpResult {
        private final boolean success;
        private final File outputDir;
        private final List<String> dexFiles;
        private final List<String> logLines;
        private final String errorMessage;

        JiaguDumpResultView(boolean success, File outputDir, List<String> dexFiles,
                           List<String> logLines, String errorMessage) {
            this.success = success;
            this.outputDir = outputDir;
            this.dexFiles = Collections.unmodifiableList(new ArrayList<>(dexFiles));
            this.logLines = Collections.unmodifiableList(new ArrayList<>(logLines));
            this.errorMessage = errorMessage == null ? "" : errorMessage;
        }

        @Override
        public boolean success() {
            return success;
        }

        @Override
        public File outputDir() {
            return outputDir;
        }

        @Override
        public List<String> dexFiles() {
            return dexFiles;
        }

        @Override
        public List<String> logLines() {
            return logLines;
        }

        @Override
        public String errorMessage() {
            return errorMessage;
        }
    }

    private static final class JiaguRebuildResultView implements McpJiaguRebuildResult {
        private final boolean success;
        private final File outputFile;
        private final long size;
        private final List<String> logLines;
        private final String errorMessage;

        JiaguRebuildResultView(boolean success, File outputFile, long size,
                              List<String> logLines, String errorMessage) {
            this.success = success;
            this.outputFile = outputFile;
            this.size = size;
            this.logLines = Collections.unmodifiableList(new ArrayList<>(logLines));
            this.errorMessage = errorMessage == null ? "" : errorMessage;
        }

        @Override
        public boolean success() {
            return success;
        }

        @Override
        public File outputFile() {
            return outputFile;
        }

        @Override
        public String outputPath() {
            return outputFile != null ? outputFile.getPath() : "";
        }

        @Override
        public long size() {
            return size;
        }

        @Override
        public List<String> logLines() {
            return logLines;
        }

        @Override
        public String errorMessage() {
            return errorMessage;
        }
    }
}
