package io.github.abdurazaaqmohammed.ui.viewer;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

final class ImageCropDialogHelper {

    private final ImageEditActivity activity;

    ImageCropDialogHelper(ImageEditActivity activity) {
        this.activity = activity;
    }

    void showCustomAspectDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        int pad = activity.dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout wField = MpFields.outlinedText(dialogContext, "W", null, false);
        EditText wInput = wField.getEditText();
        wInput.setText("3");
        wInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AppFont.applyTo(wInput);
        root.addView(wField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView colon = new TextView(dialogContext);
        colon.setText(" : ");
        colon.setTextSize(16);
        AppFont.applyTo(colon);
        root.addView(colon);
        TextInputLayout hField = MpFields.outlinedText(dialogContext, "H", null, false);
        EditText hInput = hField.getEditText();
        hInput.setText("2");
        hInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        AppFont.applyTo(hInput);
        root.addView(hField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AlertDialog aspectDialog = DialogUtil.showHorizontal(builder
                .setTitle(activity.getString(R.string.img_aspect))
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        float fw = Float.parseFloat(wInput.getText().toString().trim());
                        float fh = Float.parseFloat(hInput.getText().toString().trim());
                        if (fw <= 0 || fh <= 0) {
                            activity.showError(activity.getString(R.string.img_above_zero));
                            return;
                        }
                        activity.aspect = fw / fh;
                        activity.overlay.setAspectRatio(activity.aspect);
                        activity.resetCropToFull();
                        activity.updateInfo();
                    } catch (NumberFormatException e) {
                        activity.showError(activity.getString(R.string.img_enter_numbers));
                    }
                }));
        activity.applyChrome(aspectDialog);
    }

    void showDateTimePicker(EditText targetInput, SimpleDateFormat sdf) {
        long current = activity.parseDateTime(targetInput.getText() != null ? targetInput.getText().toString().trim() : "");
        if (current <= 0) current = System.currentTimeMillis();

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(current);
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);

        new DatePickerDialog(activity, (dp, y, m, d) ->
                new TimePickerDialog(activity, (tp, h, min) -> {
                    Calendar res = Calendar.getInstance();
                    res.set(y, m, d, h, min, 0);
                    targetInput.setText(sdf.format(new Date(res.getTimeInMillis())));
                }, hour, minute, true).show(), year, month, day).show();
    }

    void chooseCropMode(Runnable lossless, Runnable precise) {
        String mode = ServiceLocator.get().uiStore().open(activity.PREFS_EDITOR)
                .getString(activity.PREF_JPEG_CROP_MODE, activity.CROP_MODE_ASK);
        if (activity.CROP_MODE_LOSSLESS.equals(mode)) {
            lossless.run();
            return;
        }
        if (activity.CROP_MODE_PRECISE.equals(mode)) {
            precise.run();
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = activity.dp(16);
        root.setPadding(pad, pad / 2, pad, 0);
        TextView message = new TextView(dialogContext);
        message.setText(R.string.img_crop_msg);
        message.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        message.setTextColor(MaterialColors.getColor(message,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(message);
        root.addView(message);
        CheckBox remember = MpFields.checkBox(dialogContext,
                activity.getString(R.string.img_crop_remember), false, null);
        root.addView(remember);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.img_crop_quality)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.img_precise_crop, (d, w) -> {
                    if (remember.isChecked()) activity.saveCropMode(activity.CROP_MODE_PRECISE);
                    precise.run();
                })
                .setPositiveButton(R.string.img_lossless, (d, w) -> {
                    if (remember.isChecked()) activity.saveCropMode(activity.CROP_MODE_LOSSLESS);
                    lossless.run();
                }));
        activity.applyChrome(dialog);
    }
}