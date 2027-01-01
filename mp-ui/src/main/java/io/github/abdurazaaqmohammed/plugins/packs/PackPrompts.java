package io.github.abdurazaaqmohammed.plugins.packs;

import android.R;
import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import java.util.HashSet;
import java.lang.ref.WeakReference;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * "This tool is a downloadable pack" prompt used when a tool id is known
 * to the catalog but its pack is not installed. Handles download, checksum
 * verification and install, then runs onInstalled (e.g. recreate the host).
 */
public final class PackPrompts {

    /** Pack prompt texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.plugins.PackPromptTexts> texts =
            () -> { throw new IllegalStateException("PackPromptTexts not bound"); };

    /** Binds the pack prompt texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.plugins.PackPromptTexts> supplier) { texts = supplier; }

    private static final Set<String> DOWNLOADING = new HashSet<>();

    public static synchronized boolean isDownloading(String packId) {
        return DOWNLOADING.contains(packId);
    }

    private PackPrompts() {
    }

    /**
     * @return true when a prompt was shown (tool is a known pack tool),
     *         false when the id is unknown entirely.
     */
    public static boolean showForTool(Activity activity, LinearLayout box, String toolId, Runnable onInstalled) {
        List<PackDescriptor> catalog = PackCatalog.load(activity);
        PackDescriptor pack = PackCatalog.packForTool(catalog, toolId);
        if (pack == null) {
            TextView t = new TextView(activity);
            t.setText("Unknown tool");
            box.addView(t);
            return false;
        }
        box.addView(promptView(activity, pack, toolId, onInstalled));
        return true;
    }

    public static View promptView(Activity activity, PackDescriptor pack, String toolId, Runnable onInstalled) {
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density + 0.5f);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPaddingRelative(pad, pad, pad, pad);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(activity);
        AppFont.applyTo(title);
        title.setTextSize(18);
        PackDescriptor.ToolMeta meta = pack.tool(toolId);
        title.setText(meta != null ? meta.title : pack.title);
        root.addView(title);

        TextView desc = new TextView(activity);
        AppFont.applyTo(desc);
        desc.setText("Part of the downloadable \"" + pack.title + "\" pack (v" + pack.versionName + ")."
                + (pack.hasChecksum() ? " Checksum verified on install."
                : PackSignatures.isDebuggable(activity)
                        ? " No checksum published for this build \u2014 local builds only, install only if you trust the source."
                        : " No checksum published for this build \u2014 release builds refuse to install it."));
        desc.setPaddingRelative(0, pad / 2, 0, pad / 2);
        root.addView(desc);

        MaterialButton action = UiButtons.create(
                activity,
                PackManager.isInstalled(activity, pack.id) ? "Update pack" : "Download pack",
                UiButtons.Variant.PRIMARY);
        boolean installable = pack.hasChecksum() || PackSignatures.isDebuggable(activity);
        action.setEnabled(installable && pack.supportsDevice() && !isDownloading(pack.id));
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionLp.topMargin = UiButtons.dp(activity, 4);
        root.addView(action, actionLp);
        action.setOnClickListener(v -> {
            action.setEnabled(false);
            Runnable doDownload = () -> startDownload(activity, pack, onInstalled, action);
            if (!pack.hasChecksum()) {
                AlertDialog confirmDialog = DialogUtil.showStyled(BaseDialog.builder(activity)
                        .setTitle(pack.title)
                        .setMessage("No checksum is published for this pack build. Release builds refuse to install it, so only proceed on a debug build. Continue?")
                        .setNegativeButton(R.string.cancel, (d, w) -> action.setEnabled(true))
                        .setPositiveButton("Download", (d, w) -> doDownload.run()));
            } else {
                doDownload.run();
            }
        });
        return root;
    }


    /** Download + install without a prompt view (e.g. from the ToolsHub store). */
    public static void downloadPack(Activity activity, PackDescriptor pack, Runnable onInstalled) {
        startDownload(activity, pack, onInstalled, null);
    }

    public static void downloadPack(Activity activity, PackDescriptor pack, Runnable onInstalled, View action) {
        startDownload(activity, pack, onInstalled, action);
    }

    private static void startDownload(Activity activity, PackDescriptor pack, Runnable onInstalled, View action) {
        if (!pack.supportsDevice()) {
            MpFeedback.show(activity, String.format(texts.get().toolsHubMinSdk(), pack.minSdk()), null);
            return;
        }
        if (!pack.hasChecksum()) {
            MpFeedback.show(activity, "Pack has no published checksum; refresh the catalog or install a local test APK.", null);
            if (action != null) action.setEnabled(true);
            return;
        }
        synchronized (PackPrompts.class) {
            if (!DOWNLOADING.add(pack.id)) {
                MpFeedback.show(activity, "This pack is already downloading", null);
                return;
            }
        }
        Context appContext = activity.getApplicationContext();
        WeakReference<Activity> owner = new WeakReference<>(activity);
        WeakReference<View> actionView = new WeakReference<>(action);
        if (pack.download().url().isEmpty()) {
            synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
            MpFeedback.show(activity, "Download URL is missing", null);
            if (action != null) action.setEnabled(true);
            return;
        }
        MpFeedback.show(activity, "Downloading " + pack.title + "\u2026", null);
        AppExecutors.io().execute(() -> {
            File downloaded = PackManager.downloadWithControlBlocking(appContext, pack, null, null);
            if (downloaded == null) {
                synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
                AppExecutors.mainHandler().post(() -> {
                    Activity live = owner.get();
                    if (live != null) MpFeedback.show(live, "Download failed", null);
                    View button = actionView.get();
                    if (button != null) button.setEnabled(true);
                });
                return;
            }
            String error = PackManager.installDownloadedPack(appContext, pack, downloaded);
            downloaded.delete();
            synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
            AppExecutors.mainHandler().post(() -> {
                if (error == null) {
                    Activity live = owner.get();
                    if (live != null) MpFeedback.show(live, pack.title + " installed", null);
                    if (live != null && !live.isFinishing() && !live.isDestroyed() && onInstalled != null) onInstalled.run();
                } else {
                    Activity live = owner.get();
                    if (live != null) MpFeedback.show(live, error, null);
                    View button = actionView.get();
                    if (button != null) button.setEnabled(true);
                }
            });
        });
    }
}
