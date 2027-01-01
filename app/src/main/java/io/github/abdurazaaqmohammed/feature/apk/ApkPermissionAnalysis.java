package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.apk.PermissionCategoryRules;
import io.github.abdurazaaqmohammed.domain.apk.PermissionRiskRules;
import io.github.abdurazaaqmohammed.feature.api.ResIds;

/**
 * Classifies APK requested permissions by risk level (High, Medium, Normal) and
 * resolves human-readable titles, purpose explanations, and protection summaries.
 * Pure analysis extracted verbatim from ui/apk/ApkPermissionAnalyzer; view
 * styling stays in the ui adapter.
 */
public final class ApkPermissionAnalysis {

    /** Permission texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.ApkPermissionAnalysisTexts> texts =
            () -> { throw new IllegalStateException("ApkPermissionAnalysisTexts not bound"); };

    /** Binds the permission texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.ApkPermissionAnalysisTexts> supplier) { texts = supplier; }

    public enum Risk {
        HIGH("perm_risk_high"),
        MEDIUM("perm_risk_medium"),
        NORMAL("perm_risk_normal");

        @StringRes
        private final String labelName;

        Risk(String labelName) {
            this.labelName = labelName;
        }

        @NonNull
        public String getLabel(@NonNull Context context) {
            return ResIds.string(context, labelName);
        }
    }

    public static final class Entry {
        public final String fullName;
        public final String shortName;
        public final String title;
        public final String description;
        public final String protectionSummary;
        public final Risk risk;
        public final boolean declaredByApk;

        public Entry(@NonNull String fullName,
                     @NonNull String shortName,
                     @NonNull String title,
                     @NonNull String description,
                     @NonNull String protectionSummary,
                     @NonNull Risk risk,
                     boolean declaredByApk) {
            this.fullName = fullName;
            this.shortName = shortName;
            this.title = title;
            this.description = description;
            this.protectionSummary = protectionSummary;
            this.risk = risk;
            this.declaredByApk = declaredByApk;
        }

        public boolean matchesQuery(@NonNull String lowerQuery) {
            if (lowerQuery.isEmpty()) return true;
            return fullName.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || shortName.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || title.toLowerCase(Locale.ROOT).contains(lowerQuery)
                    || description.toLowerCase(Locale.ROOT).contains(lowerQuery);
        }
    }

    private ApkPermissionAnalysis() {
    }

    @NonNull
    public static List<Entry> analyze(@NonNull Context context, @Nullable PackageInfo pi) {
        if (pi == null || pi.requestedPermissions == null || pi.requestedPermissions.length == 0) {
            return Collections.emptyList();
        }
        Set<String> declaredSet = collectDeclaredNames(pi);
        Set<String> uniquePerms = new LinkedHashSet<>();
        for (String p : pi.requestedPermissions) {
            if (p != null) {
                String trimmed = p.trim();
                if (!trimmed.isEmpty()) uniquePerms.add(trimmed);
            }
        }
        List<Entry> entries = new ArrayList<>(uniquePerms.size());
        for (String perm : uniquePerms) {
            entries.add(analyzeSingle(context, perm, declaredSet));
        }
        Collections.sort(entries, (a, b) -> {
            int r = Integer.compare(a.risk.ordinal(), b.risk.ordinal());
            return r != 0 ? r : a.shortName.compareToIgnoreCase(b.shortName);
        });
        return entries;
    }

    @NonNull
    public static Set<String> collectDeclaredNames(@Nullable PackageInfo pi) {
        if (pi == null || pi.permissions == null || pi.permissions.length == 0) {
            return Collections.emptySet();
        }
        Set<String> set = new HashSet<>(pi.permissions.length);
        for (PermissionInfo info : pi.permissions) {
            if (info != null && !TextUtils.isEmpty(info.name)) {
                set.add(info.name);
            }
        }
        return set;
    }

    @NonNull
    public static Entry analyzeSingle(@NonNull Context context,
                                      @NonNull String perm,
                                      @Nullable Set<String> declaredByApkSet) {
        PackageManager pm = context.getPackageManager();
        PermissionInfo sysInfo = null;
        try {
            sysInfo = pm.getPermissionInfo(perm, 0);
        } catch (Exception ignored) {
        }
        boolean declaredByApk = declaredByApkSet != null && declaredByApkSet.contains(perm);
        String shortName = extractShortName(perm);
        Risk risk = classifyRisk(perm, sysInfo);
        String title = resolveTitle(pm, perm, shortName, sysInfo);
        String description = resolveDescription(context, pm, perm, sysInfo, declaredByApk);
        String protectionSummary = resolveProtectionSummary(context, sysInfo, declaredByApk);
        return new Entry(perm, shortName, title, description, protectionSummary, risk, declaredByApk);
    }

    @NonNull
    public static int[] countByRisk(@NonNull List<Entry> entries) {
        int high = 0;
        int medium = 0;
        int normal = 0;
        for (Entry e : entries) {
            if (e.risk == Risk.HIGH) high++;
            else if (e.risk == Risk.MEDIUM) medium++;
            else normal++;
        }
        return new int[]{high, medium, normal};
    }

    @NonNull
    public static String formatPlainSummary(@NonNull List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (i > 0) sb.append('\n');
            sb.append('[').append(e.risk.name()).append("] ").append(e.fullName);
        }
        return sb.toString();
    }

    @NonNull
    private static Risk classifyRisk(@NonNull String perm, @Nullable PermissionInfo sysInfo) {
        if (ApkPermissionCatalog.HIGH_RISK_PERMISSIONS.contains(perm)) return Risk.HIGH;
        if (ApkPermissionCatalog.MEDIUM_RISK_PERMISSIONS.contains(perm)) return Risk.MEDIUM;
        if (ApkPermissionCatalog.NORMAL_RISK_PERMISSIONS.contains(perm)) return Risk.NORMAL;

        io.github.abdurazaaqmohammed.domain.apk.PermissionRiskRules riskRules =
                PermissionRiskRules.defaultInstance;
        if (riskRules.isImplicitlyNormalPermission(perm)) {
            return Risk.NORMAL;
        }
        if (riskRules.isForegroundServicePermission(perm)) {
            return Risk.MEDIUM;
        }

        if (sysInfo != null) {
            int base = sysInfo.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
            if (base == PermissionInfo.PROTECTION_DANGEROUS) {
                return Risk.HIGH;
            }
            if (base == PermissionInfo.PROTECTION_SIGNATURE
                    || base == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0
                    || (sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_APPOP) != 0) {
                return Risk.MEDIUM;
            }
            return Risk.NORMAL;
        }

        String upper = perm.toUpperCase(Locale.ROOT);
        if (upper.contains("SUPERUSER")
                || upper.contains(".ROOT")
                || upper.contains("INSTALL_PACKAGE")
                || upper.contains("DELETE_PACKAGE")
                || upper.contains("OVERLAY")
                || upper.contains("GET_INSTALLED_APPS")
                || upper.contains("READ_SMS")
                || upper.contains("CALL_LOG")
                || upper.contains("ACCESSIBILITY")) {
            return Risk.HIGH;
        }
        return Risk.NORMAL;
    }

    @NonNull
    private static String extractShortName(@NonNull String perm) {
        if (PermissionCategoryRules.defaultInstance.isHardwareFeatureName(perm)) {
            return perm.substring("android.hardware.".length()).replace('.', '_');
        }
        int dot = perm.lastIndexOf('.');
        if (dot >= 0 && dot < perm.length() - 1) {
            return perm.substring(dot + 1);
        }
        return perm;
    }

    @NonNull
    private static String resolveTitle(@NonNull PackageManager pm,
                                       @NonNull String perm,
                                       @NonNull String shortName,
                                       @Nullable PermissionInfo sysInfo) {
        if (sysInfo != null) {
            try {
                CharSequence label = sysInfo.loadLabel(pm);
                if (label != null) {
                    String s = label.toString().trim();
                    if (!s.isEmpty()
                            && !s.equals(perm)
                            && !s.startsWith("android.permission.")
                            && !s.startsWith("com.")
                            && !s.startsWith("org.")) {
                        return capitalizeFirst(s);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return humanizeShortName(shortName);
    }

    @NonNull
    private static String resolveDescription(@NonNull Context context,
                                             @NonNull PackageManager pm,
                                             @NonNull String perm,
                                             @Nullable PermissionInfo sysInfo,
                                             boolean declaredByApk) {
        if (sysInfo != null) {
            try {
                CharSequence desc = sysInfo.loadDescription(pm);
                if (desc != null) {
                    String clean = desc.toString().replaceAll("\\s+", " ").trim();
                    if (clean.length() >= 8
                            && !clean.equals(perm)
                            && !clean.startsWith("android.permission.")) {
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        String curatedName = ApkPermissionCatalog.CURATED_DESCRIPTIONS.get(perm);
        if (curatedName != null) {
            return ResIds.string(context, curatedName);
        }
        if (perm.startsWith("android.permission.FOREGROUND_SERVICE_")) {
            return texts.get().descForegroundService();
        }
        if (perm.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")) {
            return texts.get().descDynamicReceiver();
        }
        if (perm.endsWith(".C2D_MESSAGE")) {
            return texts.get().descPush();
        }
        if (perm.contains(".BADGE_")) {
            return texts.get().descBadge();
        }
        if (perm.startsWith("android.hardware.")) {
            return texts.get().descHardware();
        }
        return declaredByApk
                ? texts.get().descDeclaredByApk()
                : texts.get().descCustomFallback();
    }

    @NonNull
    private static String resolveProtectionSummary(@NonNull Context context,
                                                   @Nullable PermissionInfo sysInfo,
                                                   boolean declaredByApk) {
        if (sysInfo == null) {
            return declaredByApk
                    ? texts.get().protApkDeclared()
                    : texts.get().protCustom();
        }
        int base = sysInfo.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
        String baseLabel;
        if (base == PermissionInfo.PROTECTION_DANGEROUS) {
            baseLabel = texts.get().protDangerous();
        } else if (base == PermissionInfo.PROTECTION_SIGNATURE
                || base == PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM) {
            baseLabel = texts.get().protSignature();
        } else {
            baseLabel = texts.get().protNormal();
        }

        List<String> extras = new ArrayList<>(2);
        if ((sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0) {
            extras.add(texts.get().protPrivileged());
        }
        if ((sysInfo.protectionLevel & PermissionInfo.PROTECTION_FLAG_APPOP) != 0) {
            extras.add(texts.get().protAppop());
        }
        if (extras.isEmpty()) return baseLabel;
        return baseLabel + " (" + TextUtils.join(", ", extras) + ")";
    }

    @NonNull
    private static String humanizeShortName(@NonNull String shortName) {
        String[] parts = shortName.split("[_.]+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            String upper = part.toUpperCase(Locale.ROOT);
            if ("WIFI".equals(upper)) {
                sb.append("Wi-Fi");
            } else if (ApkPermissionCatalog.ACRONYMS.contains(upper)) {
                sb.append(upper);
            } else {
                String lower = part.toLowerCase(Locale.ROOT);
                sb.append(Character.toUpperCase(lower.charAt(0)));
                if (lower.length() > 1) sb.append(lower.substring(1));
            }
        }
        return sb.length() == 0 ? shortName : sb.toString();
    }

    @NonNull
    private static String capitalizeFirst(@NonNull String text) {
        if (text.isEmpty()) return text;
        char first = text.charAt(0);
        if (Character.isLowerCase(first)) {
            return Character.toUpperCase(first) + text.substring(1);
        }
        return text;
    }

    /**
     * Resolves a concise, localized permission comment for manifest display,
     * preferring system-provided labels/descriptions and falling back to curated
     * descriptions. Returns {@code null} for unknown custom permissions.
     */
    @Nullable
    public static String resolveShortComment(@NonNull Context context, @NonNull String perm) {
        if (perm.trim().isEmpty()) return null;
        PackageManager pm = context.getPackageManager();
        PermissionInfo sysInfo = null;
        try {
            sysInfo = pm.getPermissionInfo(perm, 0);
        } catch (Exception ignored) {
        }
        String shortName = extractShortName(perm);
        if (sysInfo != null) {
            try {
                CharSequence label = sysInfo.loadLabel(pm);
                if (label != null) {
                    String clean = label.toString().replaceAll("\\s+", " ").trim();
                    if (!clean.isEmpty()
                            && !clean.equals(perm)
                            && !clean.equalsIgnoreCase(shortName)
                            && !clean.startsWith("android.permission.")
                            && !clean.startsWith("com.")
                            && !clean.startsWith("org.")) {
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
            try {
                CharSequence desc = sysInfo.loadDescription(pm);
                if (desc != null) {
                    String clean = desc.toString().replaceAll("\\s+", " ").trim();
                    if (clean.length() >= 8
                            && !clean.equals(perm)
                            && !clean.equalsIgnoreCase(shortName)
                            && !clean.startsWith("android.permission.")) {
                        int dotIdx = clean.indexOf(". ");
                        if (dotIdx > 0) {
                            clean = clean.substring(0, dotIdx + 1);
                        }
                        if (clean.length() > 140) {
                            clean = clean.substring(0, 137).trim() + "...";
                        }
                        return capitalizeFirst(clean);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        String curatedName = ApkPermissionCatalog.CURATED_DESCRIPTIONS.get(perm);
        if (curatedName != null) {
            return ResIds.string(context, curatedName);
        }
        return null;
    }
}
