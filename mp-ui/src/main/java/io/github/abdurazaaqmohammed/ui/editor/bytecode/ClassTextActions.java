package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Shared text actions for both class views; large text never enters an Intent. */
final class ClassTextActions {
    static final int MAX_CLIPBOARD_CHARS = 65_536;

    private ClassTextActions() {}

    static String clipboardText(String text) {
        int end = Math.min(text.length(), MAX_CLIPBOARD_CHARS);
        if (end < text.length() && end > 0 && Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) end--;
        return text.substring(0, end);
    }

    static void copy(BaseActivity activity, String label, String text) {
        try {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) throw new IllegalStateException("Clipboard unavailable");
            String clipped = clipboardText(text);
            clipboard.setPrimaryClip(ClipData.newPlainText(label, clipped));
            if (clipped.length() < text.length()) {
                MpFeedback.show(activity, activity.getString(R.string.jasm_clipboard_truncated), null);
            }
        } catch (RuntimeException e) {
            failure(activity, e);
        }
    }

    static Intent shareIntent(Context context, File file, String label) {
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
        Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newUri(context.getContentResolver(), label, uri));
        return intent;
    }

    static void share(BaseActivity activity, String label, String text) {
        AppExecutors.io().execute(() -> {
            File output = null;
            try {
                File dir = new File(activity.getCacheDir(), "class-listings");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create share directory");
                output = File.createTempFile("listing-", ".txt", dir);
                Files.write(output.toPath(), text.getBytes(StandardCharsets.UTF_8));
                File ready = output;
                // The granted file must outlive this activity/the chooser.
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    try {
                        activity.startActivity(Intent.createChooser(shareIntent(activity, ready, label), label));
                    } catch (RuntimeException e) {
                        ready.delete();
                        failure(activity, e);
                    }
                });
            } catch (IOException | RuntimeException e) {
                if (output != null) output.delete();
                AppExecutors.runOnUiIfAlive(activity, () -> failure(activity, e));
            }
        });
    }

    /** Section header row shared by the class edit activities. */
    static void addListHeader(Activity activity, LinearLayout list, String text, boolean primaryColor) {
        TextView header = new TextView(activity);
        header.setText(text);
        header.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        header.setTextColor(MaterialColors.getColor(header,
                primaryColor ? com.google.android.material.R.attr.colorPrimary
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
        int pad = dp(activity, 16);
        header.setPadding(pad, dp(activity, 14), pad, dp(activity, 4));
        AppFont.applyTo(header);
        list.addView(header);
    }

    /** Plain message row shared by the class edit activities. */
    static void addListMessage(Activity activity, LinearLayout list, String text, boolean selectable) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(MaterialColors.getColor(view,
                com.google.android.material.R.attr.colorOnSurface));
        int pad = dp(activity, 16);
        view.setPadding(pad, pad, pad, pad);
        view.setTextIsSelectable(selectable);
        AppFont.applyTo(view);
        list.addView(view);
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static void failure(BaseActivity activity, Exception e) {
        MpFeedback.show(activity, activity.getString(R.string.jasm_text_action_failed,
                Exceptions.briefMessage(e)), null);
    }
}
