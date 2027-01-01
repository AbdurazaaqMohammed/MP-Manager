package io.github.abdurazaaqmohammed.ui.files;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Builds checksum-save actions and writes manifests next to the selected
 * files. Each supported checksum extension maps to one manifest format.
 */
final class ChecksumSaveController {

    private static final String[] EXTENSIONS = {"sfv", "md5", "sha1", "sha256", "sha512", "crc32"};
    private static final int[] LABELS = {
            R.string.checksum_generate_sfv,
            R.string.checksum_generate_md5,
            R.string.checksum_generate_sha1,
            R.string.checksum_generate_sha256,
            R.string.checksum_generate_sha512,
            R.string.checksum_generate_crc32
    };

    private final Activity activity;

    ChecksumSaveController(Activity activity) {
        this.activity = activity;
    }

    void addGenerateSection(LinearLayout container, List<File> files) {
        ResponsiveButtonBar row = new ResponsiveButtonBar(activity);
        for (int i = 0; i < EXTENSIONS.length; i++) {
            String extension = EXTENSIONS[i];
            MaterialButton button = UiButtons.create(activity, LABELS[i],
                    UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(button);
            button.setOnClickListener(v -> generateChecksumFile(files, extension));
            row.addView(button);
        }
        int top = dp(8);
        row.setPadding(0, top, 0, 0);
        container.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void generateChecksumFile(List<File> files, String extension) {
        if (files == null || files.isEmpty()) return;
        File dir = files.get(0).getParentFile();
        boolean sameDir = dir != null;
        if (sameDir) {
            for (File f : files) {
                if (!dir.equals(f.getParentFile())) {
                    sameDir = false;
                    break;
                }
            }
        }
        if (!sameDir) {
            feedback(R.string.checksum_same_folder_required);
            return;
        }
        File target = new File(dir, dir.getName() + "." + extension);
        List<File> hashed = new ArrayList<>();
        for (File f : files) {
            if (!f.equals(target)) hashed.add(f);
        }
        if (hashed.isEmpty()) return;
        boolean crcStyle = "sfv".equals(extension) || "crc32".equals(extension);
        for (File file : hashed) {
            if (!HashUtil.canGenerateEntry(file.getName(), crcStyle)) {
                feedback(activity.getString(R.string.checksum_unsupported_filename,
                        file.getName()));
                return;
            }
        }
        Runnable write = () -> startManifestGeneration(hashed, target);
        if (target.exists()) {
            AlertDialog dialog = BaseDialog.pinnedButtonBarBuilder(activity)
                    .setTitle(target.getName())
                    .setMessage(activity.getString(R.string.checksum_overwrite_confirm,
                            target.getName()))
                    .setPositiveButton(R.string.checksum_overwrite, (d, w) -> write.run())
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            DialogUtil.applyAppFont(dialog);
            dialog.show();
        } else {
            write.run();
        }
    }

    private void startManifestGeneration(List<File> files, File target) {
        String algorithm = HashUtil.algorithmForChecksumFile(target.getName());
        if (algorithm == null) return;
        ProgressManager pm = new ProgressManager(activity, false)
                .setOperation(R.string.checksums)
                .setText(activity.getString(R.string.checksum_generating, target.getName()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                String text = HashUtil.generateManifest(files, algorithm, pm.control(),
                        (done, total) -> {
                            pm.setProgress(done, total);
                            pm.setItems(done, total);
                        });
                pm.control().checkpoint();
                writeManifestFile(target, text);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pm.isCancelling()) return;
                    feedback(activity.getString(R.string.checksum_generated, target.getName()));
                    if (activity instanceof ReHost h) h.refreshPaneAfterChange(true, null);
                });
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /**
     * Writes directly first. When the folder needs elevated access, uploads a
     * cache copy through the privilege session instead.
     */
    private void writeManifestFile(File target, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = new FileOutputStream(target)) {
            out.write(bytes);
        } catch (IOException plainFailure) {
            if (!PrivilegeManager.Files.fileOpsOn(activity)) throw plainFailure;
            File tmp = File.createTempFile("mp_checksum_", null, activity.getCacheDir());
            try {
                try (OutputStream out = new FileOutputStream(tmp)) {
                    out.write(bytes);
                }
                PrivilegeManager.Files.uploadFile(activity, tmp, target.getAbsolutePath());
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    private void feedback(int resId) {
        feedback(activity.getString(resId));
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
