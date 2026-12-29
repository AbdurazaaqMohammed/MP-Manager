package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.feature.apk.ApkCompareUtil;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareResult;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareTools;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** APK comparison and batch filter adapter. */
public final class ApkCompareToolsImpl implements ApkCompareTools {

    private final Context appContext;

    public ApkCompareToolsImpl() {
        this(null);
    }

    public ApkCompareToolsImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public ApkCompareResult analyzeCompare(File apk1, File apk2) {
        ApkCompareUtil.Result r = ApkCompareUtil.analyze(appContext, apk1, apk2);
        return new ApkCompareResult(r.reportText, r.hasDex1, r.hasDex2, r.hasArsc1, r.hasArsc2);
    }

    @Override
    public String compareReport(File apk1, File apk2) {
        return ApkCompareUtil.compare(appContext, apk1, apk2);
    }

    @Override
    public boolean canCompareDex(ApkCompareResult result) {
        return result != null && result.hasDex1() && result.hasDex2();
    }

    @Override
    public boolean canCompareArsc(ApkCompareResult result) {
        return result != null && result.hasArsc1() && result.hasArsc2();
    }

    @Override
    public List<String> availableCompareActions(ApkCompareResult result) {
        List<String> actions = new ArrayList<>();
        actions.add(ACTION_ZIP);
        if (canCompareDex(result)) actions.add(ACTION_DEX);
        if (canCompareArsc(result)) actions.add(ACTION_ARSC);
        return Collections.unmodifiableList(actions);
    }

    @Override
    public List<File> filterBatchApkFiles(List<File> files) {
        List<File> out = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile() && ApkIconHelper.isApkArchiveName(f.getName())) {
                    out.add(f);
                }
            }
        }
        return Collections.unmodifiableList(out);
    }
}
