package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * One privacy or tracking finding detected in an APK.
 */
public record ApkPrivacyThreat(
        String category,
        String title,
        String description,
        String targetClass,
        String targetMethod,
        String excisionType,
        boolean requiresRoot,
        int occurrences) {
    public ApkPrivacyThreat {
        category = category == null ? "" : category;
        title = title == null ? "" : title;
        description = description == null ? "" : description;
        targetClass = targetClass == null ? "" : targetClass;
        targetMethod = targetMethod == null ? "" : targetMethod;
        excisionType = excisionType == null ? "" : excisionType;
    }

}
