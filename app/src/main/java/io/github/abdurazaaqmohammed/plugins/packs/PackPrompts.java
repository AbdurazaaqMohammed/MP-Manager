package io.github.abdurazaaqmohammed.plugins.packs;

import android.R;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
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
        root.setPadding(pad, pad, pad, pad);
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
        desc.setPadding(0, pad / 2, 0, pad / 2);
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
                AlertDialog confirmDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(pack.title)
                        .setMessage("No checksum is published for this pack build. Release builds refuse to install it, so only proceed on a debug build. Continue?")
                        .setNegativeButton(R.string.cancel, (d, w) -> action.setEnabled(true))
                        .setPositiveButton("Download", (d, w) -> doDownload.run()));
                applyChrome(confirmDialog);
            } else {
                doDownload.run();
            }
        });
        return root;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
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
            MpFeedback.show(activity, activity.getString(
                    io.github.abdurazaaqmohammed.MPManager.R.string.tools_hub_min_sdk, pack.minSdk()), null);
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
        long downloadId = PackManager.enqueueDownload(activity, pack);
        if (downloadId < 0) {
            synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
            MpFeedback.show(activity, "Download URL is missing", null);
            if (action != null) action.setEnabled(true);
            return;
        }
        MpFeedback.show(activity, "Downloading " + pack.title + "\u2026", null);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != downloadId) return;
                try {
                    context.unregisterReceiver(this);
                } catch (Exception ignored) {
                }
                DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
                boolean ok = false;
                try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(id))) {
                    if (c.moveToFirst()) {
                        int status = c.getInt(c.getColumnIndex(DownloadManager.COLUMN_STATUS));
                        ok = status == DownloadManager.STATUS_SUCCESSFUL;
                    }
                } catch (Exception ignored) {
                }
                if (!ok) {
                    synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
                    Activity live = owner.get();
                    if (live != null) MpFeedback.show(live, "Download failed", null);
                    View button = actionView.get();
                    if (button != null) button.setEnabled(true);
                    return;
                }
                File downloaded = PackManager.downloadOutput(appContext, pack.id);
                AppExecutors.io().execute(() -> {
                    String error = PackManager.installDownloadedPack(appContext, pack, downloaded);
                    synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
                    new Handler(Looper.getMainLooper()).post(() -> {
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
        };
        try {
            // ACTION_DOWNLOAD_COMPLETE is a protected broadcast sent by the
            // DownloadProvider (another UID), so the receiver MUST be
            // exported: RECEIVER_NOT_EXPORTED drops it silently and the pack
            // is never installed. Only the system can send a protected
            // broadcast, so exporting it exposes nothing.
            if (Build.VERSION.SDK_INT > 32) {
                appContext.registerReceiver(receiver,
                        new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                        Context.RECEIVER_EXPORTED);
            } else {
                appContext.registerReceiver(receiver,
                        new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
            }
        } catch (Exception error) {
            synchronized (PackPrompts.class) { DOWNLOADING.remove(pack.id); }
            DownloadManager manager = (DownloadManager) appContext.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager != null) manager.remove(downloadId);
            MpFeedback.show(activity, "Could not start pack download", null);
            if (action != null) action.setEnabled(true);
        }
    }
}
