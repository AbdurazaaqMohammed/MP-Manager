package io.github.abdurazaaqmohammed.domain.apk.tools;

import android.content.pm.PackageInfo;

import com.reandroid.apk.APKLogger;

import java.io.File;
import java.util.List;

/** Overlay profile storage and injection entries of the overlay engine. */
public interface OverlayEnginePort {
    OverlayWidgetSpec copyWidget(OverlayWidgetSpec widget);

    File addOverlayToActivities(File inputApk, List<String> activityClassNames,
                                OverlayToastSpec toast, OverlayDialogSpec dialog,
                                APKLogger logger) throws Exception;

    List<String> toastNames();

    List<String> dialogNames();

    OverlayToastSpec getToast(String name);

    OverlayDialogSpec getDialog(String name);

    void putToast(String name, OverlayToastSpec options);

    void putDialog(String name, OverlayDialogSpec options);

    void removeToast(String name);

    void removeDialog(String name);

    PackageInfo packageInfo(File apkFile);
}
