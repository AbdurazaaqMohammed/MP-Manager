package io.github.abdurazaaqmohammed.feature.apk.flutter;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import modder.hub.dexeditor.views.FastScrollerRecyclerView;

import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.Future;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import android.app.Activity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import net.lingala.zip4j.model.FileHeader;

/**
 * Interactive UI dialog for inspecting, modding, bypassing SSL pinning,
 * and extracting strings/assets from Flutter apps and libraries.
 */
public final class FlutterToolsDialog {

    private FlutterToolsDialog() {
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        KeyboardUtil.resizeForIme(dialog);
        applyDialogChrome(dialog);
        return dialog;
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public static void showForApk(Activity context, File apkFile, String fileName) {
        if (apkFile == null || !apkFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true)
                .setOperation(R.string.loading)
                .setText("Analyzing Flutter app…")
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FlutterInfo info = FlutterInfo.parseFromApk(apkFile);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    displayApkDialog(context, apkFile, fileName, info);
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public static void showForLibrary(Activity context, File libFile, String fileName) {
        if (libFile == null || !libFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true)
                .setOperation(R.string.loading)
                .setText("Analyzing library…")
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                FlutterInfo info = FlutterInfo.parseFromLibrary(libFile);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    displayLibraryDialog(context, libFile, fileName, info);
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void displayApkDialog(Activity context, File apkFile, String fileName, FlutterInfo info) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        root.setPadding(pad, pad, pad, pad);

        // Header info
        TextView title = new TextView(dialogContext);
        title.setText(fileName + " (" + FileSize.getHumanReadableFileSize(apkFile.length()) + ")");
        title.setTextSize(15f);
        title.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(title);
        title.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        root.addView(title);

        TextView details = new TextView(dialogContext);
        AppFont.applyTo(details);
        details.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        StringBuilder sb = new StringBuilder();
        if (!info.abis.isEmpty()) {
            sb.append("Architectures: ").append(String.join(", ", info.abis)).append("\n");
        }
        sb.append(context.getString(R.string.flutter_engine_version, truncate(info.engineCommit, 16))).append("\n");
        sb.append(context.getString(R.string.flutter_dart_version, truncate(info.dartSnapshotHash, 16))).append("\n");
        if (info.assetsCount > 0) {
            sb.append("Flutter assets: ").append(info.assetsCount).append(" files");
        }
        details.setText(sb.toString().trim());
        details.setPadding(0, UiButtons.dp(dialogContext, 8), 0, UiButtons.dp(dialogContext, 16));
        root.addView(details);

        // Actions
        String[] actions = {
                context.getString(R.string.flutter_ssl_unpin),
                context.getString(R.string.flutter_extract_strings),
                context.getString(R.string.flutter_extract_assets),
                context.getString(R.string.flutter_snapshot_info)
        };

        AlertDialog[] dialogHolder = new AlertDialog[1];

        ListView actionList = new ListView(dialogContext);
        actionList.setAdapter(new ArrayAdapter<>(dialogContext, android.R.layout.simple_list_item_1, actions));
        actionList.setOnItemClickListener((parent, view, position, id) -> {
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            switch (position) {
                case 0: // SSL Unpinning
                    performSslBypassApk(context, apkFile);
                    break;
                case 1: // Extract strings
                    showStringsDialog(context, apkFile, true);
                    break;
                case 2: // Extract assets
                    extractAssets(context, apkFile);
                    break;
                case 3: // Snapshot info
                    showFullInfoDialog(context, info);
                    break;
            }
        });
        root.addView(actionList);

        AlertDialog dialog = showDialog(builder
                .setTitle(R.string.flutter_tools_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null));
        dialogHolder[0] = dialog;
    }

    private static void displayLibraryDialog(Activity context, File libFile, String fileName, FlutterInfo info) {
        boolean isEngine = fileName.equals(FlutterDetector.LIB_FLUTTER);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(dialogContext);
        title.setText(fileName + " (" + FileSize.getHumanReadableFileSize(libFile.length()) + ")");
        title.setTextSize(15f);
        title.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(title);
        title.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        root.addView(title);

        TextView details = new TextView(dialogContext);
        AppFont.applyTo(details);
        details.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        if (isEngine) {
            details.setText(context.getString(R.string.flutter_engine_version, info.engineCommit));
        } else {
            details.setText(context.getString(R.string.flutter_dart_version, info.dartSnapshotHash) + "\nFeatures: " + info.dartFeatures);
        }
        details.setPadding(0, UiButtons.dp(dialogContext, 8), 0, UiButtons.dp(dialogContext, 16));
        root.addView(details);

        List<String> actions = new ArrayList<>();
        if (isEngine) {
            actions.add(context.getString(R.string.flutter_ssl_unpin));
        }
        actions.add(context.getString(R.string.flutter_extract_strings));
        actions.add(context.getString(R.string.flutter_snapshot_info));

        AlertDialog[] dialogHolder = new AlertDialog[1];
        ListView actionList = new ListView(dialogContext);
        actionList.setAdapter(new ArrayAdapter<>(dialogContext, android.R.layout.simple_list_item_1, actions));
        actionList.setOnItemClickListener((parent, view, position, id) -> {
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            String chosen = actions.get(position);
            if (chosen.equals(context.getString(R.string.flutter_ssl_unpin))) {
                performSslBypassLibrary(context, libFile);
            } else if (chosen.equals(context.getString(R.string.flutter_extract_strings))) {
                showStringsDialog(context, libFile, false);
            } else {
                showFullInfoDialog(context, info);
            }
        });
        root.addView(actionList);

        AlertDialog dialog = showDialog(builder
                .setTitle(R.string.flutter_tools_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null));
        dialogHolder[0] = dialog;
    }

    private static void performSslBypassApk(Activity context, File apkFile) {
        SignWrapper.requireAuth((androidx.appcompat.app.AppCompatActivity) context, sw -> {
            ProgressManager pm = new ProgressManager(context, false)
                    .setOperation(R.string.flutter_ssl_unpin)
                    .setFile(apkFile.getName())
                    .setText(context.getString(R.string.flutter_ssl_unpin))
                    .setProgress(0, 100)
                    .setCancellable(true)
                    .setHideable(true)
                    .show();

            Future<?> future = AppExecutors.io().submit(() -> {
                File outApk = null;
                try {
                    pm.control().checkpoint();
                    String outName = apkFile.getName().replaceFirst("(?i)\\.apk$", "_ssl_unpinned.apk");
                    if (outName.equals(apkFile.getName())) outName = apkFile.getName() + "_ssl_unpinned.apk";
                    outApk = new File(apkFile.getParentFile(), outName);
                    int patched = FlutterSslPatcher.patchApk(apkFile, outApk, pm);
                    pm.control().checkpoint();
                    if (patched > 0) {
                        pm.setText(context.getString(R.string.signing, outApk.getName()));
                        if (sw != null) {
                            sw.signApk(outApk, pm);
                        }
                        File finalOut = outApk;
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            feedback(context, context.getString(R.string.flutter_ssl_unpin_success, finalOut.getName()));
                            refreshHostPane(context);
                        });
                    } else {
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.flutter_no_patchable_lib)));
                    }
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                        if (outApk != null) //noinspection ResultOfMethodCallIgnored
                            outApk.delete();
                        AppExecutors.runOnUiIfAlive(context, () ->
                                feedback(context, context.getString(R.string.cancelled)));
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(context, () ->
                            feedback(context, context.getString(R.string.flutter_patch_failed, e.getMessage())));
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
        });
    }

