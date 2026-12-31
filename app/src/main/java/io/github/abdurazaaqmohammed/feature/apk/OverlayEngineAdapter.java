package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import android.content.pm.PackageInfo;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.extract.InstallPackageInfo;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayWidgetSpec;

/** Composition-side adapter exposing the overlay engine through the domain port. */
public final class OverlayEngineAdapter implements OverlayEnginePort {

    private final Context appContext;

    public OverlayEngineAdapter(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public OverlayWidgetSpec copyWidget(OverlayWidgetSpec widget) {
        if (widget == null) return null;
        return OverlaySpecMapper.fromWidget(
                OverlayOptions.copyWidget(OverlaySpecMapper.toWidget(widget)));
    }

    @Override
    public File addOverlayToActivities(File inputApk, List<String> activityClassNames,
                                       OverlayToastSpec toast, OverlayDialogSpec dialog,
                                       APKLogger logger) throws Exception {
        return OverlayInjectorUtil.addOverlayToActivities(appContext, inputApk, activityClassNames,
                OverlaySpecMapper.toToast(toast), OverlaySpecMapper.toDialog(dialog), logger);
    }

    @Override
    public List<String> toastNames() {
        return OverlayProfiles.toastNames(appContext);
    }

    @Override
    public List<String> dialogNames() {
        return OverlayProfiles.dialogNames(appContext);
    }

    @Override
    public OverlayToastSpec getToast(String name) {
        return OverlaySpecMapper.fromToast(OverlayProfiles.getToast(appContext, name));
    }

    @Override
    public OverlayDialogSpec getDialog(String name) {
        return OverlaySpecMapper.fromDialog(OverlayProfiles.getDialog(appContext, name));
    }

    @Override
    public void putToast(String name, OverlayToastSpec options) {
        OverlayProfiles.putToast(appContext, name, OverlaySpecMapper.toToast(options));
    }

    @Override
    public void putDialog(String name, OverlayDialogSpec options) {
        OverlayProfiles.putDialog(appContext, name, OverlaySpecMapper.toDialog(options));
    }

    @Override
    public void removeToast(String name) {
        OverlayProfiles.removeToast(appContext, name);
    }

    @Override
    public void removeDialog(String name) {
        OverlayProfiles.removeDialog(appContext, name);
    }

    @Override
    public InstallPackageInfo packageInfo(File apkFile) {
        PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, apkFile);
        if (pi == null) return null;
        String pkg = pi.packageName != null ? pi.packageName
                : (pi.applicationInfo != null ? pi.applicationInfo.packageName : null);
        return new InstallPackageInfo(pkg);
    }
}
