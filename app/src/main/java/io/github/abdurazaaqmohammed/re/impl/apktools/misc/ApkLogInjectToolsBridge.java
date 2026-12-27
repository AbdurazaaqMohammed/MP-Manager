package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectOptions;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectResult;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectScan;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectTools;
import io.github.abdurazaaqmohammed.re.apk.loginjection.LogInjector;

import java.io.File;
import java.io.IOException;

/** Bridge to method log injection options, scanning, and patching. */
public final class ApkLogInjectToolsBridge implements ApkLogInjectTools {

    public ApkLogInjectToolsBridge() {
    }

    public ApkLogInjectToolsBridge(android.content.Context context) {
    }

    @Override
    public ApkLogInjectOptions defaultLogOptions() {
        return fromLogOptions(new LogInjector.Options());
    }

    @Override
    public String normalizeOutputMode(String mode) {
        return LogInjector.normalizeOutputMode(mode);
    }

    @Override
    public String normalizeLogPath(String pathTemplate) {
        return LogInjector.normalizeLogPath(pathTemplate);
    }

    @Override
    public String previewLogPath(String template, String pkg) {
        return LogInjector.previewLogPath(template, pkg);
    }

    @Override
    public String previewFallbackPath(String pkg) {
        return LogInjector.previewFallbackPath(pkg);
    }

    @Override
    public String copyableLogPath(String resolvedPath) {
        return LogInjector.copyableLogPath(resolvedPath);
    }

    @Override
    public ApkLogInjectScan scanLogInjection(File apk, ApkLogInjectOptions options) throws IOException {
        if (apk == null) throw new IOException("APK file is required");
        LogInjector.ScanResult r = LogInjector.scan(apk, toLogOptions(options));
        return new ApkLogInjectScan(r.dexFiles, r.classes, r.methods, r.packageName, r.isEmpty());
    }

    @Override
    public ApkLogInjectResult injectLogs(File inputApk, File workDir, ApkLogInjectOptions options) throws Exception {
        if (inputApk == null) throw new IllegalArgumentException("Input APK is required");
        File dir = workDir != null ? workDir
                : new File(inputApk.getParentFile(), ".log_inject_" + System.currentTimeMillis());
        LogInjector.Result r = LogInjector.inject(inputApk, dir, toLogOptions(options), MiscBridgeLogs.NOOP);
        return new ApkLogInjectResult(r.apk, r.dexFilesPatched, r.classesPatched, r.methodsPatched,
                r.returnSites, r.fieldSites, r.methodsSkipped, r.resolvedLogPath, r.fallbackLogPath);
    }

    private static LogInjector.Options toLogOptions(ApkLogInjectOptions s) {
        LogInjector.Options o = s != null ? new LogInjector.Options() : new LogInjector.Options();
        if (s == null) return o;
        o.includeConstructors = s.includeConstructors();
        o.includeStaticInitializers = s.includeStaticInitializers();
        o.skipLibraries = s.skipLibraries();
        o.includeSynthetic = s.includeSynthetic();
        o.logEntry = s.logEntry();
        o.logExit = s.logExit();
        o.logFieldReads = s.logFieldReads();
        o.logFieldWrites = s.logFieldWrites();
        o.logArguments = s.logArguments();
        o.logReturnValues = s.logReturnValues();
        o.logLevel = s.logLevel() != null ? s.logLevel() : "d";
        o.outputMode = LogInjector.normalizeOutputMode(s.outputMode());
        o.logFilePath = LogInjector.normalizeLogPath(s.logFilePath());
        o.packageName = s.packageName() != null ? s.packageName() : "";
        return o;
    }

    private static ApkLogInjectOptions fromLogOptions(LogInjector.Options o) {
        return ApkLogInjectOptions.builder()
                .includeConstructors(o.includeConstructors)
                .includeStaticInitializers(o.includeStaticInitializers)
                .skipLibraries(o.skipLibraries)
                .includeSynthetic(o.includeSynthetic)
                .logEntry(o.logEntry)
                .logExit(o.logExit)
                .logFieldReads(o.logFieldReads)
                .logFieldWrites(o.logFieldWrites)
                .logArguments(o.logArguments)
                .logReturnValues(o.logReturnValues)
                .logLevel(o.logLevel)
                .outputMode(o.outputMode)
                .logFilePath(o.logFilePath)
                .packageName(o.packageName)
                .build();
    }
}
