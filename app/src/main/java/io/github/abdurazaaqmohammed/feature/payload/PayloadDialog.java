package io.github.abdurazaaqmohammed.feature.payload;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadExtractor;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.boot.BootInspectManager;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 interactive dialog for inspecting and extracting Android OTA payload.bin files.
 */
public final class PayloadDialog {

    private PayloadDialog() {
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    public static void showForPayload(MainActivity context, File payloadFile, boolean pane1) {
        if (payloadFile == null || !payloadFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.loading))
                .setFile(payloadFile.getName())
                .show();
        pm.setText(context.getString(R.string.extracting));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                PayloadParser.PayloadInfo info = PayloadParser.parse(payloadFile);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!pm.isCancelling()) {
                        displayDialog(context, payloadFile, info, pane1);
                    }
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.payload_parse_failed, e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        return dialog;
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void displayDialog(MainActivity context, File payloadFile,
                                      PayloadParser.PayloadInfo info, boolean pane1) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 14);
        root.setPadding(pad, pad, pad, pad);

        // Header summary
        TextView summary = new TextView(dialogContext);
        summary.setText(dialogContext.getString(R.string.payload_partitions_count,
                info.partitions.size(), FileSize.getHumanReadableFileSize(info.getTotalUncompressedSize())));
        summary.setTextSize(13f);
        summary.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK));
        AppFont.applyTo(summary);
        summary.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 8));
        root.addView(summary);

        // Search filter
        TextInputLayout searchLayout = MpFields.outlinedText(dialogContext, null,
                dialogContext.getString(R.string.payload_search_hint), false);
        TextInputEditText searchInput =
                (TextInputEditText) searchLayout.getEditText();
        searchInput.setSingleLine(true);
        root.addView(searchLayout);

        // Partitions list with FastScroller
        List<PayloadEntry> allItems = new ArrayList<>(info.partitions);
        List<PayloadEntry> filtered = new ArrayList<>(allItems);

        FastScrollerRecyclerView recyclerView = new FastScrollerRecyclerView(dialogContext);
        recyclerView.setLayoutManager(new LinearLayoutManager(dialogContext));
        recyclerView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(dialogContext, 380)));

        class PartitionViewHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView title;
            final TextView subtitle;

            PartitionViewHolder(View itemView) {
                super(itemView);
                icon = itemView.findViewById(android.R.id.icon);
                title = itemView.findViewById(android.R.id.text1);
                subtitle = itemView.findViewById(android.R.id.text2);
            }
        }

        RecyclerView.Adapter<PartitionViewHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public PartitionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout itemLayout = new LinearLayout(dialogContext);
                itemLayout.setOrientation(LinearLayout.HORIZONTAL);
                itemLayout.setGravity(Gravity.CENTER_VERTICAL);
                int pVer = UiButtons.dp(dialogContext, 8);
                int pHor = UiButtons.dp(dialogContext, 8);
                itemLayout.setPadding(pHor, pVer, pHor, pVer);
                itemLayout.setBackgroundResource(android.R.drawable.list_selector_background);

                ImageView iconView = new ImageView(dialogContext);
                iconView.setId(android.R.id.icon);
                iconView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                int iconSize = UiButtons.dp(dialogContext, 32);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
                iconLp.rightMargin = UiButtons.dp(dialogContext, 10);
                iconView.setLayoutParams(iconLp);
                iconView.setColorFilter(null);
                iconView.setImageDrawable(FileIconSpec.DISK.drawable(dialogContext));
                itemLayout.addView(iconView);

                LinearLayout textContainer = new LinearLayout(dialogContext);
                textContainer.setOrientation(LinearLayout.VERTICAL);
                textContainer.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView t1 = new TextView(dialogContext);
                t1.setId(android.R.id.text1);
                t1.setTextSize(14f);
                t1.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(t1);
                t1.setTextColor(MaterialColors.getColor(dialogContext,
                        com.google.android.material.R.attr.colorOnSurface, android.graphics.Color.BLACK));
                t1.setEllipsize(TextUtils.TruncateAt.END);
                t1.setMaxLines(1);

                TextView t2 = new TextView(dialogContext);
                t2.setId(android.R.id.text2);
                t2.setTextSize(12f);
                AppFont.applyTo(t2);
                t2.setTextColor(MaterialColors.getColor(dialogContext,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, android.graphics.Color.GRAY));
                t2.setAlpha(0.68f);

                textContainer.addView(t1);
                textContainer.addView(t2);
                itemLayout.addView(textContainer);

                return new PartitionViewHolder(itemLayout);
            }

            @Override
            public void onBindViewHolder(@NonNull PartitionViewHolder holder, int position) {
                PayloadEntry item = filtered.get(position);
                holder.title.setText(item.getFileName());

                String comp = String.join(", ", item.compressionTypes);
                String sub = item.getDisplaySize() + (comp.isEmpty() ? "" : (" • " + comp))
                        + " • " + item.operations.size() + " ops";
                holder.subtitle.setText(sub);

                holder.itemView.setFocusable(true);
                holder.itemView.setContentDescription(holder.title.getText() + ", " + sub);
                holder.itemView.setOnClickListener(v -> showPartitionActionDialog(context, payloadFile, info, item, pane1));
            }

            @Override
            public int getItemCount() {
                return filtered.size();
            }
        };

        recyclerView.setAdapter(adapter);
        root.addView(recyclerView);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                if (q.isEmpty()) {
                    filtered.addAll(allItems);
                } else {
                    for (PayloadEntry item : allItems) {
                        if (item.name.toLowerCase(Locale.ROOT).contains(q)) {
                            filtered.add(item);
                        }
                    }
                }
                adapter.notifyDataSetChanged();
            }
        });

        showDialog(builder
                .setTitle(payloadFile.getName())
                .setIcon(R.drawable.ic_disk_drive_24px)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.payload_extract_all, (d, which) -> {
                    extractAllPartitions(context, payloadFile, info);
                })
                .setNeutralButton("Info", (d, which) -> {
                    showPayloadInfo(context, payloadFile, info);
                }));
    }

    private static void showPartitionActionDialog(MainActivity context, File payloadFile,
                                                  PayloadParser.PayloadInfo info, PayloadEntry entry,
                                                  boolean pane1) {
        List<String> options = new ArrayList<>();
        options.add(context.getString(R.string.payload_extract_partition));
        if (entry.isBootTypeImage()) {
            options.add(context.getString(R.string.payload_open_boot_inspector));
        }
        options.add(context.getString(R.string.payload_copy_hash));

        showDialog(BaseDialog.builder(context)
                .setTitle(entry.getFileName() + " (" + entry.getDisplaySize() + ")")
                .setIcon(R.drawable.ic_disk_drive_24px)
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    int idx = 0;
                    if (which == idx++) {
                        // Extract partition
                        extractSinglePartition(context, payloadFile, info, entry, false, pane1);
                    } else if (entry.isBootTypeImage() && which == idx++) {
                        // Extract and open Boot Inspector
                        extractSinglePartition(context, payloadFile, info, entry, true, pane1);
                    } else {
                        // Copy hash
                        String hash = entry.getSha256Hex();
                        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("SHA-256", hash));
                            feedback(context, R.string.flutter_copied);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static void extractSinglePartition(MainActivity context, File payloadFile,
                                               PayloadParser.PayloadInfo info, PayloadEntry entry,
                                               boolean openInBootInspector, boolean pane1) {
        File outputDir = payloadFile.getParentFile();
        if (outputDir == null) return;

        ProgressManager pm = new ProgressManager(context, false)
                .setControllable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(entry.getFileName())
                .show();
        pm.setText(context.getString(R.string.payload_extracting, entry.getFileName()));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                File extracted = PayloadExtractor.extractPartition(payloadFile, info, entry, outputDir, pm);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(R.string.payload_extract_success, extracted.getName()));
                    context.reloadCurrentFolder();
                    if (openInBootInspector && extracted.exists()) {
                        BootInspectManager.openBootImage(context, extracted, pane1);
                    }
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> feedback(context, R.string.cancelled));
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

    private static void extractAllPartitions(MainActivity context, File payloadFile,
                                             PayloadParser.PayloadInfo info) {
        File parent = payloadFile.getParentFile();
        if (parent == null) return;
        String baseName = payloadFile.getName();
        int dot = baseName.lastIndexOf('.');
        if (dot != -1) baseName = baseName.substring(0, dot);
        File outputDir = new File(parent, baseName + "_extracted");

        ProgressManager pm = new ProgressManager(context, false)
                .setControllable(true)
                .setOperation(context.getString(R.string.extracting))
                .setFile(payloadFile.getName())
                .show();
        pm.setText(context.getString(R.string.extracting_all_partitions));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                outputDir.mkdirs();
                int total = info.partitions.size();
                for (int i = 0; i < total; i++) {
                    pm.control().checkpoint();
                    PayloadEntry entry = info.partitions.get(i);
                    final String name = entry.getFileName();
                    final int idx = i + 1;
                    pm.setItems(idx, total);
                    pm.setFile(name);
                    pm.setText("Extracting [" + idx + "/" + total + "] " + name + "…");
                    PayloadExtractor.extractPartition(payloadFile, info, entry, outputDir, pm);
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(R.string.payload_extract_all_success, total));
                    context.reloadCurrentFolder();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        feedback(context, R.string.cancelled);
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

    private static void showPayloadInfo(MainActivity context, File payloadFile,
                                        PayloadParser.PayloadInfo info) {
        StringBuilder sb = new StringBuilder();
        sb.append("• File: ").append(payloadFile.getName()).append("\n");
        sb.append("• Size: ").append(FileSize.getHumanReadableFileSize(payloadFile.length())).append("\n");
        sb.append("• Total Uncompressed: ").append(FileSize.getHumanReadableFileSize(info.getTotalUncompressedSize())).append("\n");
        sb.append("• OTA Version: ").append(info.version).append(info.version >= 2 ? " (Full A/B OTA)" : " (Legacy)").append("\n");
        sb.append("• Block Size: ").append(info.blockSize).append(" bytes\n");
        sb.append("• Partitions: ").append(info.partitions.size()).append("\n");
        sb.append("• Manifest Size: ").append(FileSize.getHumanReadableFileSize(info.manifestSize));

        showDialog(BaseDialog.builder(context)
                .setTitle(context.getString(R.string.payload_manifest_info))
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null));
    }
}
