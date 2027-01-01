package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyPreset;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyReport;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyThreat;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyTools;
import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;
import io.github.abdurazaaqmohammed.domain.privacy.ModuleAuditResult;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyAuditReport;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyBytecodeEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyFindingText;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyOptions;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyScannerEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyStats;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Bridge to privacy threat scanning and sanitization engines. */
public final class ApkPrivacyToolsBridge implements ApkPrivacyTools {

    public ApkPrivacyToolsBridge() {
    }

    public ApkPrivacyToolsBridge(android.content.Context context) {
    }

    @Override
    public ApkPrivacyReport scanPrivacy(File apkFile) throws Exception {
        if (apkFile == null) throw new IllegalArgumentException("APK file is required");
        return toDomain(PrivacyScannerEngine.scanApk(apkFile));
    }

    @Override
    public ApkPrivacyReport sanitizePrivacy(File inputApk, File outputApk,
                                            ApkPrivacyPreset preset) throws Exception {
        if (inputApk == null || outputApk == null) throw new IllegalArgumentException("Input and output APK required");
        PrivacyOptions options = toOptions(preset);
        return toDomain(PrivacyBytecodeEngine.sanitizeApkWithAudit(inputApk, outputApk, options, MiscBridgeLogs.NOOP));
    }

    private static PrivacyOptions toOptions(ApkPrivacyPreset preset) {
        ApkPrivacyPreset p = preset != null ? preset : ApkPrivacyPreset.STANDARD;
        switch (p) {
            case AGGRESSIVE: return PrivacyOptions.aggressive();
            case ALL: return PrivacyOptions.all();
            case NONE: return PrivacyOptions.none();
            default: return PrivacyOptions.standard();
        }
    }

    private static ApkPrivacyReport toDomain(PrivacyAuditReport r) {
        if (r == null) return null;
        List<ApkPrivacyThreat> threats = new ArrayList<>();
        if (r.threats != null) {
            for (DetectedThreat t : r.threats) {
                if (t == null) continue;
                threats.add(new ApkPrivacyThreat(
                        t.category != null ? t.category.name() : "",
                        t.title, PrivacyFindingText.describe(t), t.targetClass, t.targetMethod,
                        t.excisionType != null ? t.excisionType.name() : "",
                        t.requiresRoot, t.occurrences));
            }
        }
        PrivacyStats s = r.getSanitizationStats();
        ModuleAuditResult tel = r.getTelemetryModuleResult();
        ModuleAuditResult ai = r.getAiModuleResult();
        String status = r.getOverallSanitizationStatus() != null ? r.getOverallSanitizationStatus().name() : "";
        return new ApkPrivacyReport(
                r.getRiskLevel() != null ? r.getRiskLevel().name() : "",
                r.overallScore, r.hardwareScore, r.surveillanceScore, r.trackerScore, r.logLeakScore,
                r.totalClassesScanned, r.invasiveClassesCount,
                status, r.isSanitizationSuccessful(),
                tel != null && tel.status != null ? tel.status.name() : "",
                ai != null && ai.status != null ? ai.status.name() : "",
                s != null ? s.totalMutations() : 0,
                s != null ? s.telemetryTotalMutations() : 0,
                s != null ? s.aiTotalMutations() : 0,
                s != null ? s.classesModified : 0,
                s != null ? s.methodsSkipped : 0,
                s != null ? s.logCallsStripped : 0,
                s != null ? s.telephonyGettersBlanked : 0,
                s != null ? s.adIdsNeutralized : 0,
                threats);
    }
}
