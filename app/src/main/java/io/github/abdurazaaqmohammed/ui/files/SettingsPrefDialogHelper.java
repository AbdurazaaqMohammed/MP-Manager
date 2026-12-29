package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Filter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Builds the settings preference dialogs and the pack list rows.
 * The feature controller keeps the callbacks and the chrome pass.
 */
public final class SettingsPrefDialogHelper {

    private SettingsPrefDialogHelper() {
    }

    /**
     * Builds the custom date pattern dialog. The positive button hands the
     * entered text to {@code onSave}. The caller applies the dialog chrome.
     */
    public static AlertDialog buildDatePatternDialog(Context activity, String initialPattern,
                                                     Consumer<String> onSave) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int padH = UiButtons.dimen(dialogContext, R.dimen.mp_space_lg);
        int padT = UiButtons.dimen(dialogContext, R.dimen.mp_space_sm);
        container.setPaddingRelative(padH, padT, padH, 0);
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.date_format), "yyyy-MM-dd HH:mm", false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) {
            input.setSingleLine(true);
            input.setText(initialPattern);
        }
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return DialogUtil.showHorizontal(builder
                .setTitle(R.string.date_format)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    String value = input != null && input.getText() != null
                            ? input.getText().toString() : "";
                    onSave.accept(value);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows one items-list dialog with a cancel button. */
    public static AlertDialog buildItemsDialog(Context activity, int titleRes,
                                               CharSequence[] options,
                                               DialogInterface.OnClickListener listener) {
        return DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(titleRes)
                .setItems(options, listener)
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows one single-choice dialog. The caller applies the dialog chrome. */
    public static AlertDialog buildSingleChoiceDialog(Context activity, CharSequence title,
                                                      CharSequence[] options, int checked,
                                                      DialogInterface.OnClickListener listener) {
        return BaseDialog.builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(options, checked, listener)
                .show();
    }

    /** Shows one title-plus-message confirm dialog with a cancel button. */
    public static AlertDialog buildConfirmDialog(Context activity, CharSequence title,
                                                 CharSequence message, CharSequence confirmLabel,
                                                 Runnable onConfirm) {
        return DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(confirmLabel, (d2, w2) -> onConfirm.run())
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows the pack delete confirmation and runs {@code onConfirm} on the IO pool. */
    public static void confirmDeletePack(Context activity, String name, long size,
                                         Runnable onConfirm) {
        String sizeText = android.text.format.Formatter.formatShortFileSize(activity, Math.max(0L, size));
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.packs_delete)
                .setMessage(activity.getString(R.string.packs_delete_confirm, name, sizeText))
                .setPositiveButton(R.string.packs_delete, (d, w) -> AppExecutors.io().execute(onConfirm))
                .setNegativeButton(android.R.string.cancel, null));
        // Keep fonts consistent with the rest of the app.
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    /** Builds one pack section header row with a divider. */
    public static View buildPackHeaderView(Context activity, String name, int padV) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int topPad = UiButtons.dp(activity, 10);
        wrap.setPadding(0, topPad, 0, padV);

        View divider = new View(activity);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiButtons.dp(activity, 1)));
        divLp.bottomMargin = UiButtons.dp(activity, 8);
        divider.setLayoutParams(divLp);
        android.util.TypedValue tv = new android.util.TypedValue();
        int dividerColor = activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOutlineVariant, tv, true) ? tv.data : 0x33888888;
        divider.setBackgroundColor(dividerColor);
        wrap.addView(divider);

        TextView title = new TextView(activity);
        title.setText(name);
        title.setTextAppearance(R.style.TextAppearance_MPManager_TitleSmall);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        AppFont.applyTo(title);
        int headerPadH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        title.setPaddingRelative(headerPadH, 0, headerPadH, 0);
        wrap.addView(title);
        return wrap;
    }

    /** Builds one pack row with the status line and the action button. */
    public static View buildPackRowView(Context activity, String name, String description,
                                        boolean installed, long size, long downloadSize, int padV,
                                        Runnable downloadAction, Runnable deleteAction) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, padV, 0, padV);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int rowPadV = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        top.setPaddingRelative(padH, rowPadV, padH, rowPadV);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(textLp);

        TextView nameView = new TextView(activity);
        nameView.setText(name);
        nameView.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
        nameView.setTextColor(MaterialColors.getColor(nameView,
                com.google.android.material.R.attr.colorOnSurface, 0));
        AppFont.applyTo(nameView);
        textCol.addView(nameView);

        TextView status = new TextView(activity);
        String statusText;
        if (installed) {
            statusText = activity.getString(R.string.packs_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, size));
        } else if (downloadSize > 0L) {
            statusText = activity.getString(R.string.packs_not_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, downloadSize));
        } else {
            statusText = activity.getString(R.string.packs_not_installed);
        }
        if (description != null && !description.isEmpty()) {
            statusText = statusText + " - " + description;
        }
        status.setText(statusText);
        status.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(status);
        textCol.addView(status);

        top.addView(textCol);

        com.google.android.material.button.MaterialButton actionBtn = UiButtons.create(activity,
                installed ? R.string.packs_delete : R.string.packs_download,
                installed ? UiButtons.Variant.OUTLINED : UiButtons.Variant.TONAL);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMarginStart(UiButtons.dp(activity, 8));
        actionBtn.setLayoutParams(btnLp);
        actionBtn.setOnClickListener(v -> {
            if (installed) {
                deleteAction.run();
            } else {
                downloadAction.run();
            }
        });
        top.addView(actionBtn);

        wrap.addView(top);
        return wrap;
    }

    /**
     * Exposed-dropdown adapter that never filters. A plain
     * {@link ArrayAdapter} filters its list by the current text, so once e.g.
     * "System default" is selected, tapping the field only offers that one
     * matching entry and the other languages vanish. These dropdowns are
     * pick-one lists, not search fields, so all items must always show.
     */
    public static ArrayAdapter<String> dropdownAdapter(Context activity, List<String> items) {
        List<String> all = new ArrayList<>(items);
        return new ArrayAdapter<>(activity,
                R.layout.dropdownitem, new ArrayList<>(all)) {
            @Override
            public Filter getFilter() {
                return new Filter() {
                    @Override
                    protected FilterResults performFiltering(CharSequence constraint) {
                        FilterResults r = new FilterResults();
                        r.values = new ArrayList<>(all);
                        r.count = all.size();
                        return r;
                    }

                    @Override
                    @SuppressWarnings("unchecked")
                    protected void publishResults(CharSequence constraint, FilterResults results) {
                        clear();
                        if (results != null && results.values instanceof List) {
                            for (Object o : (List<?>) results.values) add((String) o);
                        }
                        notifyDataSetChanged();
                    }
                };
            }
        };
    }
}
