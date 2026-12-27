package io.github.abdurazaaqmohammed.re.impl.mcp;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignPort;
import io.github.abdurazaaqmohammed.domain.mcp.tools.McpToolOperationResult;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Gateway bridge for non-interactive APK signing through the domain signer. */
public final class McpApkSignBridge implements McpApkSignPort {

    private final Context appContext;

    public McpApkSignBridge(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public McpToolOperationResult signWithDefaultKey(File input, File output) {
        if (input == null || output == null) {
            return new OperationResultView(false, output, 0L, "Input or output path missing.");
        }
        try {
            SignWrapper wrapper = defaultSignWrapper();
            wrapper.signApk(input, output);
            return new OperationResultView(true, output, output.length(), "");
        } catch (Exception e) {
            return new OperationResultView(false, output,
                    output.exists() ? output.length() : 0L, String.valueOf(e.getMessage()));
        }
    }

    @Override
    public McpToolOperationResult signWithKey(File keyFile, String password, File input, File output) {
        return signWithKey(keyFile, password, input, output, true, true, true, false);
    }

    @Override
    public McpToolOperationResult signWithKey(File keyFile, String password, File input, File output,
                                            boolean v1, boolean v2, boolean v3, boolean v4) {
        if (keyFile == null || input == null || output == null) {
            return new OperationResultView(false, output, 0L, "Key, input or output path missing.");
        }
        try {
            SignWrapper wrapper = new SignWrapper(keyFile.getPath(), password, v1, v2, v3, v4);
            wrapper.signApk(input, output);
            return new OperationResultView(true, output, output.length(), "");
        } catch (Exception e) {
            return new OperationResultView(false, output,
                    output.exists() ? output.length() : 0L, String.valueOf(e.getMessage()));
        }
    }

    @Override
    public String defaultSignedPath(File input) {
        if (input == null) return "";
        String name = input.getName();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        File parent = input.getParentFile();
        File out = parent != null ? new File(parent, stem + "-signed.apk") : new File(stem + "-signed.apk");
        return out.getPath();
    }

    /** Mirrors the stored-key lookup and debug fallback of the MCP signing tools. */
    private SignWrapper defaultSignWrapper() throws Exception {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(appContext);
        String keyPath = prefs.getString("keyPath", null);
        if (keyPath != null && !keyPath.isEmpty() && new File(keyPath).isFile()
                && !keyPath.endsWith("debug.keystore")) {
            String keyPass = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
            if (keyPass != null && !keyPass.isEmpty()) {
                return new SignWrapper(keyPath, keyPass, true, true, true, false);
            }
        }
        return new SignWrapper(FileUtils.getDebugKeystore(appContext),
                "android", true, true, true, false);
    }

    private static final class OperationResultView implements McpToolOperationResult {
        private final boolean success;
        private final File outputFile;
        private final long size;
        private final String errorMessage;

        OperationResultView(boolean success, File outputFile, long size, String errorMessage) {
            this.success = success;
            this.outputFile = outputFile;
            this.size = size;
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
        public String errorMessage() {
            return errorMessage;
        }
    }
}
