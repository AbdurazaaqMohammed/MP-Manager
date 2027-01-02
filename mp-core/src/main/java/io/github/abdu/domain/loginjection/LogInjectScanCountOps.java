// LogInjector APK scan counting and scan progress. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class LogInjectScanCountOps {
    public static LogInjector.ScanResult scan(File apk, LogInjector.Options options) throws IOException {
        return scan(apk, options, null);
    }

    public static LogInjector.ScanResult scan(File apk, LogInjector.Options options, LogInjector.ProgressReporter progress) throws IOException {
        LogInjector.ScanResult result = new LogInjector.ScanResult();
        result.scanOptions = options == null ? new LogInjector.Options() : options.copy();
        // One ZipFile for the whole pass: reopening the APK per DEX entry pays
        // the central-directory parse once per file.
        try (ZipFile zip = new ZipFile(apk)) {
            result.packageName = LogSupportOps.readPackageName(zip);
            Map<String, FileHeader> headers = LogDexEntryOps.dexHeaders(zip);
            result.dexFiles = headers.size();
            int totalDex = headers.size();
            int dexIndex = 0;
            for (Map.Entry<String, FileHeader> dexEntry : headers.entrySet()) {
                String entry = dexEntry.getKey();
                byte[] bytes = LogDexEntryOps.readDex(zip, dexEntry.getValue());
                DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), bytes);
                boolean mayReferenceHelper = LogEligibilityOps.dexMayReferenceHelper(dex);
                Set<? extends ClassDef> classes = dex.getClasses();
                int totalClasses = classes.size();
                int scannedClasses = 0;
                Set<String> descriptors = new LinkedHashSet<>();
                for (ClassDef classDef : classes) {
                    scannedClasses++;
                    if (LogEligibilityOps.shouldConsiderClass(classDef, options)) {
                        int count = LogEligibilityOps.countEligibleMethods(classDef, options, mayReferenceHelper);
                        if (count > 0) {
                            result.classes++;
                            result.methods += count;
                            descriptors.add(classDef.getType());
                        }
                    }
                    if (progress != null && scannedClasses % 100 == 0) {
                        reportScanProgress(progress, dexIndex, scannedClasses, totalClasses, totalDex);
                    }
                }
                result.descriptorsByEntry.put(entry, descriptors);
                if (progress != null) {
                    reportScanProgress(progress, dexIndex, totalClasses, totalClasses, totalDex);
                }
                dexIndex++;
            }
        }
        return result;
    }

    public static void reportScanProgress(LogInjector.ProgressReporter progress, int dexIndex, int doneClasses,
                                           int totalClasses, int totalDex) {
        if (totalDex <= 0 || totalClasses <= 0) return;
        long completed = dexIndex * 1000L + (1000L * Math.min(doneClasses, totalClasses)) / totalClasses;
        progress.onProgress((int) (completed / totalDex), 1000);
    }

}
