package io.github.abdurazaaqmohammed.feature.apk.flutter;

import io.github.abdurazaaqmohammed.feature.apk.SignWrapper;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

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

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

import net.lingala.zip4j.model.FileHeader;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Interactive UI dialog for inspecting, modding, bypassing SSL pinning,
 * and extracting strings/assets from Flutter apps and libraries.
 */
public final class FlutterToolsDialog {

    private FlutterToolsDialog() {
    }

    public static void showForApk(MainActivity context, File apkFile, String fileName) {
        if (apkFile == null || !apkFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true).show();
        pm.setText("Analyzing Flutter app…");

        AppExecutors.io().execute(() -> {
            FlutterInfo info = FlutterInfo.parseFromApk(apkFile);
            AppExecutors.runOnUiIfAlive(context, () -> {
                pm.dismiss();
                displayApkDialog(context, apkFile, fileName, info);
            });
        });
    }

    public static void showForLibrary(MainActivity context, File libFile, String fileName) {
        if (libFile == null || !libFile.isFile()) return;

        ProgressManager pm = new ProgressManager(context, true).show();
        pm.setText("Analyzing library…");

        AppExecutors.io().execute(() -> {
            FlutterInfo info = FlutterInfo.parseFromLibrary(libFile);
            AppExecutors.runOnUiIfAlive(context, () -> {
                pm.dismiss();
                displayLibraryDialog(context, libFile, fileName, info);
            });
        });
    }

