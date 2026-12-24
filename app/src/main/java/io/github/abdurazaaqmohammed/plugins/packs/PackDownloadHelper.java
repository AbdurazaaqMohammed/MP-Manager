package io.github.abdurazaaqmohammed.plugins.packs;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager;
import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Helpers for downloading and managing optional packs and language packs.
 * The settings page uses this class for manual download actions.
 */
public final class PackDownloadHelper {

    private static final long TOOL_PACK_TIMEOUT_MS = 5L * 60L * 1000L;
    private static final long LANG_PACK_TIMEOUT_MS = 2L * 60L * 1000L;

    private static final AtomicBoolean DOWNLOAD_RUNNING = new AtomicBoolean(false);

    private record SelectionItem(String label, Kind kind, PackDescriptor toolPack, String langPackName) {
        enum Kind { TOOL_PACK, MUPDF, AAPT2, CODEC, LANGUAGE }
    }

    private PackDownloadHelper() {
    }

    public static void showDownloadSelector(Activity activity, Runnable onDone) {
        if (!isAlive(activity)) return;
        Context app = activity.getApplicationContext();
        WeakReference<Activity> hostRef = new WeakReference<>(activity);
        AppExecutors.io().execute(() -> {
            List<PackDescriptor> missingTools = missingToolPacks(app);
            boolean needMupdf = !MupdfPack.isInstalled(app);
            boolean needAapt2 = !Aapt2BinaryManager.isDownloaded(app);
            boolean needCodec = !io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.isInstalled(app);
            List<String> missingLangs = missingLanguagePacks(app);
            AppExecutors.mainHandler().post(() -> {
                Activity host = hostRef.get();
                if (!isAlive(host)) return;
                if (missingTools.isEmpty() && !needMupdf && !needAapt2 && !needCodec && missingLangs.isEmpty()) {
                    MpFeedback.show(host, host.getString(R.string.packs_nothing_missing), host.findViewById(R.id.bottomBar));
                    if (onDone != null) onDone.run();
                    return;
                }
                showSelectorDialog(host, missingTools, needMupdf, needAapt2, needCodec, missingLangs, onDone);
            });
        });
    }

    public static void downloadSingleToolPack(Activity activity, PackDescriptor pack, Runnable onDone) {
        List<SelectionItem> items = new ArrayList<>();
        String label = pack.title != null && !pack.title.isEmpty() ? pack.title : pack.id;
        items.add(new SelectionItem(label, SelectionItem.Kind.TOOL_PACK, pack, null));
        downloadSelected(activity, items, onDone);
    }

    public static void downloadSingleMupdf(Activity activity, Runnable onDone) {
        List<SelectionItem> items = new ArrayList<>();
        items.add(new SelectionItem(activity.getString(R.string.packs_item_mupdf), SelectionItem.Kind.MUPDF, null, null));
        downloadSelected(activity, items, onDone);
    }

    public static void downloadSingleAapt2(Activity activity, Runnable onDone) {
        List<SelectionItem> items = new ArrayList<>();
        items.add(new SelectionItem(activity.getString(R.string.packs_item_aapt2), SelectionItem.Kind.AAPT2, null, null));
        downloadSelected(activity, items, onDone);
    }

    public static void downloadSingleCodec(Activity activity, Runnable onDone) {
        List<SelectionItem> items = new ArrayList<>();
        items.add(new SelectionItem(activity.getString(R.string.packs_item_codec), SelectionItem.Kind.CODEC, null, null));
        downloadSelected(activity, items, onDone);
    }

    public static void downloadSingleLanguage(Activity activity, String packName, Runnable onDone) {
        List<SelectionItem> items = new ArrayList<>();
        items.add(new SelectionItem(languageLabel(packName), SelectionItem.Kind.LANGUAGE, null, packName));
        downloadSelected(activity, items, onDone);
    }

