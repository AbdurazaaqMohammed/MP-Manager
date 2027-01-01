package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** Smali overlay toast/dialog injection and toast removal operations. */
public interface ApkOverlayInjector {

    String TOAST_HELPER = "showMPManagerToast";
    String DIALOG_HELPER = "showMPManagerDialog";
    String DONT_SHOW_KEY = "mpmanager_overlay_dontshow";
    String SHOW_ONCE_KEY = "mpmanager_overlay_shown_once";
    String VIDEO_ASSET_NAME = "mpvid.mp4";
    long MAX_VIDEO_BYTES = 25L * 1024L * 1024L;
    String AUDIO_ASSET_NAME = "mpaud.mp3";
    long MAX_AUDIO_BYTES = 10L * 1024L * 1024L;

    OverlayWidgetSpec copyWidget(OverlayWidgetSpec widget);

    File injectOverlays(File inputApk, List<String> activityClassNames,
                        OverlayToastSpec toast, OverlayDialogSpec dialog) throws Exception;

    File addToastToActivities(File inputApk, List<String> activityClassNames, String toastMessage) throws Exception;

    File injectOverlays(File inputApk, List<String> activityClassNames,
                        OverlayToastSpec toast, OverlayDialogSpec dialog,
                        java.util.function.Consumer<String> log) throws Exception;

    File removeAllToasts(File inputApk) throws Exception;

    File removeAllToasts(File inputApk, java.util.function.Consumer<String> log) throws Exception;

    List<ApkActivityEntry> listActivities(String apkPath);

    String findMainLauncherActivity(String apkPath, String packageName);

    String packageNameOf(String apkPath);
}
