package io.github.abdu.ui.files;
/** Click dispatch pipeline extracted from FileOpener: saved defaults, backup routing, app list, readable staging. */
import io.github.abdu.domain.files.BackupOpenPolicy;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.webpreview.integration.WebPreviewActionHandler;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.PackageMetaCache;
import io.github.abdu.util.text.MimeUtil;
import io.github.abdu.plugins.ipc.PluginEvents;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class FileOpenerClickDispatch {
    private FileOpenerClickDispatch() {}

    public static String defaultAppKey(String mime) {
        return MimeUtil.defaultAppKey(mime);
    }

    public static boolean isCompareDiffContent(File file) {
        if (file == null || !file.isFile() || !appReadable(file)) return false;
        try {
            return ArchiveBrowseUtil.isZipLike(file)
                    && MimeUtil.MIME_DEX_COMPARE.equals(MimeUtil.getRealMimeType(file));
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void launchAppForMime(FileOpener opener, ResolveInfo info, Uri uri, String mime) {
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
        intent.setClassName(info.activityInfo.packageName, info.activityInfo.name);
        opener.host.hostContext().startActivity(intent);
    }

    /**
     * Launches the saved external default for {@code mime} on its saved
     * component. The target receives the read grant and ClipData for the
     * content URI. Only a genuinely unavailable target clears the stale
     * default. An unrelated launch failure keeps it for the caller.
     */
    private static boolean tryLaunchDefaultApp(FileOpener opener, Uri uri, String mime) {
        if (mime == null || uri == null) return false;
        AppSettingsPrefsPort prefs = UiPortsPrefs.appSettingsPrefs();
        String def = prefs.getString(defaultAppKey(mime), null);
        if (def == null) return false;
        ComponentName cn = ComponentName.unflattenFromString(def);
        if (cn == null) {
            prefs.remove(defaultAppKey(mime));
            return false;
        }
        try {
            Intent launch = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .setComponent(cn);
            launch.setClipData(ClipData.newRawUri(uri.toString(), uri));
            opener.host.hostContext().startActivity(launch);
            return true;
        } catch (ActivityNotFoundException e) {
            prefs.remove(defaultAppKey(mime));
            return false;
        } catch (Exception e) {
            // SecurityException and friends: the default may still be valid in
            // another context, so keep it and fall back.
            return false;
        }
    }

    /**
     * Probes the MIME candidates for the file and launches the saved
     * external default when one matches. {@code logicalName} is the name
     * the user clicked, which can differ from the staged copy name. Returns
     * true when a candidate matched and launched.
     */
    static boolean tryLaunchExternalDefault(FileOpener opener, Uri uri, File readable, String logicalName) {
        String actionMime = MimeUtil.getMimeTypeForAction(opener.host.hostContext(), readable, logicalName);
        if (actionMime == null) actionMime = "application/octet-stream";
        if (tryLaunchDefaultApp(opener, uri, actionMime)) {
            notifyFileOpened(opener, readable);
            return true;
        }
        try {
            String real = MimeUtil.getRealMimeType(readable);
            if (real != null && !real.equals(actionMime) && tryLaunchDefaultApp(opener, uri, real)) {
                notifyFileOpened(opener, readable);
                return true;
            }
            String reported = MimeUtil.getReportedMimeType(opener.host.hostContext(), readable, logicalName);
            if (reported != null && !reported.equals(actionMime) && (real == null || !reported.equals(real)) && tryLaunchDefaultApp(opener, uri, reported)) {
                notifyFileOpened(opener, readable);
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Content URI through the app's FileProvider, or null when unusable. */
    static Uri fileProviderUri(FileOpener opener, File file) {
        try {
            return FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", file);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Cheap gate before the expensive staged copy: only stage and read the
     * file when a saved external default could actually apply to one of the
     * MIME types this file resolves under (its extension-derived type, its
     * sniffed type, or the unknown-type catch-all).
     */
    public static boolean hasSavedExternalDefault(FileOpener opener, File file, String fileName) {
        UiStorePort.Store prefs = UiPortsPrefs.uiStore()
                .open(opener.host.hostContext().getPackageName() + "_preferences");
        boolean anyDefault = false;
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("openwith_default_")) {
                anyDefault = true;
                break;
            }
        }
        if (!anyDefault) return false;
        if (FileOpener.isCompareDiffName(fileName)) {
            return prefs.contains(defaultAppKey(MimeUtil.MIME_DEX_COMPARE));
        }
        String byName = MimeUtil.getMimeTypeFromExtension(MimeUtil.logicalDisplayName(fileName));
        if (byName != null && prefs.contains(defaultAppKey(byName))) return true;
        if (prefs.contains(defaultAppKey("application/octet-stream"))) return true;
        if (SafFs.isSaf(file) || !file.canRead()) return true;
        String reported = MimeUtil.getReportedMimeType(opener.host.hostContext(), file, MimeUtil.logicalDisplayName(fileName));
        if (reported != null && prefs.contains(defaultAppKey(reported))) return true;
        try {
            String real = MimeUtil.getRealMimeType(file);
            if (real != null && prefs.contains(defaultAppKey(real))) return true;
        } catch (Exception ignored) {
        }
        return false;
    }

    static void showAppsForMime(FileOpener opener, File file, String fileName, boolean useActual) {
        String mime = useActual ? MimeUtil.getRealMimeType(file) : null;
        if (mime == null) mime = MimeUtil.getReportedMimeType(opener.host.hostContext(), file);
        if (mime == null) mime = "application/octet-stream";
        showAppsForMime(opener, file, fileName, mime);
    }

    private static void showAppsForMime(FileOpener opener, File file, String fileName, String chosenMime) {
        Uri uri;
        try {
            uri = FileProvider.getUriForFile(opener.host.hostContext(), opener.host.hostContext().getPackageName() + ".provider", file);
        } catch (Exception e) {
            new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
            return;
        }
        UiStorePort.Store prefs = UiPortsPrefs.uiStore()
                .open(opener.host.hostContext().getPackageName() + "_preferences");
        PackageManager pm = opener.host.hostContext().getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(opener.host.hostContext());
        Context dialogContext = builder.getContext();

        LinearLayout wrapper = new LinearLayout(dialogContext);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        android.widget.ProgressBar loadingBar = new android.widget.ProgressBar(dialogContext);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        loadingBar.setPadding(0, pad, 0, pad);
        wrapper.addView(loadingBar);

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        list.setVisibility(View.GONE);
        wrapper.addView(list);

        var dialog = DialogUtil.showStyled(builder
                .setTitle(opener.host.rss().getString(R.string.open_with) + ": " + fileName + " (" + chosenMime + ")")
                .setView(wrapper)
                .setNegativeButton(android.R.string.cancel, null));
        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int rowPad = (int) (12 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
                row.setPadding(rowPad, rowPad, rowPad, rowPad);
                row.setMinimumHeight((int) (48 * dialogContext.getResources().getDisplayMetrics().density + 0.5f));
                ImageView icon = new ImageView(dialogContext);
                int s = (int) (40 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
                icon.setLayoutParams(new LinearLayout.LayoutParams(s, s));
                LinearLayout texts = new LinearLayout(dialogContext);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tp.leftMargin = rowPad;
                TextView name = new TextView(dialogContext);
                name.setTextSize(15);
                AppFont.applyTo(name);
                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                AppFont.applyTo(sub);
                texts.addView(name);
                texts.addView(sub);
                row.addView(icon);
                row.addView(texts, tp);
                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ResolveInfo info = apps.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                LinearLayout texts = (LinearLayout) row.getChildAt(1);
                ImageView icon = (ImageView) row.getChildAt(0);
                TextView name = (TextView) texts.getChildAt(0);
                TextView sub = (TextView) texts.getChildAt(1);
                String compKey = PackageMetaCache.componentKey(info.activityInfo.packageName, info.activityInfo.name);
                android.graphics.drawable.Drawable cachedIcon = PackageMetaCache.peekIcon(compKey);
                if (cachedIcon != null) {
                    icon.setTag(null);
                    icon.setImageDrawable(cachedIcon);
                } else {
                    icon.setTag(compKey);
                    icon.setImageResource(R.drawable.apk_document_24px);
                    AppExecutors.io().execute(() -> {
                        android.graphics.drawable.Drawable loaded = PackageMetaCache.getOrLoadIcon(pm, info);
                        if (loaded != null) {
                            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> {
                                if (compKey.equals(icon.getTag())) {
                                    icon.setImageDrawable(loaded);
                                }
                            });
                        }
                    });
                }
                String label = PackageMetaCache.getOrLoadLabel(pm, info);
                name.setText(label);
                String currentDef = prefs.getString(defaultAppKey(chosenMime), null);
                boolean isDef = currentDef != null && currentDef.equals(new ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString());
                sub.setText(isDef ? opener.host.hostContext().getString(R.string.default_app, label) : info.activityInfo.packageName);
                row.setContentDescription(label + ". " + sub.getText());
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    try {
                        launchAppForMime(opener, info, uri, chosenMime);
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
                row.setOnLongClickListener(v -> {
                    String flat = new ComponentName(
                            info.activityInfo.packageName, info.activityInfo.name).flattenToString();
                    PopupMenus.show(row,
                            menu -> menu.add(opener.host.hostContext().getString(
                                    isDef ? R.string.clear_default : R.string.set_as_default)),
                            item -> {
                                if (isDef) prefs.edit().remove(defaultAppKey(chosenMime)).apply();
                                // An external default only takes effect when it is not
                                // shadowed by the built-in extension override (which
                                // is checked first on every click), so clear it.
                                else prefs.edit().putString(defaultAppKey(chosenMime), flat)
                                        .remove(FileOpener.builtinDefaultKey(fileName)).apply();
                                notifyDataSetChanged();
                                return true;
                            });
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return apps.size();
            }
        };
        list.setAdapter(adapter);

        AppExecutors.io().execute(() -> {
            List<ResolveInfo> queried = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_VIEW).setDataAndType(uri, chosenMime),
                    PackageManager.MATCH_DEFAULT_ONLY);
            List<ResolveInfo> sorted = queried == null ? new ArrayList<>() : new ArrayList<>(queried);
            for (ResolveInfo info : sorted) {
                PackageMetaCache.getOrLoadLabel(pm, info);
                PackageMetaCache.getOrLoadIcon(pm, info);
            }
            sorted.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                    PackageMetaCache.getOrLoadLabel(pm, a),
                    PackageMetaCache.getOrLoadLabel(pm, b)));
            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> {
                if (!dialog.isShowing()) return;
                loadingBar.setVisibility(View.GONE);
                if (sorted.isEmpty()) {
                    dialog.dismiss();
                    MpFeedback.show(opener.host.hostContext(), opener.host.hostContext().getString(R.string.no_apps_found), null);
                    return;
                }
                list.setVisibility(View.VISIBLE);
                apps.clear();
                apps.addAll(sorted);
                adapter.notifyDataSetChanged();
            });
        });
    }

    /**
     * Fires the consented file.opened event after a user-initiated open has
     * actually dispatched (viewer/editor/activity started). Metadata only:
     * display name plus extension-derived mime; never a path, URI or file
     * content. Placed at the leaf launch points so dialogs, menu builds and
     * failed opens never emit.
     */
    public static void notifyFileOpened(FileOpener opener, File opened) {
        try {
            String name = opened == null ? null : opened.getName();
            if (name == null || name.isEmpty()) return;
            PluginEvents.fileOpened(opener.host.hostContext(), name,
                    MimeUtil.getMimeTypeFromExtension(name));
        } catch (Exception ignored) {
        }
    }

    /** Backup safety first, then smart Web Preview prompt (if eligible), explicit defaults and ordinary dispatch. */
    public static void handleFileClick(FileOpener opener, File file, String fileName) {
        if (file != null && !file.isDirectory() && !ArchiveBrowseUtil.isBrowsable(file)) {
            opener.host.recordOpenedFileHistory(opener.pane1, file);
        }
        try {
            opener.host.clearGreen(opener.pane1);
        } catch (Exception ignored) {}
        if (BackupOpenPolicy.isBackupName(fileName)) {
            handleBackupClick(opener, file, fileName);
            return;
        }
        WebPreviewActionHandler.handleFileOpen(((android.app.Activity) opener.host.hostContext()), file, fileName, () ->
                opener.openWithSavedDefaults(file, fileName, null, null,
                        () -> opener.dispatchFileClick(file, fileName)));
    }

    private static void handleBackupClick(FileOpener opener, File file, String fileName) {
        // Read only a header to recognize a native container; never restore a staged copy.
        AppExecutors.io().execute(() -> {
            boolean nativeBackup = BackupOpenPolicy.isNativeBackup(file, fileName);
            boolean needsReadable = SafFs.isSaf(file)
                    || PrivilegeManager.Staging.needsReadableCopy(opener.host.hostContext(), file);
            opener.host.mainHandler().post(() -> {
                if (needsReadable) {
                    withReadableCopy(opener, file, readable -> completeBackupClick(opener, file, readable, fileName));
                } else {
                    completeBackupClick(opener, file, nativeBackup, fileName);
                }
            });
        });
    }

    private static void completeBackupClick(FileOpener opener, File file, File readable, String name) {
        if (BackupOpenPolicy.isNativeBackup(readable, name)) {
            opener.openArchiveOrDefault(file, name);
        } else {
            completeBackupClick(opener, file, false, name);
        }
    }

    private static void completeBackupClick(FileOpener opener, File file, boolean nativeBackup, String fileName) {
        if (nativeBackup) {
            opener.openArchiveOrDefault(file, fileName);
        } else if (FileOpener.uiPrefs().showRestoreDialog()) {
            EntryDialogs.showBackupRestoreDialog(((io.github.abdu.ui.main.MainActivity) opener.host.hostContext()), opener.dialogUtil, opener.pane1, file);
        } else {
            String originalName = BackupOpenPolicy.originalName(fileName);
            if (originalName == null || originalName.isEmpty()) opener.showOpenWithDialog(file, fileName);
            else handleFileClick(opener, file, originalName);
        }
    }

    public static boolean appReadable(File file) {
        return PrivilegeManager.Staging.canReadDirectly(file);
    }

    public static void withReadableCopy(FileOpener opener, File file, FileOpener.ReadableCallback cb) {
        if (file == null) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        if (SafFs.isSaf(file)) {
            // A provider document is answered by staging a real copy first;
            // every handler below then works on it unchanged.
            opener.feedback(R.string.reading_from_provider);
            AppExecutors.io().execute(() -> {
                try {
                    File staged = PrivilegeManager.Staging.stageForRead(opener.host.hostContext(), file.getAbsolutePath());
                    opener.host.mainHandler().post(() -> {
                        if (!opener.host.uiAlive()) return;
                        try {
                            cb.onReady(staged);
                        } catch (Exception e) {
                            new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                        }
                    });
                } catch (Exception e) {
                    opener.host.mainHandler().post(() -> {
                        if (!opener.host.uiAlive()) return;
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    });
                }
            });
            return;
        }
        try {
            if (file != null) {
                // If path is under /mnt/media_rw/[UUID], check if equivalent /storage/[UUID] exists and is readable directly
                String p = file.getAbsolutePath();
                if (p.startsWith("/mnt/media_rw/")) {
                    String sub = p.substring("/mnt/media_rw/".length());
                    File alt = new File("/storage/" + sub);
                    if (alt.exists() && alt.canRead() && appReadable(alt)) {
                        cb.onReady(alt);
                        return;
                    }
                }
                if (file.exists() && file.canRead() && appReadable(file)
                        && !PrivilegeManager.Staging.needsReadableCopy(opener.host.hostContext(), file)) {
                    cb.onReady(file);
                    return;
                }
            }
        } catch (Exception e) {
            new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
            return;
        }
        if (!PrivilegeManager.Files.fileOpsOn(opener.host.hostContext())) {
            opener.feedback(R.string.cannot_open_permission_denied);
            return;
        }
        // Copying through the privileged backend can take a while for large
        // files, but finishes near-instantly for small ones. Show the notice
        // only when staging is still running after a short delay, and retract
        // it as soon as the copy settles.
        Runnable stagedNotice = () -> {
            if (opener.host.uiAlive()) {
                opener.feedback(R.string.reading_with_elevated_access);
            }
        };
        opener.host.mainHandler().postDelayed(stagedNotice, 600);
        AppExecutors.io().execute(() -> {
            try {
                File staged = PrivilegeManager.Staging.stageForRead(opener.host.hostContext(), file.getAbsolutePath());
                opener.host.mainHandler().removeCallbacks(stagedNotice);
                opener.host.mainHandler().post(() -> {
                    if (!opener.host.uiAlive()) return;
                    try {
                        cb.onReady(staged);
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                opener.host.mainHandler().removeCallbacks(stagedNotice);
                opener.host.mainHandler().post(() -> {
                    if (!opener.host.uiAlive()) return;
                    new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                });
            }
        });
    }
}