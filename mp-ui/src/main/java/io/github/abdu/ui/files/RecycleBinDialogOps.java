package io.github.abdu.ui.files;

// Extracted from RecycleBinActivity: item action dialog, selection helpers, async restore and delete work.

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.recyclebin.RecycleBinDeleteProgress;
import io.github.abdu.domain.recyclebin.RecycleBinItem;
import io.github.abdu.domain.recyclebin.RecycleBinRepositoryPort;
import io.github.abdu.domain.recyclebin.RecycleBinRestoreResult;
import io.github.abdu.domain.recyclebin.RecycleBinSizeStats;
import io.github.abdu.ui.files.RecycleBinEntryAdapter;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.Haptics;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;

final class RecycleBinDialogOps {

    private RecycleBinDialogOps() {
    }

    public static void toggleSelectAll(View button, List<RecycleBin.Entry> filteredEntries, Set<String> selectedPaths, RecycleBinEntryAdapter adapter, Runnable updateChrome) {
        if (filteredEntries.isEmpty()) return;
        Haptics.perform(button, Haptics.Event.SELECTION);
        if (!selectedPaths.isEmpty()) {
            selectedPaths.clear();
        } else {
            for (RecycleBin.Entry entry : filteredEntries) {
                selectedPaths.add(RecycleBinEntryAdapter.entryKey(entry));
            }
        }
        adapter.notifyDataSetChanged();
        updateChrome.run();
    }

    public static void invertSelection(List<RecycleBin.Entry> filteredEntries, Set<String> selectedPaths,
            RecycleBinEntryAdapter adapter) {
        for (RecycleBin.Entry entry : filteredEntries) {
            String key = RecycleBinEntryAdapter.entryKey(entry);
            if (!selectedPaths.add(key)) {
                selectedPaths.remove(key);
            }
        }
        adapter.notifyDataSetChanged();
    }

    public static List<RecycleBin.Entry> selectedEntries(List<RecycleBin.Entry> allEntries,
            Set<String> selectedPaths) {
        List<RecycleBin.Entry> out = new ArrayList<>();
        for (RecycleBin.Entry entry : allEntries) {
            if (selectedPaths.contains(RecycleBinEntryAdapter.entryKey(entry))) {
                out.add(entry);
            }
        }
        return out;
    }

    public static void showItemActionsDialog(
            Activity host,
            RecycleBin.Entry entry,
            SimpleDateFormat dateFormat,
            Runnable onRestored,
            Runnable onDeleted,
            Consumer<String> onJump) {
        RecycleBinItem item = entry;
        String modStr = dateFormat.format(new Date(item.lastModified()));
        String delStr = dateFormat.format(new Date(item.deletedAt()));
        String reasonStr = "overwrite".equals(item.reason())
                ? host.getString(R.string.recycle_bin_reason_overwrite)
                : host.getString(R.string.recycle_bin_reason_delete);

        StringBuilder details = new StringBuilder();
        if (item.originPath() != null && !item.originPath().isEmpty()) {
            details.append(host.getString(R.string.deleted_from_x, item.originPath())).append("\n");
        }
        details.append(host.getString(R.string.status_label)).append(": ").append(reasonStr).append("\n");
        details.append(host.getString(R.string.show_last_updated)).append(": ").append(modStr).append("\n");
        details.append(host.getString(R.string.sort_by_deletion_time)).append(": ").append(delStr);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        int gutter = UiButtons.dp(dialogContext, 20);
        content.setPaddingRelative(gutter, UiButtons.dp(dialogContext, 8), gutter, 0);

        TextView detailText = new TextView(dialogContext);
        detailText.setText(details.toString());
        TextViewCompat.setTextAppearance(detailText, R.style.TextAppearance_MPManager_BodyMedium);
        detailText.setTextColor(MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(detailText);
        content.addView(detailText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog[] holder = new AlertDialog[1];
        boolean canRestore = item.originPath() != null && !item.originPath().isEmpty();
        if (canRestore) {
            MaterialButton jumpBtn = UiButtons.create(
                    dialogContext, host.getString(R.string.action_jump), 0, UiButtons.Variant.TONAL);
            LinearLayout.LayoutParams jumpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            jumpLp.topMargin = UiButtons.dp(dialogContext, 12);
            jumpBtn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onJump != null) onJump.accept(entry.file.getName());
            });
            content.addView(jumpBtn, jumpLp);
        }

