package io.github.abdurazaaqmohammed.ui.apk;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Image picking and overlay image decoding extracted from ApkOverlayTools (W-13 pass 3). */
final class ApkOverlayImageOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayImageOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }
    interface ImagePicked {
        void onImage(Bitmap thumb, String base64);
    }

    ImagePicked pendingImagePick;

    void pickImage(ImagePicked cb) {
        pendingImagePick = cb;
        try {
            host.setImagePickCallback(this::loadOverlayImageV2);
            host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 9021);
        } catch (Exception e) {
            pendingImagePick = null;
            feedback(host.hostContext().getString(R.string.image_picker_unavailable));
        }
    }

    private void loadOverlayImageV2(Uri uri) {
        ImagePicked cb = pendingImagePick;
        pendingImagePick = null;
        decodePickedImage(uri, (thumb, b64) -> {
            if (cb != null) cb.onImage(thumb, b64);
        });
    }

    private void decodePickedImage(Uri uri, ImagePicked cb) {
        AppExecutors.io().execute(() -> {
            try {
                Bitmap bitmap = decodeSampledBitmap(uri, 512);
                if (bitmap == null) throw new IOException("Cannot decode image");
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos);
                byte[] bytes = baos.toByteArray();
                if (bytes.length > 200 * 1024) {
                    baos.reset();
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos);
                    bytes = baos.toByteArray();
                }
                final String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                final Bitmap thumb = bitmap;
                final int kb = bytes.length / 1024;
                host.mainHandler().post(() -> {
                    cb.onImage(thumb, b64);
                    feedback(host.hostContext().getString(R.string.overlay_image_attached, kb));
                });
            } catch (Exception e) {
                host.mainHandler().post(() -> feedback(host.hostContext().getString(R.string.overlay_image_failed, e.getMessage())));
            }
        });
    }
    private void loadOverlayImage(Uri uri) {
        decodePickedImage(uri, (thumb, b64) -> {
            shell.overlayImageBase64 = b64;
            if (shell.overlayImagePreviewView != null) {
                shell.overlayImagePreviewView.setImageBitmap(thumb);
                shell.overlayImagePreviewView.setVisibility(View.VISIBLE);
            }
            if (shell.activeOverlayForm != null) shell.updatePreviewImage(shell.activeOverlayForm);
        });
    }

    private Bitmap decodeSampledBitmap(Uri uri, int maxSize) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = host.hostContext().getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > maxSize) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream is = host.hostContext().getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is, null, opts);
        }
    }
}
