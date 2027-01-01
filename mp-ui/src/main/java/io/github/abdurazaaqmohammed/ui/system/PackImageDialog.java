package io.github.abdurazaaqmohammed.ui.system;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.ImagePackEngine;
import io.github.abdurazaaqmohammed.feature.system.ImagePackEngine.Compression;
import io.github.abdurazaaqmohammed.feature.system.ImagePackEngine.Format;
import io.github.abdurazaaqmohammed.feature.system.ImagePackEngine.Layout;
import io.github.abdurazaaqmohammed.feature.system.ImagePackEngine.Method;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Dialog for packing a folder into an EROFS, EXT4, or boot {@code .img} file.
 */
public final class PackImageDialog {

    private static final String[] BLOCK_SIZES = {"4096", "8192", "16384"};
    private static final String[] CLUSTER_SIZES = {"4096", "8192", "16384", "32768", "65536", "262144"};

    private PackImageDialog() {
    }

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    public static void showForFolder(MainActivity context, File sourceDir) {
        if (sourceDir == null || !AppExecutors.isActivityAlive(context)) return;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        View root = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_pack_image, null, false);

        TextInputEditText outNameInput = root.findViewById(R.id.packOutNameInput);
        TextInputEditText compLevelInput = root.findViewById(R.id.packCompLevelInput);
        TextInputEditText sizeMbInput = root.findViewById(R.id.packSizeMbInput);
        TextInputEditText labelInput = root.findViewById(R.id.packLabelInput);
        View erofsBox = root.findViewById(R.id.packErofsOptions);
        View ext4Box = root.findViewById(R.id.packExt4Options);
        View sharedFsBox = root.findViewById(R.id.packFsSharedOptions);
        MaterialCheckBox preserveBox = root.findViewById(R.id.packPreserveSymlinks);
        TextView statusView = root.findViewById(R.id.packBackendStatus);

        AppFont.applyTo(outNameInput);
        AppFont.applyTo(compLevelInput);
        AppFont.applyTo(sizeMbInput);
        AppFont.applyTo(labelInput);
        AppFont.applyTo(preserveBox);
        AppFont.applyTo(statusView);

        String defaultBase = sourceDir.getName();
        if (defaultBase.endsWith("_unpacked")) {
            defaultBase = defaultBase.substring(0, defaultBase.length() - 9);
        }
        outNameInput.setText(defaultBase + ".img");
        compLevelInput.setText("9");
        sizeMbInput.setText("0");
        preserveBox.setChecked(ImageInspectorPrefs.isPreserveSymlinks());
        preserveBox.setOnCheckedChangeListener((b, checked) -> ImageInspectorPrefs.setPreserveSymlinks(checked));

        Format[] formats = Format.values();
        String[] formatLabels = {"EROFS", "EXT4", "Boot Image (magiskboot)"};
        Method[] methods = Method.values();
        String[] methodLabels = new String[methods.length];
        for (int i = 0; i < methods.length; i++) methodLabels[i] = methods[i].displayName;
        Compression[] compressions = Compression.values();
        String[] compLabels = new String[compressions.length];
        for (int i = 0; i < compressions.length; i++) compLabels[i] = compressions[i].label;
        Layout[] layouts = Layout.values();
        String[] layoutLabels = {
                dialogContext.getString(R.string.pack_img_layout_raw),
                dialogContext.getString(R.string.pack_img_layout_sparse)
        };

        MpFields.ActionSelect formatSelect = MpFields.attachSelect(
                root.findViewById(R.id.packFormatSelect),
                dialogContext.getString(R.string.pack_img_format));
        MpFields.ActionSelect methodSelect = MpFields.attachSelect(
                root.findViewById(R.id.packMethodSelect),
                dialogContext.getString(R.string.pack_img_method));
        MpFields.ActionSelect compSelect = MpFields.attachSelect(
                root.findViewById(R.id.packCompressionSelect),
                dialogContext.getString(R.string.pack_img_compression));
        MpFields.ActionSelect clusterSelect = MpFields.attachSelect(
                root.findViewById(R.id.packClusterSelect),
                dialogContext.getString(R.string.pack_img_cluster_size));
        MpFields.ActionSelect blockSelect = MpFields.attachSelect(
                root.findViewById(R.id.packBlockSizeSelect),
                dialogContext.getString(R.string.pack_img_block_size));
        MpFields.ActionSelect layoutSelect = MpFields.attachSelect(
                root.findViewById(R.id.packLayoutSelect),
                dialogContext.getString(R.string.pack_img_layout));

        setAdapter(dialogContext, formatSelect, formatLabels);
        setAdapter(dialogContext, methodSelect, methodLabels);
        setAdapter(dialogContext, compSelect, compLabels);
        setAdapter(dialogContext, clusterSelect, CLUSTER_SIZES);
        setAdapter(dialogContext, blockSelect, BLOCK_SIZES);
        setAdapter(dialogContext, layoutSelect, layoutLabels);

        int[] selFormat = {ImagePackEngine.isBootWorkspace(sourceDir) ? 2 : 0};
        int[] selMethod = {0};
        int[] selComp = {1}; // lz4hc default for EROFS
        int[] selCluster = {0};
        int[] selBlock = {0};
        int[] selLayout = {0};

        formatSelect.input.setText(formatLabels[selFormat[0]], false);
        methodSelect.input.setText(methodLabels[selMethod[0]], false);
        compSelect.input.setText(compLabels[selComp[0]], false);
        clusterSelect.input.setText(CLUSTER_SIZES[selCluster[0]], false);
        blockSelect.input.setText(BLOCK_SIZES[selBlock[0]], false);
        layoutSelect.input.setText(layoutLabels[selLayout[0]], false);