    private static void displayApkDialog(MainActivity context, File apkFile, String fileName, FlutterInfo info) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 16);
        root.setPadding(pad, pad, pad, pad);

        // Header info
        TextView title = new TextView(context);
        title.setText(fileName + " (" + FileSize.getHumanReadableFileSize(apkFile.length()) + ")");
        title.setTextSize(15f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView details = new TextView(context);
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
        details.setPadding(0, Extensions.dp2px(context, 8), 0, Extensions.dp2px(context, 16));
        root.addView(details);

        // Actions
        String[] actions = {
                context.getString(R.string.flutter_ssl_unpin),
                context.getString(R.string.flutter_extract_strings),
                context.getString(R.string.flutter_extract_assets),
                context.getString(R.string.flutter_snapshot_info)
        };

        AlertDialog[] dialogHolder = new AlertDialog[1];

        ListView actionList = new ListView(context);
        actionList.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, actions));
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

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.flutter_tools_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogHolder[0] = dialog;
        dialog.show();
    }

    private static void displayLibraryDialog(MainActivity context, File libFile, String fileName, FlutterInfo info) {
        boolean isEngine = fileName.equals(FlutterDetector.LIB_FLUTTER);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(context);
        title.setText(fileName + " (" + FileSize.getHumanReadableFileSize(libFile.length()) + ")");
        title.setTextSize(15f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView details = new TextView(context);
        if (isEngine) {
            details.setText(context.getString(R.string.flutter_engine_version, info.engineCommit));
        } else {
            details.setText(context.getString(R.string.flutter_dart_version, info.dartSnapshotHash) + "\nFeatures: " + info.dartFeatures);
        }
        details.setPadding(0, Extensions.dp2px(context, 8), 0, Extensions.dp2px(context, 16));
        root.addView(details);

        List<String> actions = new ArrayList<>();
        if (isEngine) {
            actions.add(context.getString(R.string.flutter_ssl_unpin));
        }
        actions.add(context.getString(R.string.flutter_extract_strings));
        actions.add(context.getString(R.string.flutter_snapshot_info));

        AlertDialog[] dialogHolder = new AlertDialog[1];
        ListView actionList = new ListView(context);
        actionList.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, actions));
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

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.flutter_tools_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogHolder[0] = dialog;
        dialog.show();
    }

    private static void performSslBypassApk(MainActivity context, File apkFile) {
        SignWrapper.requireAuth(context, sw -> {
            ProgressManager pm = new ProgressManager(context, true).show();
            pm.setText(context.getString(R.string.flutter_ssl_unpin));

            AppExecutors.io().execute(() -> {
                try {
                    String outName = apkFile.getName().replaceFirst("(?i)\\.apk$", "_ssl_unpinned.apk");
                    if (outName.equals(apkFile.getName())) outName = apkFile.getName() + "_ssl_unpinned.apk";
                    File outApk = new File(apkFile.getParentFile(), outName);
                    int patched = FlutterSslPatcher.patchApk(apkFile, outApk, pm);
                    if (patched > 0) {
                        pm.setText(context.getString(R.string.signing, outApk.getName()));
                        if (sw != null) {
                            sw.signApk(outApk);
                        }
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            pm.dismiss();
                            Extensions.showMessage(context, context.getString(R.string.flutter_ssl_unpin_success, outApk.getName()));
                            context.reloadCurrentFolder();
                        });
                    } else {
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            pm.dismiss();
                            Extensions.showMessage(context, "No libflutter.so could be patched (already patched or unknown version)");
                        });
                    }
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        pm.dismiss();
                        Extensions.showMessage(context, "Patch failed: " + e.getMessage());
                    });
                }
            });
        });
    }

    private static void performSslBypassLibrary(MainActivity context, File libFile) {
        try {
            FlutterSslPatcher.PatchResult res = FlutterSslPatcher.patchLibrary(libFile);
            if (res.success()) {
                Extensions.showMessage(context, context.getString(R.string.flutter_ssl_unpin_success, libFile.getName()) + "\n" + res.message());
            } else {
                Extensions.showMessage(context, "Patch failed: " + res.message());
            }
        } catch (Exception e) {
            Extensions.showMessage(context, "Error: " + e.getMessage());
        }
    }

    private static void showStringsDialog(MainActivity context, File targetFile, boolean isApk) {
        ProgressManager pm = new ProgressManager(context, true).show();
        pm.setText("Extracting strings…");

        AppExecutors.io().execute(() -> {
            try {
                List<DartStringsExtractor.DartStringItem> items = isApk
                        ? DartStringsExtractor.extractFromApk(targetFile, 5)
                        : DartStringsExtractor.extractFromLibrary(targetFile, 5);

                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    displayStringsList(context, targetFile, items);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    Extensions.showMessage(context, "Extraction error: " + e.getMessage());
                });
            }
        });
    }

    private static void displayStringsList(MainActivity context, File targetFile, List<DartStringsExtractor.DartStringItem> allItems) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(context, 12);
        root.setPadding(pad, pad, pad, pad);

        EditText searchInput = new EditText(context);
        searchInput.setHint(R.string.flutter_search_hint);
        root.addView(searchInput);

        TextView countView = new TextView(context);
        countView.setText(context.getString(R.string.flutter_strings_count, allItems.size()));
        countView.setPadding(0, Extensions.dp2px(context, 4), 0, Extensions.dp2px(context, 4));
        root.addView(countView);

        List<DartStringsExtractor.DartStringItem> filtered = new ArrayList<>(allItems);
        FastScrollerRecyclerView recyclerView = new FastScrollerRecyclerView(context);
        recyclerView.setLayoutManager(new LinearLayoutManager(context));
        recyclerView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Extensions.dp2px(context, 380)));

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
                LinearLayout itemLayout = new LinearLayout(context);
                itemLayout.setOrientation(LinearLayout.VERTICAL);
                int pVer = Extensions.dp2px(context, 6);
                int pHor = Extensions.dp2px(context, 8);
                itemLayout.setPadding(pHor, pVer, pHor, pVer);
                itemLayout.setBackgroundResource(android.R.drawable.list_selector_background);

                TextView text1 = new TextView(context);
                text1.setTextSize(14f);
                text1.setMaxLines(2);
                text1.setEllipsize(TextUtils.TruncateAt.END);

                TextView text2 = new TextView(context);
                text2.setTextSize(12f);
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
                holder.itemView.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Dart string", item.text()));
                        Extensions.showMessage(context, R.string.flutter_copied);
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

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.flutter_extract_strings)
                .setView(root)
                .setNeutralButton("Export .txt", (dialog, which) -> {
                    File out = new File(targetFile.getParentFile(), targetFile.getName() + "_strings.txt");
                    try {
                        DartStringsExtractor.exportToFile(filtered, out);
                        Extensions.showMessage(context, "Exported to " + out.getName());
                        context.reloadCurrentFolder();
                    } catch (Exception e) {
                        Extensions.showMessage(context, "Export failed: " + e.getMessage());
                    }
                })
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void extractAssets(MainActivity context, File apkFile) {
        File outDir = new File(apkFile.getParentFile(), "flutter_assets_" + apkFile.getName().replace(".apk", ""));
        ProgressManager pm = new ProgressManager(context, true).show();
        pm.setText(context.getString(R.string.flutter_extract_assets));

        AppExecutors.io().execute(() -> {
            try {
                outDir.mkdirs();
                List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
                for (FileHeader fh : headers) {
                    String name = fh.getFileName();
                    if (name != null && name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR) && !fh.isDirectory()) {
                        String rel = name.substring(FlutterDetector.FLUTTER_ASSETS_DIR.length());
                        File target = new File(outDir, rel);
                        File parent = target.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (InputStream is = ZipCompat.openEntry(apkFile, name);
                             OutputStream os = new FileOutputStream(target)) {
                            byte[] buf = new byte[64 * 1024];
                            int n;
                            while ((n = is.read(buf)) != -1) os.write(buf, 0, n);
                        }
                    }
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    Extensions.showMessage(context, "Assets extracted to " + outDir.getName());
                    context.reloadCurrentFolder();
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () -> {
                    pm.dismiss();
                    Extensions.showMessage(context, "Extract failed: " + e.getMessage());
                });
            }
        });
    }

    private static void showFullInfoDialog(MainActivity context, FlutterInfo info) {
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

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.flutter_snapshot_info)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "Unknown";
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }
}