    private static void performSslBypassLibrary(Activity context, File libFile) {
        try {
            FlutterSslPatcher.PatchResult res = FlutterSslPatcher.patchLibrary(libFile);
            if (res.success()) {
                feedback(context, context.getString(R.string.flutter_ssl_unpin_success, libFile.getName()) + "\n" + res.message());
            } else {
                feedback(context, context.getString(R.string.flutter_patch_failed, res.message()));
            }
        } catch (Exception e) {
            feedback(context, context.getString(R.string.fileopener_error, e.getMessage()));
        }
    }

    private static void showStringsDialog(Activity context, File targetFile, boolean isApk) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.flutter_extract_strings)
                .setText(context.getString(R.string.flutter_extracting_strings))
                .setControllable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                DartStringsExtractor.ProgressCallback cb = (done, total) -> {
                    if (total > 0) pm.setBytes(done, total);
                };
                List<DartStringsExtractor.DartStringItem> items = isApk
                        ? DartStringsExtractor.extractFromApk(targetFile, 5, pm.control(), cb)
                        : DartStringsExtractor.extractFromLibrary(targetFile, 5, pm.control(), cb);

                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    displayStringsList(context, targetFile, items);
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(context, () -> feedback(context, context.getString(R.string.op_cancelled)));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (pm.isCancelling()) return;
                    feedback(context, context.getString(R.string.flutter_extraction_error, e.getMessage()));
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void displayStringsList(Activity context, File targetFile, List<DartStringsExtractor.DartStringItem> allItems) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 12);
        root.setPadding(pad, pad, pad, pad);

        TextInputLayout searchLayout = MpFields.outlinedText(dialogContext, null,
                dialogContext.getString(R.string.flutter_search_hint), false);
        TextInputEditText searchInput = (TextInputEditText) searchLayout.getEditText();
        searchInput.setSingleLine(true);
        root.addView(searchLayout);

        TextView countView = new TextView(dialogContext);
        countView.setText(dialogContext.getString(R.string.flutter_strings_count, allItems.size()));
        countView.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(countView);
        countView.setPadding(0, UiButtons.dp(dialogContext, 4), 0, UiButtons.dp(dialogContext, 4));
        root.addView(countView);

        List<DartStringsExtractor.DartStringItem> filtered = new ArrayList<>(allItems);
        FastScrollerRecyclerView recyclerView = new FastScrollerRecyclerView(dialogContext);
        recyclerView.setLayoutManager(new LinearLayoutManager(dialogContext));
        recyclerView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(dialogContext, 380)));

        class StringViewHolder extends RecyclerView.ViewHolder {
            final TextView t1;
            final TextView t2;

            StringViewHolder(View itemView) {
                super(itemView);
                LinearLayout layout = (LinearLayout) itemView;
                t1 = (TextView) layout.getChildAt(0);
                t2 = (TextView) layout.getChildAt(1);
            }
        }

        RecyclerView.Adapter<StringViewHolder> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public StringViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout itemLayout = new LinearLayout(dialogContext);
                itemLayout.setOrientation(LinearLayout.VERTICAL);
                int pVer = UiButtons.dp(dialogContext, 6);
                int pHor = UiButtons.dp(dialogContext, 8);
                itemLayout.setPadding(pHor, pVer, pHor, pVer);
                itemLayout.setBackgroundResource(android.R.drawable.list_selector_background);

                TextView text1 = new TextView(dialogContext);
                text1.setTextSize(14f);
                AppFont.applyTo(text1);
                text1.setTextColor(MaterialColors.getColor(dialogContext,
                        com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
                text1.setMaxLines(2);
                text1.setEllipsize(TextUtils.TruncateAt.END);

                TextView text2 = new TextView(dialogContext);
                text2.setTextSize(12f);
                AppFont.applyTo(text2);
                text2.setTextColor(MaterialColors.getColor(dialogContext,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                text2.setAlpha(0.65f);

                itemLayout.addView(text1);
                itemLayout.addView(text2);
                return new StringViewHolder(itemLayout);
            }

            @Override
            public void onBindViewHolder(@NonNull StringViewHolder holder, int position) {
                DartStringsExtractor.DartStringItem item = filtered.get(position);
                holder.t1.setText(item.text());
                holder.t2.setText(item.category());
                holder.itemView.setFocusable(true);
                holder.itemView.setContentDescription(item.text() + ", " + item.category());
                holder.itemView.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Dart string", item.text()));
                        feedback(context, R.string.flutter_copied);
                    }
                });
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
                    for (DartStringsExtractor.DartStringItem item : allItems) {
                        if (item.text().toLowerCase(Locale.ROOT).contains(q) || item.category().toLowerCase(Locale.ROOT).contains(q)) {
                            filtered.add(item);
                        }
                    }
                }
                countView.setText(context.getString(R.string.flutter_strings_count, filtered.size()));
                adapter.notifyDataSetChanged();
            }
        });

        showDialog(builder
                .setTitle(R.string.flutter_extract_strings)
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNeutralButton("Export .txt", (dialog, which) -> {
                    File out = new File(targetFile.getParentFile(), targetFile.getName() + "_strings.txt");
                    try {
                        DartStringsExtractor.exportToFile(filtered, out);
                        feedback(context, context.getString(R.string.flutter_exported_to, out.getName()));
                        refreshHostPane(context);
                    } catch (Exception e) {
                        feedback(context, context.getString(R.string.arm64_export_failed, e.getMessage()));
                    }
                })
                .setPositiveButton(android.R.string.ok, null));
    }

    private static void extractAssets(Activity context, File apkFile) {
        File outDir = new File(apkFile.getParentFile(), "flutter_assets_" + apkFile.getName().replace(".apk", ""));
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.flutter_extract_assets)
                .setText(context.getString(R.string.flutter_extract_assets))
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                outDir.mkdirs();
                List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
                List<FileHeader> assetHeaders = new ArrayList<>();
                for (FileHeader fh : headers) {
                    String name = fh.getFileName();
                    if (name != null && name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR) && !fh.isDirectory()) {
                        assetHeaders.add(fh);
                    }
                }
                int total = Math.max(1, assetHeaders.size());
                pm.setProgress(0, total);
                pm.setItems(0, assetHeaders.size());
                for (int i = 0; i < assetHeaders.size(); i++) {
                    pm.control().checkpoint();
                    FileHeader fh = assetHeaders.get(i);
                    String name = fh.getFileName();
                    String rel = name.substring(FlutterDetector.FLUTTER_ASSETS_DIR.length());
                    File target = new File(outDir, rel);
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (InputStream is = ZipCompat.openEntry(apkFile, name);
                         OutputStream os = new FileOutputStream(target)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = is.read(buf)) != -1) {
                            pm.control().checkpoint();
                            os.write(buf, 0, n);
                        }
                    }
                    pm.setProgress(i + 1, total);
                    pm.setItems(i + 1, assetHeaders.size());
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(R.string.flutter_assets_extracted_to, outDir.getName()));
                    refreshHostPane(context);
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(context, () -> feedback(context, context.getString(R.string.op_cancelled)));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.flutter_extract_failed, e.getMessage())));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void showFullInfoDialog(Activity context, FlutterInfo info) {
        StringBuilder sb = new StringBuilder();
        sb.append("• Engine Commit: \n  ").append(info.engineCommit).append("\n\n");
        sb.append("• Dart Snapshot Hash: \n  ").append(info.dartSnapshotHash).append("\n\n");
        if (!info.dartFeatures.isEmpty()) {
            sb.append("• Snapshot Features: \n  ").append(info.dartFeatures).append("\n\n");
        }
        if (!info.abis.isEmpty()) {
            sb.append("• Target ABIs: \n  ").append(String.join(", ", info.abis)).append("\n\n");
        }
        sb.append("• Assets: \n  ").append(info.assetsCount).append(" files (Manifest: ").append(info.hasManifest ? "yes" : "no").append(")");

        showDialog(BaseDialog.builder(context)
                .setTitle(R.string.flutter_snapshot_info)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null));
    }

    private static String truncate(String s, int max) {
        if (s == null) return "Unknown";
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    /** Refreshes the host pane when the caller is the file-manager shell. */
    private static void refreshHostPane(Activity context) {
        if (context instanceof io.github.abdurazaaqmohammed.re.api.ReHost) {
            ((io.github.abdurazaaqmohammed.re.api.ReHost) context).refreshPane(true);
        }
    }
}
