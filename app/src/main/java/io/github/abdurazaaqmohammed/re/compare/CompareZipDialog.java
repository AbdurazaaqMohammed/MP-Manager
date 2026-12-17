package io.github.abdurazaaqmohammed.re.compare;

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

import net.lingala.zip4j.model.FileHeader;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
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
    private static final int SNIFF_BYTES = 4096;

    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "txt", "json", "smali", "properties", "mf", "sf", "pro", "cfg", "conf",
            "ini", "yml", "yaml", "md", "html", "htm", "css", "js", "ts", "java",
            "kt", "c", "cpp", "h", "py", "sh", "gradle", "csv", "tsv", "svg", "version"
    );

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "so", "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "ogg", "mp3",
            "wav", "m4a", "mp4", "ttf", "otf", "woff", "woff2", "bin", "dat", "db",
            "sqlite", "class", "o", "a", "pb", "flat", "prof", "profm", "rsa", "dsa",
            "ec", "der", "p12", "bks", "keystore", "jks", "kotlin_builtins"
    );

    private enum Status {
        MODIFIED(0, "M"),
        ADDED(1, "+"),
        REMOVED(2, "-");

        final int order;
        final String badge;

        Status(int order, String badge) {
            this.order = order;
            this.badge = badge;
        }
    }

    private enum FilterMode {
        ALL, MODIFIED, ADDED, REMOVED
    }

    private record DiffItem(String fileName, Status status, long size1, long size2) {
    }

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
            List<DiffItem> items = new ArrayList<>();
            int modCount = 0;
            int addCount = 0;
            int remCount = 0;
            Exception error = null;

            try {
                // ZipCompat decodes entry names with the per-entry charset heuristic.
                List<FileHeader> headers1 = ZipCompat.listHeaders(zip1);
                pm.setProgress(15, 100);
                Map<String, FileHeader> entries1 = new HashMap<>();
                int total1 = Math.max(1, headers1.size());
                for (int i = 0; i < headers1.size(); i++) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    FileHeader fh = headers1.get(i);
                    if (fh != null && !fh.isDirectory()) {
                        entries1.put(fh.getFileName(), fh);
                    }
                    if ((i & 127) == 127 || i + 1 == headers1.size()) {
                        pm.setScaledProgress(i + 1, total1, 15, 45);
                    }
                }

                List<FileHeader> headers2 = ZipCompat.listHeaders(zip2);
                pm.setProgress(55, 100);
                Map<String, FileHeader> entries2 = new HashMap<>();
                int total2 = Math.max(1, headers2.size());
                for (int i = 0; i < headers2.size(); i++) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    FileHeader fh = headers2.get(i);
                    if (fh != null && !fh.isDirectory()) {
                        entries2.put(fh.getFileName(), fh);
                    }
                    if ((i & 127) == 127 || i + 1 == headers2.size()) {
                        pm.setScaledProgress(i + 1, total2, 55, 75);
                    }
                }

                int totalDiff = Math.max(1, entries1.size());
                int diffIdx = 0;
                for (Map.Entry<String, FileHeader> e : entries1.entrySet()) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    String name = e.getKey();
                    FileHeader ze1 = e.getValue();
                    FileHeader ze2 = entries2.remove(name);
                    if (ze2 == null) {
                        remCount++;
                        items.add(new DiffItem(name, Status.REMOVED, ze1.getUncompressedSize(), -1L));
                    } else if (ze1.getCrc() != ze2.getCrc()
                            || ze1.getUncompressedSize() != ze2.getUncompressedSize()) {
                        modCount++;
                        items.add(new DiffItem(name, Status.MODIFIED,
                                ze1.getUncompressedSize(), ze2.getUncompressedSize()));
                    }
                    diffIdx++;
                    if ((diffIdx & 127) == 127 || diffIdx == totalDiff) {
                        pm.setScaledProgress(diffIdx, totalDiff, 75, 95);
                    }
                }

                for (Map.Entry<String, FileHeader> e : entries2.entrySet()) {
                    addCount++;
                    items.add(new DiffItem(e.getKey(), Status.ADDED,
                            -1L, e.getValue().getUncompressedSize()));
                }

                items.sort(Comparator.comparingInt((DiffItem d) -> d.status.order)
                        .thenComparing(d -> d.fileName.toLowerCase(Locale.ROOT)));
                pm.setProgress(100, 100);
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

            final int fMod = modCount;
            final int fAdd = addCount;
            final int fRem = remCount;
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
                showResultDialog(items, fMod, fAdd, fRem);
            });
        });
        pm.bindFuture(future);
    }

    private void showResultDialog(List<DiffItem> allItems, int modCount, int addCount, int remCount) {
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
        pairView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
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

        List<DiffItem> filtered = new ArrayList<>(allItems);
        DiffAdapter adapter = new DiffAdapter(dlgCtx, filtered, this::handleEntryClick);
        recyclerView.setAdapter(adapter);
        root.addView(recyclerView, listLp);

        final FilterMode[] activeMode = {FilterMode.ALL};
        final String[] activeQuery = {""};

        Runnable refreshFilter = () -> {
            filtered.clear();
            String q = activeQuery[0].toLowerCase(Locale.ROOT);
            for (DiffItem item : allItems) {
                if (activeMode[0] == FilterMode.MODIFIED && item.status != Status.MODIFIED) continue;
                if (activeMode[0] == FilterMode.ADDED && item.status != Status.ADDED) continue;
                if (activeMode[0] == FilterMode.REMOVED && item.status != Status.REMOVED) continue;
                if (!q.isEmpty() && !item.fileName.toLowerCase(Locale.ROOT).contains(q)) continue;
                filtered.add(item);
            }
            adapter.notifyDataSetChanged();
            boolean isEmpty = filtered.isEmpty();
            emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            recyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        };

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            if (checkedId == chipMod.getId()) activeMode[0] = FilterMode.MODIFIED;
            else if (checkedId == chipAdd.getId()) activeMode[0] = FilterMode.ADDED;
            else if (checkedId == chipRem.getId()) activeMode[0] = FilterMode.REMOVED;
            else activeMode[0] = FilterMode.ALL;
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

    private void handleEntryClick(DiffItem item) {
        if (item == null) return;
        if (item.status != Status.MODIFIED) {
            MpFeedback.show(context, context.getString(R.string.zip_entry_only_in_one), null);
            return;
        }
        String name = item.fileName;
        String ext = FilenameUtils.getExtension(name).toLowerCase(Locale.ROOT);

        if ("zip".equals(ext) || "apk".equals(ext) || "jar".equals(ext)) {
            extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareZipDialog(context, tmp1, tmp2,
                            label1 + "/" + name, label2 + "/" + name).show());
        } else if ("arsc".equals(ext)) {
            extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareArscDialog(context, tmp1.getAbsolutePath(), tmp2.getAbsolutePath(),
                            label1 + "/" + name, label2 + "/" + name).show());
        } else if ("dex".equals(ext)) {
            extractAndCompare(name, (tmp1, tmp2) ->
                    new CompareDexOptionsDialog(context,
                            Collections.singletonList(tmp1),
                            Collections.singletonList(tmp2)).show());
        } else if ("xml".equals(ext)) {
            context.startActivity(new Intent(context, CompareAxmlActivity.class)
                    .putExtra("file1", name)
                    .putExtra("file2", name)
                    .putExtra("isZip1", true)
                    .putExtra("isZip2", true)
                    .putExtra("zip1", zip1.getAbsolutePath())
                    .putExtra("zip2", zip2.getAbsolutePath())
                    .putExtra("label1", label1 + "/" + name)
                    .putExtra("label2", label2 + "/" + name));
        } else if (TEXT_EXTENSIONS.contains(ext)) {
            openTextCompareFromZip(name);
        } else if (BINARY_EXTENSIONS.contains(ext)) {
            extractAndCompare(name, (tmp1, tmp2) -> openHexCompare(tmp1, tmp2, name));
        } else {
            // Unknown or extensionless entry: extract both and sniff bytes before routing.
            extractAndCompareWithSniff(name);
        }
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
            File[] pair = null;
            try {
                pair = extractPairToTemp(innerFileName, progress);
                if (progress.isCancelling() || Thread.currentThread().isInterrupted()) {
                    deleteTempPair(pair);
                    return;
                }
                ownedExtractedTemps.add(pair[0]);
                ownedExtractedTemps.add(pair[1]);
                boolean binary = sniffAndOpen && (looksBinary(pair[0]) || looksBinary(pair[1]));
                if (sniffAndOpen && !binary) {
                    // Text compare reads directly from the archive, so remove the sniff temp files.
                    deleteTempPair(pair);
                }
                final File[] finalPair = pair;
                Runnable onUi = () -> {
                    if (progress.isCancelling() || !AppExecutors.isActivityAlive(context)) {
                        AppExecutors.io().execute(() -> deleteTempPair(finalPair));
                        return;
                    }
                    if (sniffAndOpen) {
                        if (binary) openHexCompare(finalPair[0], finalPair[1], innerFileName);
                        else openTextCompareFromZip(innerFileName);
                    } else if (onReady != null) {
                        onReady.accept(finalPair[0], finalPair[1]);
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

    private File[] extractPairToTemp(String innerFileName, ProgressManager pm) throws Exception {
        File cacheRoot = new File(context.getCacheDir(), "cmp_zip_tmp");
        if (!cacheRoot.exists()) cacheRoot.mkdirs();
        String leaf = new File(innerFileName).getName();
        if (leaf.isEmpty()) leaf = "entry";
        long stamp = System.nanoTime();
        File tmp1 = new File(cacheRoot, stamp + "_1_" + leaf);
        File tmp2 = new File(cacheRoot, stamp + "_2_" + leaf);
        try {
            long size1 = findEntrySize(zip1, innerFileName);
            long size2 = findEntrySize(zip2, innerFileName);
            long totalBytes = (size1 > 0 && size2 > 0) ? (size1 + size2) : -1L;
            if (totalBytes > 0) pm.setBytes(0L, totalBytes);
            long[] copied = {0L};
            extractEntryWithProgress(zip1, innerFileName, tmp1, pm, copied, totalBytes);
            if (totalBytes <= 0) pm.setProgress(1, 2);
            extractEntryWithProgress(zip2, innerFileName, tmp2, pm, copied, totalBytes);
            if (totalBytes > 0) pm.setBytes(totalBytes, totalBytes);
            else pm.setProgress(2, 2);
            return new File[]{tmp1, tmp2};
        } catch (Exception e) {
            deleteQuietly(tmp1);
            deleteQuietly(tmp2);
            throw e;
        }
    }

    private static long findEntrySize(File zip, String entryName) {
        try {
            for (FileHeader fh : ZipCompat.listHeaders(zip)) {
                if (fh != null && entryName.equals(fh.getFileName())) {
                    return Math.max(0L, fh.getUncompressedSize());
                }
            }
        } catch (Exception ignored) {
        }
        return -1L;
    }

    private static void extractEntryWithProgress(
            File zip, String entryName, File outFile, ProgressManager pm, long[] copied, long totalBytes)
            throws Exception {
        try (InputStream in = ZipCompat.openEntry(zip, entryName);
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                pm.control().checkpoint();
                out.write(buf, 0, n);
                copied[0] += n;
                if (totalBytes > 0) pm.setBytes(copied[0], totalBytes);
            }
        }
    }

    /** True only for files under this app's cmp_zip_tmp cache directory. */
    private boolean isCmpZipTemp(File f) {
        if (f == null || context == null) return false;
        try {
            String root = new File(context.getCacheDir(), "cmp_zip_tmp").getCanonicalPath();
            return f.getCanonicalPath().startsWith(root + File.separator);
        } catch (Exception e) {
            return false;
        }
    }

    private void deleteOwnedTemp(File f) {
        if (isCmpZipTemp(f)) deleteQuietly(f);
    }

    private void deleteOwnedExtractedTemps() {
        List<File> owned;
        synchronized (ownedExtractedTemps) {
            owned = new ArrayList<>(ownedExtractedTemps);
            ownedExtractedTemps.clear();
        }
        for (File f : owned) deleteOwnedTemp(f);
    }

    private static void deleteTempPair(File[] pair) {
        if (pair == null) return;
        for (File f : pair) deleteQuietly(f);
    }

    private static void deleteQuietly(File f) {
        if (f == null) return;
        try {
            if (f.exists()) f.delete();
        } catch (Exception ignored) {
        }
    }

    private static boolean looksBinary(File file) {
        if (file == null || !file.isFile() || file.length() == 0) return false;
        byte[] buf = new byte[SNIFF_BYTES];
        int n;
        try (InputStream in = new FileInputStream(file)) {
            n = in.read(buf);
        } catch (Exception e) {
            return true;
        }
        if (n <= 0) return false;
        int controlCount = 0;
        for (int i = 0; i < n; i++) {
            int b = buf[i] & 0xFF;
            if (b == 0) return true;
            if (b < 0x20 && b != '\t' && b != '\n' && b != '\r' && b != '\f') {
                controlCount++;
            }
        }
        return (controlCount * 100) / n > 30;
    }

    private static final class DiffAdapter extends RecyclerView.Adapter<DiffAdapter.Holder> {
        interface OnRowClick {
            void onClick(DiffItem item);
        }

        private final Context context;
        private final List<DiffItem> items;
        private final OnRowClick onRowClick;
        private final int colorAdded;
        private final int colorRemoved;
        private final int colorModified;
        private final int colorOnSurface;
        private final int colorOnSurfaceVar;

        DiffAdapter(Context context, List<DiffItem> items, OnRowClick onRowClick) {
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
            DiffItem item = items.get(position);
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

        private String formatDetail(DiffItem item) {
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