        builder.setTitle(item.displayName())
                .setView(content)
                .setNeutralButton(R.string.delete, (d, w) -> {
                    d.dismiss();
                    deleteEntriesAsync(host, Collections.singletonList(entry), () -> {
                        MpFeedback.show(host, host.getString(R.string.item_deleted), null);
                        if (onDeleted != null) onDeleted.run();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null);

        if (canRestore) {
            builder.setPositiveButton(R.string.restore, (d, w) -> {
                d.dismiss();
                restoreSingleAsync(host, item, onRestored);
            });
        } else {
            builder.setPositiveButton(R.string.action_jump, (d, w) -> {
                d.dismiss();
                if (onJump != null) onJump.accept(entry.file.getName());
            });
        }

        holder[0] = DialogUtil.showStyled(builder);
    }

    private static void restoreSingleAsync(Activity host, RecycleBinItem item, Runnable onRestored) {
        AppExecutors.io().execute(() -> {
            RecycleBinRepositoryPort repository = UiPortsFiles.recycleBinRepository();
            RecycleBinRestoreResult result = repository.restore(item);
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (result != null) {
                    String dest = result.restoredFile() != null
                            ? result.restoredFile().getAbsolutePath() : item.originPath();
                    MpFeedback.show(host, host.getString(R.string.restore_to_x, dest), null);
                    if (onRestored != null) onRestored.run();
                } else {
                    MpFeedback.show(host, host.getString(R.string.restore_failed), null);
                }
            });
        });
    }

    public static void deleteEntriesAsync(Activity host, List<RecycleBin.Entry> targets, Runnable onDone) {
        if (targets == null || targets.isEmpty()) return;
        ProgressManager pm = new ProgressManager(host, false);
        pm.setText(host.getString(R.string.deleting));
        pm.setOperation(R.string.op_deleting);
        pm.setControllable(true);
        pm.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                RecycleBinRepositoryPort repository = UiPortsFiles.recycleBinRepository();
                List<RecycleBinItem> items = toItems(targets);
                RecycleBinSizeStats stats = repository.measureStats(items, pm.control());
                final int knownTotal = stats != null ? stats.knownTotalCount() : 0;
                if (knownTotal > 0) {
                    pm.setProgress(0, knownTotal);
                }
                final boolean entryProgress = repository.supportsEntryProgress();
                RecycleBinDeleteProgress progress = new RecycleBinDeleteProgress() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone, String currentItem) {
                        if (currentItem != null && !currentItem.isEmpty()) {
                            pm.setFile(currentItem);
                            pm.setPaths(currentItem, null);
                        }
                        if (entryProgress && knownTotal > 0) {
                            pm.setProgress(Math.min(filesDone, knownTotal), knownTotal);
                        }
                    }
                };
                pm.control().checkpoint();
                repository.deleteAll(items, progress, pm.control());
                if (knownTotal > 0) pm.setProgress(knownTotal, knownTotal);
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (onDone != null) onDone.run();
                });
            }
        });
        pm.bindFuture(future);
    }

    public static List<RecycleBin.Entry> toEntries(List<RecycleBinItem> items) {
        List<RecycleBin.Entry> out = new ArrayList<>();
        if (items == null) return out;
        for (RecycleBinItem item : items) {
            if (item == null) continue;
            File file = item.file();
            if (file == null && item.path() != null && !item.path().isEmpty()) {
                file = new File(item.path());
            }
            if (file != null) {
                out.add(new RecycleBin.Entry(file, item.originPath(), item.deletedAt(),
                        item.reason(), item.lastModified()));
            }
        }
        return out;
    }

    public static List<RecycleBinItem> toItems(List<RecycleBin.Entry> entries) {
        List<RecycleBinItem> out = new ArrayList<>();
        if (entries == null) return out;
        for (RecycleBin.Entry entry : entries) {
            if (entry != null) out.add(entry);
        }
        return out;
    }
}