    private static boolean isAlive(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static List<PackDescriptor> missingToolPacks(Context context) {
        List<PackDescriptor> missing = new ArrayList<>();
        java.util.HashSet<String> hidden = new java.util.HashSet<>(
                java.util.Arrays.asList("media", "device", "network", "math", "text", "notes", "random"));
        for (PackDescriptor pack : PackCatalog.load(context)) {
            if (pack == null || !pack.supportsDevice() || !pack.hasChecksum()) continue;
            if (pack.id != null && hidden.contains(pack.id)) continue;
            if (pack.download() == null || pack.download().url().isEmpty()) continue;
            if (PackManager.isInstalled(context, pack.id)) continue;
            if (PackPrompts.isDownloading(pack.id)) continue;
            missing.add(pack);
        }
        return missing;
    }

    private static List<String> missingLanguagePacks(Context context) {
        List<String> missing = new ArrayList<>();
        for (String packName : LanguagePacks.availablePackNames()) {
            if (!LanguagePacks.isInstalled(context, packName)) {
                missing.add(packName);
            }
        }
        return missing;
    }

    private static String languageLabel(String packName) {
        String tag = LanguagePacks.tagForPackName(packName);
        if (tag == null) return packName;
        Locale locale = Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(Locale.getDefault());
        if (name == null || name.isEmpty() || name.equalsIgnoreCase(tag)) {
            name = locale.getDisplayName(Locale.ENGLISH);
        }
        if (name == null || name.isEmpty()) return tag;
        return name + " (" + tag + ")";
    }

    private static void applyDialogFonts(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
    private static void showSelectorDialog(Activity activity,
                                           List<PackDescriptor> missingTools,
                                           boolean needMupdf,
                                           boolean needAapt2,
                                           boolean needCodec,
                                           List<String> missingLangs,
                                           Runnable onDone) {
        if (!isAlive(activity)) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        List<SelectionItem> toolItems = new ArrayList<>();
        for (PackDescriptor pack : missingTools) {
            String label = pack.title != null && !pack.title.isEmpty() ? pack.title : pack.id;
            toolItems.add(new SelectionItem(label, SelectionItem.Kind.TOOL_PACK, pack, null));
        }
        if (needMupdf) {
            toolItems.add(new SelectionItem(dialogContext.getString(R.string.packs_item_mupdf), SelectionItem.Kind.MUPDF, null, null));
        }
        if (needAapt2) {
            toolItems.add(new SelectionItem(dialogContext.getString(R.string.packs_item_aapt2), SelectionItem.Kind.AAPT2, null, null));
        }
        if (needCodec) {
            toolItems.add(new SelectionItem(dialogContext.getString(R.string.packs_item_codec), SelectionItem.Kind.CODEC, null, null));
        }

        List<SelectionItem> langItems = new ArrayList<>();
        for (String packName : missingLangs) {
            langItems.add(new SelectionItem(languageLabel(packName), SelectionItem.Kind.LANGUAGE, null, packName));
        }

        ScrollView scrollView = new ScrollView(dialogContext);
        LinearLayout columns = new LinearLayout(dialogContext);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        int padH = UiButtons.dp(dialogContext, 16);
        int padV = UiButtons.dp(dialogContext, 8);
        columns.setPadding(padH, padV, padH, padV);

        LinearLayout toolsCol = new LinearLayout(dialogContext);
        toolsCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toolsCol.setLayoutParams(colLp);

        LinearLayout langsCol = new LinearLayout(dialogContext);
        langsCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams langColLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        langsCol.setLayoutParams(langColLp);

        TextView toolsHeader = buildSectionHeader(dialogContext, R.string.packs_section_tools);
        toolsCol.addView(toolsHeader);
        TextView langsHeader = buildSectionHeader(dialogContext, R.string.packs_section_languages);
        langsCol.addView(langsHeader);

        List<MaterialCheckBox> allBoxes = new ArrayList<>();
        List<SelectionItem> allItems = new ArrayList<>();

        for (SelectionItem item : toolItems) {
            MaterialCheckBox cb = buildCheckBox(dialogContext, item.label());
            toolsCol.addView(cb);
            allBoxes.add(cb);
            allItems.add(item);
        }
        for (SelectionItem item : langItems) {
            MaterialCheckBox cb = buildCheckBox(dialogContext, item.label());
            langsCol.addView(cb);
            allBoxes.add(cb);
            allItems.add(item);
        }

        if (!toolItems.isEmpty()) {
            columns.addView(toolsCol);
        }
        if (!toolItems.isEmpty() && !langItems.isEmpty()) {
            View divider = new View(dialogContext);
            TypedValue tv = new TypedValue();
            int dividerColor = dialogContext.getTheme().resolveAttribute(
                    com.google.android.material.R.attr.colorOutlineVariant, tv, true)
                    ? tv.data : Color.GRAY;
            divider.setBackgroundColor(dividerColor);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                    Math.max(1, UiButtons.dp(dialogContext, 1)), ViewGroup.LayoutParams.MATCH_PARENT);
            int divMargin = UiButtons.dp(dialogContext, 8);
            divLp.setMargins(divMargin, 0, divMargin, 0);
            divider.setLayoutParams(divLp);
            columns.addView(divider);
        }
        if (!langItems.isEmpty()) {
            columns.addView(langsCol);
        }

        scrollView.addView(columns);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.packs_select_title)
                .setView(scrollView)
                .setPositiveButton(R.string.packs_download_selected, (d, w) -> {
                    List<SelectionItem> chosen = new ArrayList<>();
                    for (int i = 0; i < allBoxes.size(); i++) {
                        if (allBoxes.get(i).isChecked()) {
                            chosen.add(allItems.get(i));
                        }
                    }
                    if (chosen.isEmpty()) {
                        MpFeedback.show(activity, activity.getString(R.string.packs_none_selected),
                                activity.findViewById(R.id.bottomBar));
                        if (onDone != null) onDone.run();
                        return;
                    }
                    downloadSelected(activity, chosen, onDone);
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (onDone != null) onDone.run();
                }));
        applyDialogFonts(dialog);
    }

    private static TextView buildSectionHeader(Context context, int titleRes) {
        TextView header = new TextView(context);
        header.setText(titleRes);
        header.setTypeface(header.getTypeface(), Typeface.BOLD);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        header.setPadding(0, 0, 0, UiButtons.dp(context, 4));
        AppFont.applyTo(header);
        return header;
    }

    private static MaterialCheckBox buildCheckBox(Context context, String label) {
        MaterialCheckBox cb = MpFields.checkBox(context, label, true, null);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        cb.setMinHeight(UiButtons.dp(context, 40));
        AppFont.applyTo(cb);
        return cb;
    }
    private static void downloadSelected(Activity activity, List<SelectionItem> items, Runnable onDone) {
        if (!DOWNLOAD_RUNNING.compareAndSet(false, true)) return;
        Context app = activity.getApplicationContext();
        WeakReference<Activity> hostRef = new WeakReference<>(activity);

        ProgressManager pm = new ProgressManager(activity, false);
        pm.showCount(true);
        pm.setShowItemCounterInTitle(true);
        pm.setControllable(true);
        pm.setConfirmCancel(false);
        pm.setOperation(R.string.packs_downloading_all);
        pm.setProgress(0, items.size());
        pm.show();
        TransferControl control = pm.control();

        Thread worker = new Thread(() -> {
            int ok = 0;
            boolean cancelled = false;
            List<String> failedNames = new ArrayList<>();
            try {
                for (int i = 0; i < items.size(); i++) {
                    if (control.isCancelled()) {
                        cancelled = true;
                        break;
                    }
                    SelectionItem item = items.get(i);
                    pm.setText(item.label());
                    pm.setProgress(i, items.size());
                    pm.setBytes(0, -1);
                    boolean success = false;
                    try {
                        switch (item.kind()) {
                            case TOOL_PACK:
                                success = downloadToolPackBlocking(app, item.toolPack(), control, pm);
                                break;
                            case MUPDF:
                                if (MupdfPack.isInstalled(app)) {
                                    success = true;
                                } else {
                                    MupdfPack.ensureInstalled(app, (done, total) -> {
                                        if (control.isCancelled()) {
                                            throw new RuntimeException(new TransferCancelledException());
                                        }
                                        pm.setBytes(done, total);
                                    });
                                    success = MupdfPack.isInstalled(app);
                                }
                                break;
                            case AAPT2:
                                if (Aapt2BinaryManager.isDownloaded(app)) {
                                    success = true;
                                } else {
                                    Aapt2BinaryManager.download(app, (done, total) -> {
                                        if (control.isCancelled()) {
                                            throw new RuntimeException(new TransferCancelledException());
                                        }
                                        pm.setBytes(done, total);
                                    }, control);
                                    success = Aapt2BinaryManager.isDownloaded(app);
                                }
                                break;
                            case CODEC:
                                if (io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.isInstalled(app)) {
                                    success = true;
                                } else {
                                    io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.ensureLoaded(app, true,
                                            (done, total) -> {
                                                if (control.isCancelled()) {
                                                    Thread.currentThread().interrupt();
                                                }
                                                pm.setBytes(done, total);
                                            });
                                    success = io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.isInstalled(app);
                                }
                                break;
                            case LANGUAGE:
                                if (LanguagePacks.isInstalled(app, item.langPackName())) {
                                    success = true;
                                } else {
                                    success = downloadLanguagePackBlocking(app, item.langPackName(), control, pm);
                                }
                                break;
                        }
                    } catch (Throwable e) {
                        if (TransferCancelledException.isCancellation(e) || control.isCancelled()) {
                            cancelled = true;
                            break;
                        }
                        success = false;
                    }
                    if (success) ok++;
                    else failedNames.add(item.label());
                }
                if (!cancelled) {
                    pm.setProgress(items.size(), items.size());
                }
            } finally {
                DOWNLOAD_RUNNING.set(false);
                pm.onFinished();
                pm.dismiss();
            }

            final int ready = ok;
            final boolean wasCancelled = cancelled;
            AppExecutors.mainHandler().post(() -> {
                Activity host = hostRef.get();
                if (!isAlive(host)) return;
                if (wasCancelled) {
                    MpFeedback.show(host,
                            host.getString(R.string.packs_download_cancelled, ready),
                            host.findViewById(R.id.bottomBar));
                } else if (failedNames.isEmpty()) {
                    MpFeedback.show(host,
                            host.getString(R.string.packs_download_finished, ready, 0),
                            host.findViewById(R.id.bottomBar));
                } else {
                    StringBuilder list = new StringBuilder();
                    for (String name : failedNames) {
                        if (list.length() > 0) list.append('\n');
                        list.append("- ").append(name);
                    }
                    AlertDialog report = DialogUtil.showHorizontal(BaseDialog.builder(host)
                            .setTitle(R.string.packs_settings_title)
                            .setMessage(host.getString(R.string.packs_download_finished_failed, ready, list))
                            .setPositiveButton(android.R.string.ok, null));
                    applyDialogFonts(report);
                }
                if (onDone != null) onDone.run();
            });
        }, "mp-pack-batch");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean downloadToolPackBlocking(Context app, PackDescriptor pack,
                                                    TransferControl control,
                                                    ProgressManager pm)
            throws TransferCancelledException {
        control.checkpoint();
        long downloadId = PackManager.enqueueDownload(app, pack);
        if (downloadId < 0) return false;
        DownloadManager manager =
                (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) return false;
        long deadline = System.currentTimeMillis() + TOOL_PACK_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (control.isCancelled()) {
                try { manager.remove(downloadId); } catch (Exception ignored) {}
                throw new TransferCancelledException();
            }
            boolean done = false;
            boolean successful = false;
            Cursor cursor = null;
            try {
                cursor = manager.query(new DownloadManager.Query().setFilterById(downloadId));
                if (cursor != null && cursor.moveToFirst()) {
                    int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    int soFarIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                    int totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                    long soFar = soFarIdx >= 0 ? cursor.getLong(soFarIdx) : -1L;
                    long total = totalIdx >= 0 ? cursor.getLong(totalIdx) : -1L;
                    if (soFar >= 0) {
                        pm.setBytes(soFar, total > 0 ? total : -1L);
                    }
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        done = true;
                        successful = true;
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        done = true;
                    }
                }
            } catch (Exception e) {
                return false;
            } finally {
                if (cursor != null) cursor.close();
            }
            if (done) {
                if (!successful) return false;
                File downloaded = PackManager.downloadOutput(app, pack.id);
                return PackManager.installDownloadedPack(app, pack, downloaded) == null;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                try { manager.remove(downloadId); } catch (Exception ignored) {}
                throw new TransferCancelledException();
            }
        }
        try { manager.remove(downloadId); } catch (Exception ignored) {}
        return false;
    }

    private static boolean downloadLanguagePackBlocking(Context app, String packName,
                                                        TransferControl control,
                                                        ProgressManager pm)
            throws TransferCancelledException {
        control.checkpoint();
        String tag = LanguagePacks.tagForPackName(packName);
        if (tag == null) return false;
        pm.setBytes(0, -1);
        CountDownLatch latch = new CountDownLatch(1);
        boolean[] success = {false};
        LanguagePacks.downloadPack(app, tag, ok -> {
            success[0] = ok;
            latch.countDown();
        });
        long deadline = System.currentTimeMillis() + LANG_PACK_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (control.isCancelled()) {
                throw new TransferCancelledException();
            }
            try {
                if (latch.await(200, TimeUnit.MILLISECONDS)) {
                    return success[0];
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new TransferCancelledException();
            }
        }
        return false;
    }
}
