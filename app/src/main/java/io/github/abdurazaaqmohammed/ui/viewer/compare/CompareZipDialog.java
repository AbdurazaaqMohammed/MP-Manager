package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;
import io.github.abdurazaaqmohammed.domain.compare.rules.ZipEntryTarget;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffItem;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffResult;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipFilterMode;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Interactive archive diff dialog comparing two ZIP/APK/JAR archives.
 *
 * <p>Header enumeration and nested entry extraction both run off the main thread
 * behind {@link ProgressManager}, and tapping a modified entry routes cleanly to
 * the matching specialized comparator (DEX, ARSC, AXML, nested ZIP, Text, or Hex).
 */
public class CompareZipDialog {

    private static final int FALLBACK_DIFF_ADDED = 0xFF2E7D32;
    private static final int FALLBACK_DIFF_REMOVED = 0xFFC62828;
    private static final int FALLBACK_DIFF_MODIFIED = 0xFFB26A00;

    private final Activity context;
    private final File zip1;
    private final File zip2;
    private final String label1;
    private final String label2;
    /** Pair temps this dialog extracted for nested viewers; deleted when this dialog dismisses. */
    private final List<File> ownedExtractedTemps = Collections.synchronizedList(new ArrayList<>());

    public CompareZipDialog(Activity context, File zip1, File zip2) {
        this(context, zip1, zip2, null, null);
    }

    public CompareZipDialog(Activity context, File zip1, File zip2, String label1, String label2) {
        this.context = context;
        this.zip1 = zip1;
        this.zip2 = zip2;
        this.label1 = (label1 != null && !label1.isEmpty()) ? label1 : (zip1 != null ? zip1.getName() : "");
        this.label2 = (label2 != null && !label2.isEmpty()) ? label2 : (zip2 != null ? zip2.getName() : "");
    }

