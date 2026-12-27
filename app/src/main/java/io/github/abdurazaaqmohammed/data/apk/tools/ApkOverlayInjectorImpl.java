package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.feature.apk.OverlayInjectorUtil;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkActivityEntry;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdurazaaqmohammed.util.misc.ToastInjectorUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Overlay injection and toast removal adapter. */
public final class ApkOverlayInjectorImpl implements ApkOverlayInjector {

    private final Context appContext;

    public ApkOverlayInjectorImpl() {
        this(null);
    }

    public ApkOverlayInjectorImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public OverlayWidgetSpec copyWidget(OverlayWidgetSpec widget) {
        if (widget == null) return null;
        return OverlaySpecMapper.fromWidget(
                OverlayInjectorUtil.copyWidget(OverlaySpecMapper.toWidget(widget)));
    }

    @Override
    public File injectOverlays(File inputApk, List<String> activityClassNames,
                               OverlayToastSpec toast, OverlayDialogSpec dialog) throws Exception {
        return OverlayInjectorUtil.addOverlayToActivities(appContext, inputApk, activityClassNames,
                OverlaySpecMapper.toToast(toast), OverlaySpecMapper.toDialog(dialog), ApkToolLoggers.NOOP);
    }

    @Override
    public File addToastToActivities(File inputApk, List<String> activityClassNames,
                                     String toastMessage) throws Exception {
        return ToastInjectorUtil.addToastToActivities(appContext, inputApk, activityClassNames,
                toastMessage, ApkToolLoggers.NOOP);
    }

    @Override
    public File injectOverlays(File inputApk, List<String> activityClassNames,
                               OverlayToastSpec toast, OverlayDialogSpec dialog,
                               java.util.function.Consumer<String> log) throws Exception {
        return OverlayInjectorUtil.addOverlayToActivities(appContext, inputApk, activityClassNames,
                OverlaySpecMapper.toToast(toast), OverlaySpecMapper.toDialog(dialog), toLogger(log));
    }

    @Override
    public File removeAllToasts(File inputApk) throws Exception {
        return ToastInjectorUtil.removeAllToasts(appContext, inputApk, ApkToolLoggers.NOOP);
    }

    @Override
    public File removeAllToasts(File inputApk, java.util.function.Consumer<String> log) throws Exception {
        return ToastInjectorUtil.removeAllToasts(appContext, inputApk, toLogger(log));
    }

    private static com.reandroid.apk.APKLogger toLogger(java.util.function.Consumer<String> log) {
        if (log == null) return ApkToolLoggers.NOOP;
        return new com.reandroid.apk.APKLogger() {
            @Override public void logMessage(String msg) { log.accept(msg); }
            @Override public void logError(String msg, Throwable tr) {
                String suffix = tr != null && tr.getMessage() != null && !tr.getMessage().isEmpty()
                        ? ": " + tr.getMessage() : "";
                log.accept(String.valueOf(msg) + suffix);
            }
            @Override public void logVerbose(String msg) { log.accept(msg); }
        };
    }

    @Override
    public List<ApkActivityEntry> listActivities(String apkPath) {
        if (appContext == null || apkPath == null) return Collections.emptyList();
        List<ActivityInfo> infos = ToastInjectorUtil.getActivities(appContext, apkPath);
        if (infos == null || infos.isEmpty()) return Collections.emptyList();
        PackageManager pm = appContext.getPackageManager();
        List<ApkActivityEntry> out = new ArrayList<>(infos.size());
        for (ActivityInfo ai : infos) {
            if (ai == null) continue;
            String label = ai.name;
            try {
                CharSequence l = ai.loadLabel(pm);
                if (l != null && l.length() > 0) label = l.toString();
            } catch (Exception ignored) {
            }
            out.add(new ApkActivityEntry(ai.name, label));
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public String findMainLauncherActivity(String apkPath, String packageName) {
        if (appContext == null || apkPath == null) return null;
        return ToastInjectorUtil.findMainLauncherActivity(appContext, apkPath, packageName);
    }

    @Override
    public String packageNameOf(String apkPath) {
        if (appContext == null || apkPath == null) return "";
        try {
            PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, new File(apkPath));
            if (pi == null) return "";
            if (pi.packageName != null) return pi.packageName;
            return pi.applicationInfo != null && pi.applicationInfo.packageName != null
                    ? pi.applicationInfo.packageName : "";
        } catch (Exception e) {
            return "";
        }
    }
}
