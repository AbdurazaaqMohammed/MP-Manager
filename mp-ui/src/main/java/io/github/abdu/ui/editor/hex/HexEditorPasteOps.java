package io.github.abdu.ui.editor.hex;

import android.text.TextUtils;
import android.util.Base64;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.Future;

// HexEditorActivity Paste parsing, hex-to-bytes conversion, formatted clipboard copy with progress. Bodies move verbatim from HexEditorActivity.
public final class HexEditorPasteOps {
    private HexEditorPasteOps() {}

    static byte[] parsePastedBytes(HexEditorActivity host, int format, String text) {
        if (TextUtils.isEmpty(text)) return new byte[0];
        switch (format) {
            case 0: { // Hex text
                String hex = text.replaceAll("[^0-9a-fA-F]", "").toLowerCase(Locale.ROOT);
                if (hex.length() % 2 != 0) throw new IllegalArgumentException(host.getString(R.string.hex_even));
                byte[] out = new byte[hex.length() / 2];
                for (int i = 0; i < out.length; i++)
                    out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                return out;
            }
            case 1: { // Decimal text
                String[] parts = text.trim().split("[,\\s]+");
                byte[] out = new byte[parts.length];
                for (int i = 0; i < parts.length; i++) out[i] = (byte) Integer.parseInt(parts[i].trim());
                return out;
            }
            case 2: { // Binary text
                String bits = text.replaceAll("[^01]", "");
                if (bits.isEmpty() || bits.length() % 8 != 0)
                    throw new IllegalArgumentException(host.getString(R.string.hex_bin8));
                byte[] out = new byte[bits.length() / 8];
                for (int i = 0; i < out.length; i++)
                    out[i] = (byte) Integer.parseInt(bits.substring(i * 8, i * 8 + 8), 2);
                return out;
            }
            case 3: return text.getBytes(StandardCharsets.ISO_8859_1); // ASCII
            case 4:
                return Base64.decode(text.trim(), Base64.DEFAULT); // Base64
            default: return new byte[0];
        }
    }

    static byte[] toBytes(String upperHex) {
        byte[] out = new byte[upperHex.length() / 2];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) Integer.parseInt(upperHex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    static void copyFormatted(HexEditorActivity host, byte[] data, int format) {
        if (data.length < 64 * 1024) {
            if (HexEditorCellMenuOps.copyToClipboard(host, HexEditorFormatOps.formatBytesAs(data, format))) {
                HexEditorSetupOps.feedback(host, host.getString(R.string.hex_copied_n, data.length));
            }
            return;
        }
        ProgressManager pm = new ProgressManager(host, false)
                .setOperation(R.string.hex_copy)
                .setText(host.getString(R.string.hex_copy))
                .setProgress(0, Math.max(1, data.length))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            String value = null;
            Throwable error = null;
            try {
                value = HexEditorFormatOps.formatBytesAs(data, format,
                        done -> pm.setProgress(done, Math.max(1, data.length)),
                        () -> pm.isCancelling() || host.isDestroyed());
            } catch (Throwable t) {
                error = t;
            }
            final String finalValue = value;
            final Throwable finalError = error;
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (pm.isCancelling() || host.isFinishing() || host.isDestroyed()) return;
                if (finalError != null) {
                    new ErrorUtil(host).showError(finalError instanceof Exception ex ? ex : new RuntimeException(finalError));
                    return;
                }
                if (HexEditorCellMenuOps.copyToClipboard(host, finalValue)) {
                    HexEditorSetupOps.feedback(host, host.getString(R.string.hex_copied_n, data.length));
                }
            });
        });
        pm.bindFuture(future);
    }
}
