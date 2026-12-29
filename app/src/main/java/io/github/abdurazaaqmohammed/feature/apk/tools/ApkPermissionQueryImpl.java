package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;
import android.content.pm.PackageInfo;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalyzer;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionCounts;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionQuery;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionRisk;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Permission analyzer adapter returning domain rows and localized labels. */
public final class ApkPermissionQueryImpl implements ApkPermissionQuery {

    private final Context appContext;

    public ApkPermissionQueryImpl() {
        this(null);
    }

    public ApkPermissionQueryImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public List<ApkPermissionItem> analyzePermissions(File apkFile) {
        if (appContext == null || apkFile == null) return Collections.emptyList();
        PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, apkFile);
        return fromFeatureEntries(ApkPermissionAnalyzer.analyze(appContext, pi));
    }

    @Override
    public ApkPermissionItem analyzeSinglePermission(String permission, List<String> declaredByApk) {
        if (appContext == null || permission == null) return null;
        Set<String> declared = declaredByApk == null ? Collections.<String>emptySet() : new HashSet<>(declaredByApk);
        return fromFeatureEntry(ApkPermissionAnalyzer.analyzeSingle(appContext, permission, declared));
    }

    @Override
    public ApkPermissionCounts countByRisk(List<ApkPermissionItem> items) {
        int[] counts = ApkPermissionAnalyzer.countByRisk(toFeatureEntries(items));
        return new ApkPermissionCounts(counts[0], counts[1], counts[2]);
    }

    @Override
    public String formatPlainSummary(List<ApkPermissionItem> items) {
        return ApkPermissionAnalyzer.formatPlainSummary(toFeatureEntries(items));
    }

    @Override
    public String shortComment(String permission) {
        if (appContext == null || permission == null) return null;
        return ApkPermissionAnalyzer.resolveShortComment(appContext, permission);
    }

    @Override
    public String riskLabel(ApkPermissionRisk risk) {
        int res = R.string.perm_risk_normal;
        if (risk == ApkPermissionRisk.HIGH) res = R.string.perm_risk_high;
        else if (risk == ApkPermissionRisk.MEDIUM) res = R.string.perm_risk_medium;
        return appContext != null ? appContext.getString(res) : (risk != null ? risk.name() : "");
    }

    private static List<ApkPermissionItem> fromFeatureEntries(List<ApkPermissionAnalyzer.Entry> entries) {
        List<ApkPermissionItem> out = new ArrayList<>();
        if (entries != null) {
            for (ApkPermissionAnalyzer.Entry e : entries) out.add(fromFeatureEntry(e));
        }
        return Collections.unmodifiableList(out);
    }

    private static ApkPermissionItem fromFeatureEntry(ApkPermissionAnalyzer.Entry e) {
        if (e == null) return null;
        return new ApkPermissionItem(e.fullName, e.shortName, e.title, e.description,
                e.protectionSummary, toDomainRisk(e.risk), e.declaredByApk);
    }

    private static List<ApkPermissionAnalyzer.Entry> toFeatureEntries(List<ApkPermissionItem> items) {
        List<ApkPermissionAnalyzer.Entry> out = new ArrayList<>();
        if (items != null) {
            for (ApkPermissionItem item : items) {
                if (item == null) continue;
                out.add(new ApkPermissionAnalyzer.Entry(
                        item.fullName(), item.shortName(), item.title(), item.description(),
                        item.protectionSummary(), toFeatureRisk(item.risk()), item.declaredByApk()));
            }
        }
        return out;
    }

    private static ApkPermissionRisk toDomainRisk(ApkPermissionAnalyzer.Risk risk) {
        if (risk == ApkPermissionAnalyzer.Risk.HIGH) return ApkPermissionRisk.HIGH;
        if (risk == ApkPermissionAnalyzer.Risk.MEDIUM) return ApkPermissionRisk.MEDIUM;
        return ApkPermissionRisk.NORMAL;
    }

    private static ApkPermissionAnalyzer.Risk toFeatureRisk(ApkPermissionRisk risk) {
        if (risk == ApkPermissionRisk.HIGH) return ApkPermissionAnalyzer.Risk.HIGH;
        if (risk == ApkPermissionRisk.MEDIUM) return ApkPermissionAnalyzer.Risk.MEDIUM;
        return ApkPermissionAnalyzer.Risk.NORMAL;
    }
}
