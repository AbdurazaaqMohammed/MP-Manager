package io.github.abdurazaaqmohammed.ui.editor.markdown;

import android.app.Activity;
import android.content.Context;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Material 3 chooser dialog shown when tapping a Markdown file:
 * Preview rendered document, Edit in the text editor, or More (Open with).
 */
public final class MarkdownOpeningDialog {

    private MarkdownOpeningDialog() {}

    public static void show(Activity activity,
                            File target,
                            String displayName,
                            Runnable onPreview,
                            Runnable onEdit,
                            Runnable onMore) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || target == null) {
            if (onEdit != null) onEdit.run();
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View root = LayoutInflater.from(dialogContext)
                .inflate(R.layout.dialog_markdown_opening, null, false);

        TextView titleView = root.findViewById(R.id.md_open_title);
        TextView subtitleView = root.findViewById(R.id.md_open_subtitle);
        MaterialCardView previewCard = root.findViewById(R.id.md_open_preview_card);
        MaterialCardView editCard = root.findViewById(R.id.md_open_edit_card);
        View moreBtn = root.findViewById(R.id.md_open_more_btn);
        View cancelBtn = root.findViewById(R.id.md_open_cancel_btn);

        AppFont.applyTo(titleView);
        AppFont.applyTo(subtitleView);
        AppFont.applyTo(root.findViewById(R.id.md_open_preview_title));
        AppFont.applyTo(root.findViewById(R.id.md_open_preview_desc));
        AppFont.applyTo(root.findViewById(R.id.md_open_edit_title));
        AppFont.applyTo(root.findViewById(R.id.md_open_edit_desc));
        if (moreBtn instanceof TextView tv) AppFont.applyTo(tv);
        if (cancelBtn instanceof TextView tv) AppFont.applyTo(tv);

        String name = (displayName == null || displayName.isEmpty()) ? target.getName() : displayName;
        titleView.setText(name);
        File parent = target.getParentFile();
        String parentPath = parent != null ? parent.getAbsolutePath() : "";
        String sizeText = target.isFile() ? Formatter.formatShortFileSize(activity, Math.max(0L, target.length())) : "";
        if (!parentPath.isEmpty() && !sizeText.isEmpty()) {
            subtitleView.setText(parentPath + " · " + sizeText);
        } else if (!parentPath.isEmpty()) {
            subtitleView.setText(parentPath);
        } else {
            subtitleView.setText(sizeText);
        }

        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>();
        AtomicBoolean acted = new AtomicBoolean(false);

        previewCard.setOnClickListener(v -> {
            if (!acted.compareAndSet(false, true)) return;
            AlertDialog d = dialogRef.get();
            if (d != null) d.dismiss();
            if (onPreview != null) onPreview.run();
        });

        editCard.setOnClickListener(v -> {
            if (!acted.compareAndSet(false, true)) return;
            AlertDialog d = dialogRef.get();
            if (d != null) d.dismiss();
            if (onEdit != null) onEdit.run();
        });

        moreBtn.setOnClickListener(v -> {
            if (!acted.compareAndSet(false, true)) return;
            AlertDialog d = dialogRef.get();
            if (d != null) d.dismiss();
            if (onMore != null) onMore.run();
        });

        cancelBtn.setOnClickListener(v -> {
            AlertDialog d = dialogRef.get();
            if (d != null) d.dismiss();
        });

        AlertDialog dialog = DialogUtil.showHorizontal(builder.setView(root));
        dialogRef.set(dialog);
    }
}
