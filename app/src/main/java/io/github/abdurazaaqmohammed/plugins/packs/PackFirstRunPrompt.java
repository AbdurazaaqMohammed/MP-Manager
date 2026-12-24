package io.github.abdurazaaqmohammed.plugins.packs;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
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
import io.github.abdurazaaqmohammed.ui.main.FirstRunSetupHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * One-time first-run offer to download optional packages: tool packs, the
 * MuPDF reader pack, the AAPT2 binary, and downloadable language packs.
 * Choosing "Download everything" opens a two-section selector (other packages
 * and languages) with every missing item checked by default so the user can
 * uncheck anything before downloading.
 */
public final class PackFirstRunPrompt {

    private static final String PREFS_NAME = "pack_first_run_prefs";
    private static final String KEY_SHOWN = "download_all_prompt_shown";
    private static final long TOOL_PACK_TIMEOUT_MS = 5L * 60L * 1000L;
    private static final long LANG_PACK_TIMEOUT_MS = 2L * 60L * 1000L;

    private static final AtomicBoolean PROBE_PENDING = new AtomicBoolean(false);
    private static final AtomicBoolean DIALOG_SHOWING = new AtomicBoolean(false);
    private static final AtomicBoolean DOWNLOAD_RUNNING = new AtomicBoolean(false);

    private record SelectionItem(String label, Kind kind, PackDescriptor toolPack, String langPackName) {
        enum Kind { TOOL_PACK, MUPDF, AAPT2, LANGUAGE }
    }

    private PackFirstRunPrompt() {
    }

