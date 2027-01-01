package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Classified permission row with display texts and risk level.
 */
public record ApkPermissionItem(String fullName, String shortName, String title, String description,
                                String protectionSummary, ApkPermissionRisk risk, boolean declaredByApk) {

    public ApkPermissionItem {
        fullName = fullName == null ? "" : fullName;
        shortName = shortName == null ? "" : shortName;
        title = title == null ? "" : title;
        description = description == null ? "" : description;
        protectionSummary = protectionSummary == null ? "" : protectionSummary;
        risk = risk == null ? ApkPermissionRisk.NORMAL : risk;
    }

    /** Returns true when this row matches an already lower-cased query. */
    public boolean matchesQuery(String lowerQuery) {
        if (lowerQuery == null || lowerQuery.isEmpty()) return true;
        return fullName.toLowerCase(java.util.Locale.ROOT).contains(lowerQuery)
                || shortName.toLowerCase(java.util.Locale.ROOT).contains(lowerQuery)
                || title.toLowerCase(java.util.Locale.ROOT).contains(lowerQuery)
                || description.toLowerCase(java.util.Locale.ROOT).contains(lowerQuery);
    }
}