    public void show() {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        ProgressManager pm = new ProgressManager(context, false)
                .setCancellable(true)
                .setOperation(context.getString(R.string.loading))
                .setFile(label1)
                .setProgress(0, 100)
                .show();
        pm.setText(context.getString(R.string.loading));

        Future<?> future = AppExecutors.io().submit(() -> {
            ZipDiffResult result = null;
            Exception error = null;

            try {
                result = ServiceLocator.get().compareZipDiff().compareArchives(
                        zip1, zip2, pm.control(), compareProgress(pm));
            } catch (Exception e) {
                error = e;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }

            if (pm.isCancelling()
                    || Thread.currentThread().isInterrupted()
                    || TransferCancelledException.isCancellation(error)) {
                deleteOwnedTemp(zip1);
                deleteOwnedTemp(zip2);
                return;
            }

            final ZipDiffResult fResult = result;
            final Exception fError = error;
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (pm.isCancelling()) return;
                if (fError != null) {
                    // This instance failed to consume its inputs; if they are
                    // cmp_zip_tmp extracts there is no dialog to clean them up.
                    AppExecutors.io().execute(() -> {
                        deleteOwnedTemp(zip1);
                        deleteOwnedTemp(zip2);
                    });
                    new ErrorUtil(context).showError(
                            context.getString(R.string.error_reading_zip_files) + fError.getMessage());
                    return;
                }
                ZipDiffResult safe = fResult != null ? fResult : new ZipDiffResult(null, 0, 0, 0);
                showResultDialog(safe.items, safe.modifiedCount, safe.addedCount, safe.removedCount);
            });
        });
        pm.bindFuture(future);
    }

    private static CompareProgress compareProgress(ProgressManager pm) {
        return new CompareProgress() {
            @Override
            public void onProgress(int done, int total) {
                pm.setProgress(done, total);
            }

            @Override
            public void onScaledProgress(int done, int total, int startPercent, int endPercent) {
                pm.setScaledProgress(done, total, startPercent, endPercent);
            }

            @Override
            public void onBytes(long doneBytes, long totalBytes) {
                pm.setBytes(doneBytes, totalBytes);
            }
        };
    }

    private void showResultDialog(List<ZipDiffItem> allItems, int modCount, int addCount, int remCount) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dlgCtx = builder.getContext();

        int pad = Extensions.dp2px(dlgCtx, 14);
        LinearLayout root = new LinearLayout(dlgCtx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Extensions.dp2px(dlgCtx, 8), pad, pad);

        TextView pairView = new TextView(dlgCtx);
        pairView.setText(label1 + "  ⟷  " + label2);
        pairView.setTextSize(12.5f);
        pairView.setSingleLine(true);
        pairView.setEllipsize(TextUtils.TruncateAt.START);
        pairView.setTextColor(MaterialColors.getColor(
                dlgCtx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888));
        AppFont.applyTo(pairView);
        root.addView(pairView);

        TextView summaryView = new TextView(dlgCtx);
        summaryView.setText(context.getString(R.string.zip_diff_summary, modCount, addCount, remCount));
        summaryView.setTextSize(13f);
        summaryView.setTypeface(null, Typeface.BOLD);
        summaryView.setPadding(0, Extensions.dp2px(dlgCtx, 4), 0, Extensions.dp2px(dlgCtx, 8));
        AppFont.applyTo(summaryView);
        root.addView(summaryView);

        HorizontalScrollView chipScroll = new HorizontalScrollView(dlgCtx);
        chipScroll.setHorizontalScrollBarEnabled(false);
        ChipGroup chipGroup = new ChipGroup(dlgCtx);
        chipGroup.setSingleSelection(true);
        chipGroup.setSelectionRequired(true);

        Chip chipAll = makeFilterChip(dlgCtx, context.getString(R.string.zip_diff_chip_all, allItems.size()), true);
        Chip chipMod = makeFilterChip(dlgCtx, context.getString(R.string.zip_diff_chip_modified, modCount), false);
        Chip chipAdd = makeFilterChip(dlgCtx, context.getString(R.string.zip_diff_chip_added, addCount), false);
        Chip chipRem = makeFilterChip(dlgCtx, context.getString(R.string.zip_diff_chip_removed, remCount), false);
        chipGroup.addView(chipAll);
        chipGroup.addView(chipMod);
        chipGroup.addView(chipAdd);
        chipGroup.addView(chipRem);
        chipScroll.addView(chipGroup);
        root.addView(chipScroll);

        TextInputLayout searchField = MpFields.outlinedText(
                dlgCtx, context.getString(R.string.search), null, false);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = Extensions.dp2px(dlgCtx, 6);
        searchLp.bottomMargin = Extensions.dp2px(dlgCtx, 6);
        root.addView(searchField, searchLp);

        TextView emptyView = new TextView(dlgCtx);
        emptyView.setText(R.string.no_differences_found);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(0, Extensions.dp2px(dlgCtx, 24), 0, Extensions.dp2px(dlgCtx, 24));
        emptyView.setTextColor(MaterialColors.getColor(
                dlgCtx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888));
        AppFont.applyTo(emptyView);
        root.addView(emptyView);

        final int maxListHeight = Math.max(
                Extensions.dp2px(dlgCtx, 180),
                (int) (context.getResources().getDisplayMetrics().heightPixels * 0.45f));
        RecyclerView recyclerView = new RecyclerView(dlgCtx) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                if (MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY) {
                    super.onMeasure(widthSpec, heightSpec);
                    return;
                }
                int maxH = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                        ? maxListHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxListHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        recyclerView.setLayoutManager(new LinearLayoutManager(dlgCtx));
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        List<ZipDiffItem> filtered = new ArrayList<>(allItems);
        DiffAdapter adapter = new DiffAdapter(dlgCtx, filtered, this::handleEntryClick);
        recyclerView.setAdapter(adapter);
        root.addView(recyclerView, listLp);

        final ZipFilterMode[] activeMode = {ZipFilterMode.ALL};
        final String[] activeQuery = {""};

        Runnable refreshFilter = () -> {
            filtered.clear();
            filtered.addAll(ServiceLocator.get().compareRules()
                    .filterZipItems(allItems, activeMode[0], activeQuery[0]));
            adapter.notifyDataSetChanged();
            boolean isEmpty = filtered.isEmpty();
            emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            recyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        };

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            if (checkedId == chipMod.getId()) activeMode[0] = ZipFilterMode.MODIFIED;
            else if (checkedId == chipAdd.getId()) activeMode[0] = ZipFilterMode.ADDED;
            else if (checkedId == chipRem.getId()) activeMode[0] = ZipFilterMode.REMOVED;
            else activeMode[0] = ZipFilterMode.ALL;
            refreshFilter.run();
        });

        EditText searchInput = searchField.getEditText();
        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    activeQuery[0] = s == null ? "" : s.toString().trim();
                    refreshFilter.run();
                }
            });
        }

        if (allItems.isEmpty()) {
            chipScroll.setVisibility(View.GONE);
            searchField.setVisibility(View.GONE);
        }
        refreshFilter.run();

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.zip_differences)
                .setView(KeyboardUtil.boundedScroll(dlgCtx, root, 1f))
                .setPositiveButton(android.R.string.ok, null));
        KeyboardUtil.resizeForIme(dialog);
        // Ownership cleanup: this dialog outlives the nested viewers it
        // launched (they stack on top of it), so deleting the extracted
        // pairs here is safe. Inputs are only deleted when they are this
        // app's own cmp_zip_tmp extracts, never user files.
        dialog.setOnDismissListener(d -> AppExecutors.io().execute(() -> {
            deleteOwnedExtractedTemps();
            deleteOwnedTemp(zip1);
            deleteOwnedTemp(zip2);
        }));
    }

    private static Chip makeFilterChip(Context ctx, String text, boolean checked) {
        Chip chip = new Chip(ctx);
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        // >=48dp touch target; no other chip styling changes.
        int min48 = Extensions.dp2px(ctx, 48);
        chip.setMinimumHeight(min48);
        chip.setChipMinHeight(min48);
        AppFont.applyTo(chip);
        return chip;
    }

    private void handleEntryClick(ZipDiffItem item) {
        if (item == null) return;
        if (item.status != ZipDiffItem.Status.MODIFIED) {
            MpFeedback.show(context, context.getString(R.string.zip_entry_only_in_one), null);
            return;
        }
        String name = item.fileName;
        ZipEntryTarget target = ServiceLocator.get().compareRules().routeForZipEntry(name);
        if (target == null) {
            extractAndCompareWithSniff(name);
            return;
        }
        switch (target) {
            case NESTED_ARCHIVE -> extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareZipDialog(context, tmp1, tmp2,
                            label1 + "/" + name, label2 + "/" + name).show());
            case ARSC -> extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareArscDialog(context, tmp1.getAbsolutePath(), tmp2.getAbsolutePath(),
                            label1 + "/" + name, label2 + "/" + name).show());
            case DEX -> extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareDexOptionsDialog(context,
                            Collections.singletonList(tmp1),
                            Collections.singletonList(tmp2)).show());
            case AXML -> openAxmlCompareFromZip(name);
            case TEXT -> openTextCompareFromZip(name);
            case BINARY_HEX -> extractAndCompare(name, (tmp1, tmp2) ->
                    openHexCompare(tmp1, tmp2, name));
            case SNIFF -> extractAndCompareWithSniff(name);
        }
    }

    private void openAxmlCompareFromZip(String entryName) {
        context.startActivity(new Intent(context, CompareAxmlActivity.class)
                .putExtra("file1", entryName)
                .putExtra("file2", entryName)
                .putExtra("isZip1", true)
                .putExtra("isZip2", true)
                .putExtra("zip1", zip1.getAbsolutePath())
                .putExtra("zip2", zip2.getAbsolutePath())
                .putExtra("label1", label1 + "/" + entryName)
                .putExtra("label2", label2 + "/" + entryName));
    }

    private void openTextCompareFromZip(String entryName) {
        context.startActivity(new Intent(context, CompareTextActivity.class)
                .putExtra("file1", entryName)
                .putExtra("file2", entryName)
                .putExtra("isZip1", true)
                .putExtra("isZip2", true)
                .putExtra("zip1", zip1.getAbsolutePath())
                .putExtra("zip2", zip2.getAbsolutePath())
                .putExtra("label1", label1 + "/" + entryName)
                .putExtra("label2", label2 + "/" + entryName));
    }

    private void openHexCompare(File tmp1, File tmp2, String entryName) {
        context.startActivity(new Intent(context, CompareHexActivity.class)
                .putExtra("file1", tmp1.getAbsolutePath())
                .putExtra("file2", tmp2.getAbsolutePath())
                .putExtra("name1", label1 + "/" + entryName)
                .putExtra("name2", label2 + "/" + entryName));
    }

    private interface PairConsumer {
        void accept(File tmp1, File tmp2);
    }

    private void extractAndCompare(String innerFileName, PairConsumer onReady) {
        extractAndRun(innerFileName, false, onReady);
    }

    private void extractAndCompareWithSniff(String innerFileName) {
        extractAndRun(innerFileName, true, null);
    }

    private void extractAndRun(String innerFileName, boolean sniffAndOpen, PairConsumer onReady) {
        final ProgressManager progress = new ProgressManager(context, false)
                .setCancellable(true)
                .setOperation(context.getString(R.string.loading))
                .setFile(innerFileName)
                .setProgress(0, 2)
                .show();
        progress.setText(context.getString(R.string.loading));
        Future<?> future = AppExecutors.io().submit(() -> {
            FilePair pair = null;
            try {
                pair = extractPairToTemp(innerFileName, progress);
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) {
                    deleteTempPair(pair);
                    return;
                }
                ownedExtractedTemps.add(pair.leftFile);
                ownedExtractedTemps.add(pair.rightFile);
                boolean binary = sniffAndOpen
                        && ServiceLocator.get().compareZipDiff().pairLooksBinary(pair);
                if (sniffAndOpen && !binary) {
                    // Text compare reads directly from the archive, so remove the sniff temp files.
                    deleteTempPair(pair);
                }
                final FilePair finalPair = pair;
                Runnable onUi = () -> {
                    if (progress.isCancelling() || !AppExecutors.isActivityAlive(context)) {
                        AppExecutors.io().execute(() -> deleteTempPair(finalPair));
                        return;
                    }
                    if (sniffAndOpen) {
                        if (binary) openHexCompare(finalPair.leftFile, finalPair.rightFile, innerFileName);
                        else openTextCompareFromZip(innerFileName);
                    } else if (onReady != null) {
                        onReady.accept(finalPair.leftFile, finalPair.rightFile);
                    }
                };
                if (!AppExecutors.isActivityAlive(context) || !AppExecutors.mainHandler().post(onUi)) {
                    deleteTempPair(pair);
                }
            } catch (Exception e) {
                if (pair != null) deleteTempPair(pair);
                if (TransferCancelledException.isCancellation(e)
                        || progress.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () ->
                        new ErrorUtil(context).showError(
                                context.getString(R.string.zip_extract_inner_error, e.getMessage())));
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }

    private FilePair extractPairToTemp(String innerFileName, ProgressManager pm) throws Exception {
        return ServiceLocator.get().compareZipDiff().extractPairToTemp(
                context.getCacheDir(), zip1, zip2, innerFileName,
                pm.control(), compareProgress(pm));
    }

    private void deleteOwnedTemp(File f) {
        if (context == null) return;
        ServiceLocator.get().compareZipDiff().deleteOwnedTemp(context.getCacheDir(), f);
    }

    private void deleteOwnedExtractedTemps() {
        List<File> owned;
        synchronized (ownedExtractedTemps) {
            owned = new ArrayList<>(ownedExtractedTemps);
            ownedExtractedTemps.clear();
        }
        for (File f : owned) deleteOwnedTemp(f);
    }

    private static void deleteTempPair(FilePair pair) {
        if (pair == null) return;
        ZipComparePort port = ServiceLocator.get().compareZipDiff();
        port.deleteQuietly(pair.leftFile);
        port.deleteQuietly(pair.rightFile);
    }

    private static final class DiffAdapter extends RecyclerView.Adapter<DiffAdapter.Holder> {
        interface OnRowClick {
            void onClick(ZipDiffItem item);
        }

        private final Context context;
        private final List<ZipDiffItem> items;
        private final OnRowClick onRowClick;
        private final int colorAdded;
        private final int colorRemoved;
        private final int colorModified;
        private final int colorOnSurface;
        private final int colorOnSurfaceVar;

        DiffAdapter(Context context, List<ZipDiffItem> items, OnRowClick onRowClick) {
            this.context = context;
            this.items = items;
            this.onRowClick = onRowClick;
            this.colorAdded = MaterialColors.getColor(context, R.attr.diffAdded, FALLBACK_DIFF_ADDED);
            this.colorRemoved = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorError, FALLBACK_DIFF_REMOVED);
            this.colorModified = MaterialColors.getColor(context, R.attr.diffModified, FALLBACK_DIFF_MODIFIED);
            this.colorOnSurface = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSurface, 0xFF222222);
            this.colorOnSurfaceVar = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF777777);
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int hPad = Extensions.dp2px(context, 8);
            int vPad = Extensions.dp2px(context, 10);

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(hPad, vPad, hPad, vPad);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            android.util.TypedValue outValue = new android.util.TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
                row.setBackgroundResource(outValue.resourceId);
            }

            TextView badge = new TextView(context);
            int badgeSize = Extensions.dp2px(context, 24);
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
            badgeLp.setMarginEnd(Extensions.dp2px(context, 10));
            badge.setGravity(Gravity.CENTER);
            badge.setTextSize(12f);
            badge.setTypeface(null, Typeface.BOLD);
            AppFont.applyTo(badge);
            row.addView(badge, badgeLp);

            LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);

            TextView nameView = new TextView(context);
            nameView.setTextSize(13.5f);
            nameView.setTextColor(colorOnSurface);
            AppFont.applyTo(nameView);
            col.addView(nameView);

            TextView detailView = new TextView(context);
            detailView.setTextSize(11.5f);
            detailView.setTextColor(colorOnSurfaceVar);
            AppFont.applyTo(detailView);
            col.addView(detailView);

            row.addView(col, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return new Holder(row, badge, nameView, detailView);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ZipDiffItem item = items.get(position);
            int tint = switch (item.status) {
                case ADDED -> colorAdded;
                case REMOVED -> colorRemoved;
                case MODIFIED -> colorModified;
            };

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(ColorUtils.setAlphaComponent(tint, 0x26));
            holder.badge.setBackground(bg);
            holder.badge.setText(item.status.badge);
            holder.badge.setTextColor(tint);

            holder.name.setText(item.fileName);
            holder.detail.setText(formatDetail(item));
            holder.itemView.setOnClickListener(v -> onRowClick.onClick(item));
        }

        private String formatDetail(ZipDiffItem item) {
            return switch (item.status) {
                case ADDED -> context.getString(R.string.added) + " • "
                        + Formatter.formatShortFileSize(context, Math.max(0L, item.size2));
                case REMOVED -> context.getString(R.string.removed) + " • "
                        + Formatter.formatShortFileSize(context, Math.max(0L, item.size1));
                case MODIFIED -> {
                    long s1 = Math.max(0L, item.size1);
                    long s2 = Math.max(0L, item.size2);
                    long delta = s2 - s1;
                    String deltaStr = delta == 0 ? "0 B"
                            : (delta > 0 ? "+" : "-") + Formatter.formatShortFileSize(context, Math.abs(delta));
                    yield context.getString(R.string.modified) + " • "
                            + Formatter.formatShortFileSize(context, s1) + " → "
                            + Formatter.formatShortFileSize(context, s2)
                            + " (" + deltaStr + ")";
                }
            };
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView badge;
            final TextView name;
            final TextView detail;

            Holder(View root, TextView badge, TextView name, TextView detail) {
                super(root);
                this.badge = badge;
                this.name = name;
                this.detail = detail;
            }
        }
    }
}
