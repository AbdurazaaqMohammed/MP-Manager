package io.github.abdurazaaqmohammed.feature.media;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.exifinterface.media.ExifInterface;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.archive.JpegMetaStrip;
import io.github.abdurazaaqmohammed.util.image.JpegLosslessTransformer;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Batch JPEG/PNG operations (crop, EXIF edit, metadata strip) extracted
 * from MainFilesArrayAdapter. Selection comes from the caller; completion
 * is reported back so the caller can refresh.
 */
public class BatchImageTools {

    public interface Selection {
        List<File> selectedImages();

        List<File> selectedJpegs();
    }

    public interface Finish {
        void onBatchDone(String doneText);
    }

    /** UI surface the batch tools need from the host screen. */
    public interface Host {
        Handler mainHandler();

        boolean uiAlive();

        void feedback(CharSequence message);

        Context hostContext();
    }

    private final Host host;
    private final DialogUtil dialogUtil;
    private final Selection selection;
    private final Finish finish;

    public BatchImageTools(Host host, DialogUtil dialogUtil,
            Selection selection, Finish finish) {
        this.host = host;
        this.dialogUtil = dialogUtil;
        this.selection = selection;
        this.finish = finish;
    }

    private void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(host.hostContext().getString(resId));
    }

    public static boolean isJpegPath(String name) {
        String lower = name.toLowerCase(Locale.ENGLISH);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    public static boolean isPngPath(String name) {
        return name.toLowerCase(Locale.ENGLISH).endsWith(".png");
    }

    public void batchCrop() {
        List<File> images = selection.selectedImages();
        if (images.isEmpty()) {
            feedback( R.string.no_images_selected);
            return;
        }
        showBatchCropDialog(images);
    }

    public void batchExif() {
        List<File> images = selection.selectedJpegs();
        if (images.isEmpty()) {
            feedback( R.string.no_jpeg_files_selected);
            return;
        }
        showBatchExifDialog(images);
    }

    public void batchStrip() {
        List<File> images = selection.selectedJpegs();
        if (images.isEmpty()) {
            feedback( R.string.no_jpeg_files_selected);
            return;
        }
        confirmBatchStrip(images);
    }

    private void backupImage(File f) {
        try {
            File bak = new File(f.getParent(), f.getName() + ".bak");
            if (bak.exists()) return;
            FileUtils.backupCopy(f, bak);
        } catch (Exception ignored) {
        }
    }

    private int[] imageDims(File f) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        return new int[]{bounds.outWidth, bounds.outHeight};
    }

    private void finishBatchOp(String doneText) {
        finish.onBatchDone(doneText);
    }

    private void showBatchCropDialog(List<File> images) {
        int minW = Integer.MAX_VALUE;
        int minH = Integer.MAX_VALUE;
        for (File f : images) {
            int[] dims = imageDims(f);
            if (dims[0] > 0) minW = Math.min(minW, dims[0]);
            if (dims[1] > 0) minH = Math.min(minH, dims[1]);
        }
        if (minW == Integer.MAX_VALUE) {
            feedback(R.string.batch_cannot_read_images);
            return;
        }
        LinearLayout root = new LinearLayout(host.hostContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * host.hostContext().getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        EditText wInput = new EditText(host.hostContext());
        wInput.setHint("Width");
        wInput.setText(String.valueOf(minW));
        wInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        wInput.setSingleLine(true);
        root.addView(wInput);
        EditText hInput = new EditText(host.hostContext());
        hInput.setHint("Height");
        hInput.setText(String.valueOf(minH));
        hInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        hInput.setSingleLine(true);
        root.addView(hInput);
        androidx.appcompat.app.AlertDialog cropDialog = dialogUtil.getDialogBuilder()
                .setTitle(host.hostContext().getString(R.string.crop_X_imgs, images.size()))
                .setView(KeyboardUtil.boundedScroll(host.hostContext(), root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.crop, (d, w) -> {
                    int reqW;
                    int reqH;
                    try {
                        reqW = Integer.parseInt(wInput.getText().toString().trim());
                        reqH = Integer.parseInt(hInput.getText().toString().trim());
                        if (reqW <= 0 || reqH <= 0) throw new NumberFormatException();
                    } catch (NumberFormatException e) {
                        feedback( R.string.enter_width_and_height);
                        return;
                    }
                    ArrayList<File> targets = new ArrayList<>(images);
                    runBatchCrop(targets, reqW, reqH);
                }).create();
        KeyboardUtil.resizeForIme(cropDialog);
        dialogUtil.styleAlertDialog(cropDialog);
    }

    private void runBatchCrop(List<File> images, int reqW, int reqH) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.image_editor)
                .setText(host.hostContext().getString(R.string.processing_x, images.isEmpty() ? "" : images.get(0).getName()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int done = 0;
            int skipped = 0;
            try {
                int total = images.size();
                pm.setProgress(0, Math.max(1, total));
                pm.setItems(0, total);
                for (int i = 0; i < total; i++) {
                    pm.control().checkpoint();
                    File f = images.get(i);
                    pm.setText(host.hostContext().getString(R.string.processing_x, f.getName()));
                    int[] dims = imageDims(f);
                    if (dims[0] <= 0 || dims[1] <= 0) {
                        skipped++;
                        pm.setProgress(i + 1, total);
                        pm.setItems(i + 1, total);
                        continue;
                    }
                    int w = Math.min(reqW, dims[0]);
                    int h = Math.min(reqH, dims[1]);
                    int x = (dims[0] - w) / 2;
                    int y = (dims[1] - h) / 2;
                    backupImage(f);
                    boolean jpeg = isJpegPath(f.getName());
                    boolean cropped = false;
                    if (jpeg) {
                        File tmp = null;
                        try {
                            tmp = File.createTempFile("batchcrop-", ".jpg", host.hostContext().getCacheDir());
                            JpegLosslessTransformer.crop(f, tmp, x, y, w, h);
                            FileUtils.copyFile(tmp, f);
                            cropped = true;
                        } catch (Throwable ignored) {
                            // Keep the original file and use the standard crop.
                        } finally {
                            if (tmp != null) tmp.delete();
                        }
                    }
                    if (!cropped) {
                        BitmapFactory.Options bitmapOpts = new BitmapFactory.Options();
                        bitmapOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                        Bitmap src = BitmapFactory.decodeFile(f.getAbsolutePath(), bitmapOpts);
                        if (src == null) {
                            skipped++;
                            pm.setProgress(i + 1, total);
                            pm.setItems(i + 1, total);
                            continue;
                        }
                        int cx = Math.max(0, Math.min(x, src.getWidth() - 1));
                        int cy = Math.max(0, Math.min(y, src.getHeight() - 1));
                        int cw = Math.max(1, Math.min(w, src.getWidth() - cx));
                        int ch = Math.max(1, Math.min(h, src.getHeight() - cy));
                        Bitmap out = Bitmap.createBitmap(src, cx, cy, cw, ch);
                        try (FileOutputStream fos = new FileOutputStream(f)) {
                            out.compress(jpeg ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG,
                                    jpeg ? 95 : 100, fos);
                        } catch (Exception e) {
                            skipped++;
                            pm.setProgress(i + 1, total);
                            pm.setItems(i + 1, total);
                            continue;
                        } finally {
                            if (out != src) out.recycle();
                            src.recycle();
                        }
                    }
                    if (jpeg) {
                        try {
                            ExifInterface exif =
                                    new ExifInterface(f.getAbsolutePath());
                            exif.setAttribute(ExifInterface.TAG_ORIENTATION,
                                    String.valueOf(ExifInterface.ORIENTATION_NORMAL));
                            exif.saveAttributes();
                        } catch (Exception ignored) {
                        }
                    }
                    done++;
                    pm.setProgress(i + 1, total);
                    pm.setItems(i + 1, total);
                }
                int doneCount = done;
                int skippedCount = skipped;
                host.mainHandler().post(() -> finishBatchOp(host.hostContext().getString(R.string.cropped_xskippedx, doneCount, skippedCount)));
            } catch (TransferCancelledException ignored) {
                int doneCount = done;
                int skippedCount = skipped;
                host.mainHandler().post(() -> {
                    if (doneCount > 0) {
                        finishBatchOp(host.hostContext().getString(R.string.cropped_xskippedx, doneCount, skippedCount));
                    } else {
                        feedback(R.string.op_cancelled);
                    }
                });
            } catch (Exception e) {
                new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showBatchExifDialog(List<File> images) {
        String[] tags = {
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_SOFTWARE,
                ExifInterface.TAG_DATETIME};
        LinearLayout root = new LinearLayout(host.hostContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * host.hostContext().getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        TextView hint = new TextView(host.hostContext());
        hint.setTextSize(13);
        hint.setText(host.hostContext().getString(R.string.hintbatchexif, images.size()));
        root.addView(hint);
        List<EditText> inputs = new ArrayList<>();
        for (String tag : tags) {
            TextView label = new TextView(host.hostContext());
            label.setTextSize(13);
            label.setText(tag);
            root.addView(label);
            EditText input = new EditText(host.hostContext());
            input.setSingleLine(true);
            root.addView(input);
            inputs.add(input);
        }
        android.view.View scroll = KeyboardUtil.boundedScroll(host.hostContext(), root);
        androidx.appcompat.app.AlertDialog exifDialog = dialogUtil.getDialogBuilder()
                .setTitle(R.string.set_exif_tags)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.apply, (d, w) -> {
                    String[] vals = new String[tags.length];
                    for (int i = 0; i < tags.length; i++) {
                        vals[i] = inputs.get(i).getText() == null ? "" : inputs.get(i).getText().toString();
                    }
                    runBatchExif(new ArrayList<>(images), tags, vals);
                }).create();
        KeyboardUtil.resizeForIme(exifDialog);
        dialogUtil.styleAlertDialog(exifDialog);
    }

    private void runBatchExif(List<File> images, String[] tags, String[] vals) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.image_editor)
                .setText(host.hostContext().getString(R.string.processing_x, images.isEmpty() ? "" : images.get(0).getName()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int done = 0;
            try {
                int total = images.size();
                pm.setProgress(0, Math.max(1, total));
                pm.setItems(0, total);
                for (int i = 0; i < total; i++) {
                    pm.control().checkpoint();
                    File f = images.get(i);
                    pm.setText(host.hostContext().getString(R.string.processing_x, f.getName()));
                    try {
                        backupImage(f);
                        ExifInterface exif =
                                new ExifInterface(f.getAbsolutePath());
                        for (int t = 0; t < tags.length; t++) {
                            if (!vals[t].isEmpty()) exif.setAttribute(tags[t], vals[t]);
                        }
                        exif.saveAttributes();
                        done++;
                    } catch (Exception ignored) {
                    }
                    pm.setProgress(i + 1, total);
                    pm.setItems(i + 1, total);
                }
                int doneCount = done;
                host.mainHandler().post(() -> finishBatchOp(host.hostContext().getString(R.string.updated_i_of_i, doneCount, images.size())));
            } catch (TransferCancelledException ignored) {
                int doneCount = done;
                host.mainHandler().post(() -> {
                    if (doneCount > 0) {
                        finishBatchOp(host.hostContext().getString(R.string.updated_i_of_i, doneCount, images.size()));
                    } else {
                        feedback(R.string.op_cancelled);
                    }
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void confirmBatchStrip(List<File> images) {
        dialogUtil.styleAlertDialog(dialogUtil.getDialogBuilder()
                .setTitle(R.string.remove_metadata)
                .setMessage(host.hostContext().getString(R.string.strip_metadata_info, images.size()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.remove, (d, w) -> runBatchStrip(new ArrayList<>(images)))
                .create());
    }

    private void runBatchStrip(List<File> images) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.remove_metadata)
                .setText(host.hostContext().getString(R.string.processing_x, images.isEmpty() ? "" : images.get(0).getName()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int done = 0;
            try {
                int total = images.size();
                pm.setProgress(0, Math.max(1, total));
                pm.setItems(0, total);
                for (int i = 0; i < total; i++) {
                    pm.control().checkpoint();
                    File f = images.get(i);
                    pm.setText(host.hostContext().getString(R.string.processing_x, f.getName()));
                    try {
                        backupImage(f);
                        JpegMetaStrip.stripFile(f);
                        done++;
                    } catch (Exception ignored) {
                    }
                    pm.setProgress(i + 1, total);
                    pm.setItems(i + 1, total);
                }
                int doneCount = done;
                host.mainHandler().post(() -> finishBatchOp(host.hostContext().getString(R.string.removed_metadata_fromxofx, doneCount, images.size())));
            } catch (TransferCancelledException ignored) {
                int doneCount = done;
                host.mainHandler().post(() -> {
                    if (doneCount > 0) {
                        finishBatchOp(host.hostContext().getString(R.string.removed_metadata_fromxofx, doneCount, images.size()));
                    } else {
                        feedback(R.string.op_cancelled);
                    }
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}
