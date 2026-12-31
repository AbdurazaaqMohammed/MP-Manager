package io.github.abdurazaaqmohammed.ui.webpreview.integration;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.FileTypeResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;

import android.app.Activity;
import android.content.Context;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Native-style Material 3 smart file-opening dialog presenting clear Preview vs Standard Open
 * choices for HTML files, folders containing web projects, and ZIP archives containing web projects.
 */
public final class WebPreviewOpeningDialog {

    private WebPreviewOpeningDialog() {}

    public static void show(Activity activity,
                            File target,
                            WebPreviewEligibilityChecker.EligibilityResult eligibility,
                            Consumer<String> onPreviewSelected,
                            Runnable onStandardOpenSelected) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || target == null || target.isDirectory()
                || eligibility == null || !eligibility.eligible
                || eligibility.kind == FileTypeResolver.FileKind.FOLDER) {
            if (onStandardOpenSelected != null) onStandardOpenSelected.run();
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View root = LayoutInflater.from(dialogContext)
                .inflate(R.layout.dialog_web_preview_opening, null, false);
        ImageView itemIcon = root.findViewById(R.id.wp_open_item_icon);
        TextView itemTitle = root.findViewById(R.id.wp_open_item_title);
        TextView itemSubtitle = root.findViewById(R.id.wp_open_item_subtitle);
        ImageButton infoBtn = root.findViewById(R.id.wp_open_info_btn);

        MaterialCardView warningCard = root.findViewById(R.id.wp_open_warning_card);
        TextView warningText = root.findViewById(R.id.wp_open_warning_text);

        MaterialCardView primaryCard = root.findViewById(R.id.wp_open_primary_card);
        ImageView primaryIcon = root.findViewById(R.id.wp_open_primary_icon);
        TextView primaryTitle = root.findViewById(R.id.wp_open_primary_title);
        TextView primaryDesc = root.findViewById(R.id.wp_open_primary_desc);

        MaterialCardView secondaryCard = root.findViewById(R.id.wp_open_secondary_card);
        ImageView secondaryIcon = root.findViewById(R.id.wp_open_secondary_icon);
        TextView secondaryTitle = root.findViewById(R.id.wp_open_secondary_title);
        TextView secondaryDesc = root.findViewById(R.id.wp_open_secondary_desc);

        View cancelBtn = root.findViewById(R.id.wp_open_cancel_btn);

        AppFont.applyTo(itemTitle);
        AppFont.applyTo(itemSubtitle);
        AppFont.applyTo(warningText);
        AppFont.applyTo(primaryTitle);
        AppFont.applyTo(primaryDesc);
        AppFont.applyTo(secondaryTitle);
        AppFont.applyTo(secondaryDesc);
        if (cancelBtn instanceof TextView cancelText) AppFont.applyTo(cancelText);

        itemTitle.setText(target.getName());
        FileTypeResolver.SubtitlePlan subtitlePlan =
                FileTypeResolver.subtitlePlan(target, eligibility.kind);
        String sizeText = Formatter.formatShortFileSize(activity, subtitlePlan.sizeBytes());
        itemSubtitle.setText(subtitlePlan.stringRes() == 0
                ? sizeText
                : activity.getString(subtitlePlan.stringRes(), sizeText));

        switch (eligibility.kind) {
            case FOLDER -> {
                itemIcon.setImageResource(R.drawable.folder_24px);
                primaryIcon.setImageResource(R.drawable.ic_web_browser_code_24);
                primaryTitle.setText(R.string.wp_open_choice_preview_web);
                primaryDesc.setText(R.string.wp_open_choice_preview_folder_desc);

                secondaryIcon.setImageResource(R.drawable.folder_24px);
                secondaryTitle.setText(R.string.wp_open_choice_open_folder);
                secondaryDesc.setText(R.string.wp_open_choice_open_folder_desc);
            }
            case ZIP_ARCHIVE -> {
                itemIcon.setImageResource(R.drawable.baseline_folder_zip_24);
                primaryIcon.setImageResource(R.drawable.ic_web_browser_code_24);
                primaryTitle.setText(R.string.wp_open_choice_preview_web);
                primaryDesc.setText(R.string.wp_open_choice_preview_zip_desc);

                secondaryIcon.setImageResource(R.drawable.baseline_folder_zip_24);
                secondaryTitle.setText(R.string.wp_open_choice_open_zip);
                secondaryDesc.setText(R.string.wp_open_choice_open_zip_desc);
            }
            default -> {
                itemIcon.setImageResource(R.drawable.ic_web_browser_code_24);
                primaryIcon.setImageResource(R.drawable.ic_web_browser_code_24);
                primaryTitle.setText(R.string.wp_open_choice_preview_code);
                primaryDesc.setText(R.string.wp_open_choice_preview_code_desc);

                secondaryIcon.setImageResource(R.drawable.baseline_open_in_new_24);
                secondaryTitle.setText(R.string.wp_open_choice_open_file);
                secondaryDesc.setText(R.string.wp_open_choice_open_file_desc);
            }
        }

        if (eligibility.incompleteProject && eligibility.report != null) {
            String warnMsg = WebPreviewEligibilityChecker.buildWarningMessage(activity, eligibility.report);
            if (!warnMsg.isEmpty()) {
                warningText.setText(warnMsg);
                warningCard.setVisibility(View.VISIBLE);
            } else {
                warningCard.setVisibility(View.GONE);
            }
        } else {
            warningCard.setVisibility(View.GONE);
        }

        AtomicReference<AlertDialog> dialogRef = new AtomicReference<>();
        AtomicBoolean acted = new AtomicBoolean(false);

        primaryCard.setOnClickListener(v -> {
            if (!acted.compareAndSet(false, true)) return;
            if (dialogRef.get() != null) dialogRef.get().dismiss();
            if (onPreviewSelected != null) {
                String entry = eligibility.report != null ? eligibility.report.selectedEntry : null;
                onPreviewSelected.accept(entry);
            }
        });

        secondaryCard.setOnClickListener(v -> {
            if (!acted.compareAndSet(false, true)) return;
            if (dialogRef.get() != null) dialogRef.get().dismiss();
            if (onStandardOpenSelected != null) {
                onStandardOpenSelected.run();
            }
        });

        cancelBtn.setOnClickListener(v -> {
            if (dialogRef.get() != null) dialogRef.get().dismiss();
        });

        if (eligibility.report != null) {
            infoBtn.setVisibility(View.VISIBLE);
            infoBtn.setOnClickListener(v -> WebPreviewUiHelper.showProjectStructureDialog(
                    activity, eligibility.report, chosenEntry -> {
                        if (!acted.compareAndSet(false, true)) return;
                        if (dialogRef.get() != null) dialogRef.get().dismiss();
                        if (onPreviewSelected != null) {
                            onPreviewSelected.accept(chosenEntry);
                        }
                    }));
        } else {
            infoBtn.setVisibility(View.GONE);
        }

        dialogRef.set(DialogUtil.showStyled(builder.setView(root)));
    }
}