    public static void maybeShow(Activity activity) {
        if (!isAlive(activity) || DIALOG_SHOWING.get() || DOWNLOAD_RUNNING.get()) return;
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SHOWN, false)) return;
        if (FirstRunSetupHelper.isFlowActive()) {
            if (PROBE_PENDING.compareAndSet(false, true)) {
                WeakReference<Activity> hostRef = new WeakReference<>(activity);
                AppExecutors.mainHandler().postDelayed(() -> {
                    PROBE_PENDING.set(false);
                    maybeShow(hostRef.get());
                }, 800);
            }
            return;
        }
        Context app = activity.getApplicationContext();
        WeakReference<Activity> hostRef = new WeakReference<>(activity);
        AppExecutors.io().execute(() -> {
            List<PackDescriptor> missingTools = missingToolPacks(app);
            boolean needMupdf = !MupdfPack.isInstalled(app);
            boolean needAapt2 = !Aapt2BinaryManager.isDownloaded(app);
            List<String> missingLangs = missingLanguagePacks(app);
            if (missingTools.isEmpty() && !needMupdf && !needAapt2 && missingLangs.isEmpty()) {
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                Activity host = hostRef.get();
                if (isAlive(host)) {
                    showOfferDialog(host, missingTools, needMupdf, needAapt2, missingLangs);
                }
            });
        });
    }

    private static boolean isAlive(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static void markShown(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_SHOWN, true).apply();
    }

    private static List<PackDescriptor> missingToolPacks(Context context) {
        List<PackDescriptor> missing = new ArrayList<>();
        for (PackDescriptor pack : PackCatalog.load(context)) {
            if (pack == null || !pack.supportsDevice() || !pack.hasChecksum()) continue;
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

    private static void showOfferDialog(Activity activity,
                                        List<PackDescriptor> missingTools,
                                        boolean needMupdf,
                                        boolean needAapt2,
                                        List<String> missingLangs) {
        if (!isAlive(activity) || !DIALOG_SHOWING.compareAndSet(false, true)) return;
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SHOWN, false)) {
            DIALOG_SHOWING.set(false);
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 20);
        container.setPadding(pad, UiButtons.dp(dialogContext, 8), pad,
                UiButtons.dp(dialogContext, 4));

        TextView message = new TextView(dialogContext);
        message.setText(R.string.packs_first_run_message);
        AppFont.applyTo(message);
        container.addView(message);

        MaterialButton allButton = UiButtons.create(dialogContext,
                R.string.packs_download_everything, UiButtons.Variant.PRIMARY);
        LinearLayout.LayoutParams allLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        allLp.topMargin = UiButtons.dp(dialogContext, 16);
        allButton.setLayoutParams(allLp);
        container.addView(allButton);

        MaterialButton demandButton = UiButtons.create(dialogContext,
                R.string.packs_download_on_demand, UiButtons.Variant.OUTLINED);
        LinearLayout.LayoutParams demandLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        demandLp.topMargin = UiButtons.dp(dialogContext, 8);
        demandButton.setLayoutParams(demandLp);
        container.addView(demandButton);

        boolean[] movingToSelector = {false};
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.packs_first_run_title)
                .setView(container)
                .setCancelable(false));
        dialog.setOnDismissListener(d -> {
            if (!movingToSelector[0]) {
                DIALOG_SHOWING.set(false);
            }
        });
        applyDialogFonts(dialog);

        allButton.setOnClickListener(v -> {
            movingToSelector[0] = true;
            dialog.dismiss();
            showSelectorDialog(activity, missingTools, needMupdf, needAapt2, missingLangs);
        });
        demandButton.setOnClickListener(v -> {
            markShown(activity);
            dialog.dismiss();
        });
    }

    private static void showSelectorDialog(Activity activity,
                                           List<PackDescriptor> missingTools,
                                           boolean needMupdf,
                                           boolean needAapt2,
                                           List<String> missingLangs) {
        if (!isAlive(activity)) {
            DIALOG_SHOWING.set(false);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        List<SelectionItem> toolItems = new ArrayList<>();
        for (PackDescriptor pack : missingTools) {
            String label = pack.title != null && !pack.title.isEmpty() ? pack.title : pack.id;
            toolItems.add(new SelectionItem(label, SelectionItem.Kind.TOOL_PACK, pack, null));
        }
        if (needMupdf) {
            toolItems.add(new SelectionItem("MuPDF Reader", SelectionItem.Kind.MUPDF, null, null));
        }
        if (needAapt2) {
            toolItems.add(new SelectionItem("AAPT2 Binary", SelectionItem.Kind.AAPT2, null, null));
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
                    markShown(activity);
                    if (chosen.isEmpty()) {
                        MpFeedback.show(activity, activity.getString(R.string.packs_none_selected),
                                activity.findViewById(R.id.bottomBar));
                        return;
                    }
                    downloadSelected(activity, chosen);
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    // Leave KEY_SHOWN unset so the user can decide later.
                }));
        dialog.setOnDismissListener(d -> DIALOG_SHOWING.set(false));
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

    private static void downloadSelected(Activity activity, List<SelectionItem> items) {
        if (!DOWNLOAD_RUNNING.compareAndSet(false, true)) return;
        Context app = activity.getApplicationContext();
        WeakReference<Activity> hostRef = new WeakReference<>(activity);

        ProgressManager pm = new ProgressManager(activity, false);
        pm.showCount(true);
        pm.setShowItemCounterInTitle(true);
        pm.setControllable(true);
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
                    boolean success = false;
                    try {
                        switch (item.kind()) {
                            case TOOL_PACK:
                                success = downloadToolPackBlocking(app, item.toolPack(), control);
                                break;
                            case MUPDF:
                                if (MupdfPack.isInstalled(app)) {
                                    success = true;
                                } else {
                                    MupdfPack.ensureInstalled(app, (done, total) -> {
                                        if (control.isCancelled()) {
                                            throw new RuntimeException(new TransferCancelledException());
                                        }
                                    });
                                    success = true;
                                }
                                break;
                            case AAPT2:
                                if (Aapt2BinaryManager.isDownloaded(app)) {
                                    success = true;
                                } else {
                                    Aapt2BinaryManager.download(app, null, control);
                                    success = true;
                                }
                                break;
                            case LANGUAGE:
                                if (LanguagePacks.isInstalled(app, item.langPackName())) {
                                    success = true;
                                } else {
                                    success = downloadLanguagePackBlocking(app, item.langPackName(), control);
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
                        list.append("• ").append(name);
                    }
                    AlertDialog report = DialogUtil.showHorizontal(BaseDialog.builder(host)
                            .setTitle(R.string.packs_first_run_title)
                            .setMessage(host.getString(R.string.packs_download_finished_failed, ready, list))
                            .setPositiveButton(android.R.string.ok, null));
                    applyDialogFonts(report);
                }
            });
        }, "mp-pack-batch");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean downloadToolPackBlocking(Context app, PackDescriptor pack,
                                                    TransferControl control)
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
                try {
                    manager.remove(downloadId);
                } catch (Exception ignored) {
                }
                throw new TransferCancelledException();
            }
            boolean done = false;
            boolean successful = false;
            Cursor cursor = null;
            try {
                cursor = manager.query(new DownloadManager.Query().setFilterById(downloadId));
                if (cursor != null && cursor.moveToFirst()) {
                    int status = cursor.getInt(cursor.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_STATUS));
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
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                try {
                    manager.remove(downloadId);
                } catch (Exception ignored) {
                }
                throw new TransferCancelledException();
            }
        }
        try {
            manager.remove(downloadId);
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean downloadLanguagePackBlocking(Context app, String packName,
                                                        TransferControl control)
            throws TransferCancelledException {
        control.checkpoint();
        String tag = LanguagePacks.tagForPackName(packName);
        if (tag == null) return false;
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
                if (latch.await(500, TimeUnit.MILLISECONDS)) {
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
