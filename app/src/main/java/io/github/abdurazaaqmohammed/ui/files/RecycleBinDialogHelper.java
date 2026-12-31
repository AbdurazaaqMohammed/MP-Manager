package io.github.abdurazaaqmohammed.ui.files;

import android.content.res.Resources;
import android.os.Handler;
import androidx.activity.ComponentActivity;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.BiConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Recycle bin dialog logic, moved verbatim from MainActivity
 * (app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java:
 * 5687-5769 showRecycleBinDialog/showRecycleBinItemDialog cluster).
 */
public final class RecycleBinDialogHelper {

    private RecycleBinDialogHelper() {
    }

    /**
     * Recycle bin browser: restore / permanently delete binned items.
     * Origin this/MainActivity.this→host; handler, rss, pane folders and the
     * pane-refresh callback arrive as params; label loop routed through
     * buildEntryLabels.
     */
    public static void showRecycleBinDialog(ComponentActivity host, Handler handler, Resources rss,
                                            File pane1Folder, File pane2Folder,
                                            BiConsumer<Boolean, String> refreshPaneAfterChange) {
        AppExecutors.io().execute(() -> {
            RecycleBin.purgeExpired(host);
            List<RecycleBin.Entry> entries =
                    RecycleBin.entries(host);
            handler.post(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (entries.isEmpty()) {
                    DialogUtil.showStyled(BaseDialog.builder(host)
                            .setTitle(R.string.recycle_bin)
                            .setMessage(R.string.recycle_bin_empty)
                            .setPositiveButton(android.R.string.ok, null));
                    return;
                }
                CharSequence[] labels = buildEntryLabels(entries,
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT),
                        host.getString(R.string.deleted_from_x));
                DialogUtil.showStyled(BaseDialog.builder(host)
                        .setTitle(host.getString(R.string.recycle_bin) + " (" + entries.size() + ")")
                        .setItems(labels, (dialog, which) ->
                                showRecycleBinItemDialog(host, rss, pane1Folder, pane2Folder,
                                        refreshPaneAfterChange, entries.get(which)))
                        .setNeutralButton(R.string.empty_recycle_bin, (dialog, which) -> {
                            DialogUtil.showStyled(BaseDialog.builder(host)
                                    .setTitle(R.string.empty_recycle_bin)
                                    .setMessage(R.string.empty_recycle_bin_confirm)
                                    .setPositiveButton(R.string.delete, (d, w) -> {
                                        RecycleBin.emptyBin(host);
                                        MpFeedback.show(host,
                                                host.getString(R.string.recycle_bin_emptied),
                                                host.findViewById(R.id.bottomBar));
                                    })
                                    .setNegativeButton(android.R.string.cancel, null));
                        })
                        .setNegativeButton(android.R.string.cancel, null));
            });
        });
    }

    /**
     * Per-item restore / delete-forever dialog. Origin this/MainActivity.this
     * →host; refreshPaneAfterChange routed through accept(...).
     */
    public static void showRecycleBinItemDialog(ComponentActivity host, Resources rss,
                                                File pane1Folder, File pane2Folder,
                                                BiConsumer<Boolean, String> refreshPaneAfterChange,
                                                RecycleBin.Entry entry) {
        String[] actions = {rss.getString(R.string.restore), rss.getString(R.string.delete_forever)};
        DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(entry.displayName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        AppExecutors.io().execute(() -> {
                            RecycleBin.RestoreResult res = RecycleBin.restoreEntry(host, entry);
                            AppExecutors.runOnUiIfAlive(host, () -> {
                                if (res != null && res.restoredFile != null) {
                                    File restored = res.restoredFile;
                                    MpFeedback.show(host,
                                            rss.getString(R.string.restore_to_x, restored.getAbsolutePath()),
                                            host.findViewById(R.id.bottomBar));
                                    File parent = restored.getParentFile();
                                    if (parent != null
                                            && (parent.equals(pane1Folder) || parent.equals(pane2Folder))) {
                                        refreshPaneAfterChange.accept(parent.equals(pane1Folder), restored.getName());
                                    }
                                } else {
                                    MpFeedback.show(host,
                                            host.getString(R.string.restore_failed),
                                            host.findViewById(R.id.bottomBar));
                                }
                            });
                        });
                    } else {
                        AppExecutors.io().execute(() -> {
                            boolean ok = RecycleBin.deleteEntry(host, entry);
                            if (!ok) AppExecutors.runOnUiIfAlive(host, () ->
                                    MpFeedback.show(host,
                                            host.getString(R.string.delete_forever_failed),
                                            host.findViewById(R.id.bottomBar)));
                        });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Dialog row labels: displayName, optional time line (omitted when
     * deletedAt is 0) and optional origin line (omitted when originPath is
     * null or empty), built verbatim from the origin label loop. The origin
     * rss.getString(R.string.deleted_from_x, originPath) becomes
     * String.format(deletedFromXTemplate, originPath) at the call site.
     */
    public static CharSequence[] buildEntryLabels(List<RecycleBin.Entry> entries, DateFormat df,
                                                  String deletedFromXTemplate) {
        CharSequence[] labels = new CharSequence[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            RecycleBin.Entry e = entries.get(i);
            String when = e.deletedAt > 0 ? df.format(new Date(e.deletedAt)) : "";
            labels[i] = e.displayName() + (when.isEmpty() ? "" : "\n" + when)
                    + (e.originPath == null || e.originPath.isEmpty()
                    ? "" : "\n" + String.format(deletedFromXTemplate, e.originPath));
        }
        return labels;
    }
}
