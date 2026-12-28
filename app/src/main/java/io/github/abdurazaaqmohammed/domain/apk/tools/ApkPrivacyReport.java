package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Privacy audit scores, module statuses, mutation counts, and threat list.
 */
public record ApkPrivacyReport(
        String riskLevel,
        int overallScore,
        int hardwareScore,
        int surveillanceScore,
        int trackerScore,
        int logLeakScore,
        int totalClassesScanned,
        int invasiveClassesCount,
        String overallSanitizationStatus,
        boolean sanitizationSuccessful,
        String telemetryModuleStatus,
        String aiModuleStatus,
        int totalMutations,
        int telemetryMutations,
        int aiMutations,
        int classesModified,
        int methodsSkipped,
        int logCallsStripped,
        int telephonyGettersBlanked,
        int adIdsNeutralized,
        List<ApkPrivacyThreat> threats) {
    public ApkPrivacyReport {
        riskLevel = riskLevel == null ? "" : riskLevel;
        overallSanitizationStatus = overallSanitizationStatus == null ? "" : overallSanitizationStatus;
        telemetryModuleStatus = telemetryModuleStatus == null ? "" : telemetryModuleStatus;
        aiModuleStatus = aiModuleStatus == null ? "" : aiModuleStatus;
        threats = threats == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(threats));
    }

}