        Runnable refreshUi = () -> {
            Format f = formats[selFormat[0]];
            Method m = methods[selMethod[0]];
            boolean isBoot = f == Format.BOOT || m == Method.MAGISKBOOT;
            boolean isAfsr = m == Method.AFSR;
            sharedFsBox.setVisibility(isBoot ? View.GONE : View.VISIBLE);
            erofsBox.setVisibility(!isBoot && !isAfsr && f == Format.EROFS ? View.VISIBLE : View.GONE);
            ext4Box.setVisibility(!isBoot && !isAfsr && f == Format.EXT4 ? View.VISIBLE : View.GONE);
            boolean showLevel = compressions[selComp[0]] != Compression.NONE;
            root.findViewById(R.id.packCompLevelLayout).setVisibility(showLevel ? View.VISIBLE : View.GONE);

            ImagePackEngine.ResolvedBackend resolved =
                    ImagePackEngine.resolveBackend(context, sourceDir, f, m);
            if (resolved != null) {
                statusView.setText(dialogContext.getString(
                        R.string.pack_img_tool_ready, resolved.method.displayName));
            } else if (isAfsr && !ImagePackEngine.isAfsrWorkspace(sourceDir)) {
                statusView.setText(dialogContext.getString(R.string.pack_img_afsr_missing_meta));
            } else {
                statusView.setText(dialogContext.getString(
                        R.string.pack_img_tool_missing, f.name()));
            }
        };

        formatSelect.input.setOnItemClickListener((p, v, pos, id) -> {
            selFormat[0] = pos;
            refreshUi.run();
        });
        methodSelect.input.setOnItemClickListener((p, v, pos, id) -> {
            selMethod[0] = pos;
            refreshUi.run();
        });
        compSelect.input.setOnItemClickListener((p, v, pos, id) -> {
            selComp[0] = pos;
            compLevelInput.setText(Integer.toString(defaultLevel(compressions[pos])));
            refreshUi.run();
        });
        clusterSelect.input.setOnItemClickListener((p, v, pos, id) -> selCluster[0] = pos);
        blockSelect.input.setOnItemClickListener((p, v, pos, id) -> selBlock[0] = pos);
        layoutSelect.input.setOnItemClickListener((p, v, pos, id) -> selLayout[0] = pos);
        refreshUi.run();

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.pack_img_title)
                .setIcon(R.drawable.ic_disk_drive_24px)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.pack_img_action, (d, w) -> {
                    String name = outNameInput.getText() == null ? "" : outNameInput.getText().toString().trim();
                    if (name.isEmpty()) name = sourceDir.getName() + ".img";
                    if (!name.endsWith(".img")) name += ".img";
                    File outParent = sourceDir.getParentFile();
                    if (outParent == null) return;
                    if (!name.equals(new File(name).getName()) || name.contains("\\")) {
                        feedback(context, context.getString(R.string.invalid_filename));
                        return;
                    }
                    File outFile = new File(outParent, name);

                    Compression comp = compressions[selComp[0]];
                    int compLevel = parseInt(compLevelInput, defaultLevel(comp));
                    long sizeMb = Math.max(0L, parseLong(sizeMbInput, 0L));
                    int cluster = Integer.parseInt(CLUSTER_SIZES[selCluster[0]]);
                    int blockSize = Integer.parseInt(BLOCK_SIZES[selBlock[0]]);
                    String label = labelInput.getText() == null ? "" : labelInput.getText().toString().trim();

                    ImagePackEngine.PackOptions opts = new ImagePackEngine.PackOptions(
                            sourceDir, outFile, formats[selFormat[0]], methods[selMethod[0]],
                            comp, compLevel, cluster, blockSize, sizeMb, label, layouts[selLayout[0]]);
                    startPack(context, opts);
                }));
        DialogUtil.applyAppFont(dialog);
    }

    private static void startPack(MainActivity context, ImagePackEngine.PackOptions opts) {
        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.pack_img_title))
                .setFile(opts.outputFile.getName())
                .show();
        pm.setText(context.getString(R.string.pack_img_progress, opts.outputFile.getName()));

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ImagePackEngine.ResolvedBackend used = ImagePackEngine.pack(
                        context, opts, pm::setText, pm.control());
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context, context.getString(
                            R.string.pack_img_success, opts.outputFile.getName(), used.method.displayName));
                    context.reloadCurrentFolder();
                });
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(context, () ->
                        feedback(context, context.getString(R.string.cancelled)));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(context, () ->
                        new ErrorUtil(context).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void setAdapter(Context context, MpFields.ActionSelect select, String[] items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_dropdown_item_1line, items);
        select.input.setAdapter(adapter);
    }

    private static int defaultLevel(Compression comp) {
        return switch (comp) {
            case LZ4HC -> 9;
            case LZMA -> 6;
            case ZSTD -> 3;
            case DEFLATE -> 1;
            default -> -1;
        };
    }

    private static int parseInt(TextInputEditText input, int fallback) {
        try {
            String s = input.getText() == null ? "" : input.getText().toString().trim();
            return s.isEmpty() ? fallback : Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static long parseLong(TextInputEditText input, long fallback) {
        try {
            String s = input.getText() == null ? "" : input.getText().toString().trim();
            return s.isEmpty() ? fallback : Long.parseLong(s);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
