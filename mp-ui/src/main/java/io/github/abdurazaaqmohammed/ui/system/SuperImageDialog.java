package io.github.abdurazaaqmohammed.ui.system;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.SuperImageEngine;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/**
 * Dialog for browsing and extracting logical partitions from raw Android
 * {@code super.img} ({@code liblp}) images.
 */
public final class SuperImageDialog {

    private SuperImageDialog() {
    }

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    public static void showForSuperImage(MainActivity context, File superFile) {
        if (superFile == null || !superFile.isFile() || !AppExecutors.isActivityAlive(context)) return;

        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.loading))
                .setFile(superFile.getName())
                .show();
        pm.setText(context.getString(R.string.extracting));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                SuperImageEngine.SuperInfo info = SuperImageEngine.parse(superFile);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!pm.isCancelling()) {
                        displayDialog(context, superFile, info);
                    }
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.super_parse_failed, e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void displayDialog(MainActivity context, File superFile,
                                      SuperImageEngine.SuperInfo info) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LayoutInflater inflater = LayoutInflater.from(dialogContext);
        View root = inflater.inflate(R.layout.dialog_super_image, null, false);

        TextView summary = root.findViewById(R.id.superSummary);
        summary.setText(dialogContext.getString(R.string.super_partitions_count,
                info.partitions.size(),
                FileSize.getHumanReadableFileSize(info.getTotalUncompressedSize()),
                info.majorVersion + "." + info.minorVersion));
        AppFont.applyTo(summary);

        TextInputEditText searchInput = root.findViewById(R.id.superSearchInput);
        if (searchInput != null) AppFont.applyTo(searchInput);

        List<SuperImageEngine.LogicalPartition> allItems = new ArrayList<>(info.partitions);
        List<SuperImageEngine.LogicalPartition> filtered = new ArrayList<>(allItems);

        FastScrollerRecyclerView list = root.findViewById(R.id.superPartitionList);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));

        RecyclerView.Adapter<PartitionHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public PartitionHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View row = inflater.inflate(R.layout.item_super_partition, parent, false);
                return new PartitionHolder(row, dialogContext);
            }

            @Override
            public void onBindViewHolder(@NonNull PartitionHolder holder, int position) {
                SuperImageEngine.LogicalPartition item = filtered.get(position);
                String fileName = item.getFileName();
                String meta = FileSize.getHumanReadableFileSize(item.sizeBytes)
                        + " • " + item.extents.size() + " extents";
                FileNameTextView.setFileName(holder.name, fileName, false);
                holder.meta.setText(meta);
                holder.itemView.setContentDescription(fileName + ", " + meta);
                holder.itemView.setOnClickListener(v ->
                        extractSingle(context, superFile, item));
            }

            @Override
            public int getItemCount() {
                return filtered.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    String q = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                    filtered.clear();
                    for (SuperImageEngine.LogicalPartition item : allItems) {
                        if (q.isEmpty() || item.name.toLowerCase(Locale.ROOT).contains(q)) {
                            filtered.add(item);
                        }
                    }
                    adapter.notifyDataSetChanged();
                }
            });
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(superFile.getName())
                .setIcon(R.drawable.ic_disk_drive_24px)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.payload_extract_all,
                        (d, w) -> extractAll(context, superFile, info)));
        DialogUtil.applyAppFont(dialog);
    }

    private static void extractSingle(MainActivity context, File superFile,
                                      SuperImageEngine.LogicalPartition partition) {
        File outDir = superFile.getParentFile();
        if (outDir == null) return;
        File outFile = new File(outDir, partition.getFileName());

        ProgressManager pm = new ProgressManager(context, false)
                .setControllable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(partition.getFileName())
                .setBytes(0L, partition.sizeBytes)
                .show();
        pm.setText(context.getString(R.string.payload_extracting, partition.getFileName()));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                File extracted = SuperImageEngine.extractPartition(
                        superFile, partition, outFile,
                        (done, total) -> pm.setBytes(done, total),
                        pm.control());
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(R.string.payload_extract_success, extracted.getName()));
                    context.reloadCurrentFolder();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.cancelled)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.payload_extract_failed, e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void extractAll(MainActivity context, File superFile,
                                   SuperImageEngine.SuperInfo info) {
        File parent = superFile.getParentFile();
        if (parent == null) return;
        String base = superFile.getName();
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        File outDir = new File(parent, base + "_extracted");

        ProgressManager pm = new ProgressManager(context, false)
                .setControllable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(superFile.getName())
                .show();
        pm.setText(context.getString(R.string.extracting_all_partitions));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                if (!outDir.exists() && !outDir.mkdirs()) {
                    throw new IllegalStateException("Cannot create output directory: " + outDir);
                }
                int total = info.partitions.size();
                for (int i = 0; i < total; i++) {
                    pm.control().checkpoint();
                    SuperImageEngine.LogicalPartition entry = info.partitions.get(i);
                    pm.setItems(i + 1, total);
                    pm.setFile(entry.getFileName());
                    pm.setBytes(0L, entry.sizeBytes);
                    pm.setText("[" + (i + 1) + "/" + total + "] " + entry.getFileName());
                    SuperImageEngine.extractPartition(
                            superFile, entry, new File(outDir, entry.getFileName()),
                            (done, bytes) -> pm.setBytes(done, bytes),
                            pm.control());
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(R.string.payload_extract_all_success, total));
                    context.reloadCurrentFolder();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context, context.getString(R.string.cancelled));
                        context.reloadCurrentFolder();
                    });
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.payload_extract_error, e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static final class PartitionHolder extends RecyclerView.ViewHolder {
        final FileNameTextView name;
        final TextView meta;

        PartitionHolder(View itemView, Context dialogContext) {
            super(itemView);
            ImageView icon = itemView.findViewById(R.id.superPartIcon);
            name = itemView.findViewById(R.id.superPartName);
            meta = itemView.findViewById(R.id.superPartMeta);
            icon.setImageDrawable(FileIconSpec.DISK.drawable(dialogContext));
            AppFont.applyTo(name);
            AppFont.applyTo(meta);
        }
    }
}
