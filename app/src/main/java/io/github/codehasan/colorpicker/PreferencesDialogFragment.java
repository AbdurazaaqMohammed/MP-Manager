package io.github.codehasan.colorpicker;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceFragmentCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.i18n.TranslationViews;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

public class PreferencesDialogFragment extends DialogFragment {

    private static final String TAG_PREFERENCES = "color_picker_preferences";

    @NonNull
    @Override
    public AlertDialog onCreateDialog(Bundle savedInstanceState) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireActivity());
        View view = LayoutInflater.from(builder.getContext()).inflate(R.layout.color_picker_settings, null);
        return builder
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setView(view)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof AlertDialog alertDialog) {
            DialogUtil.keepButtonsHorizontal(alertDialog);
            // Inflated dialog title/message/buttons bypass the activity inflater's
            // app-font factory, so apply it explicitly. No-op without a custom font.
            AppFont.applyTo(alertDialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(alertDialog.findViewById(android.R.id.message));
            AppFont.applyTo(alertDialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(alertDialog.getButton(AlertDialog.BUTTON_NEGATIVE));
            AppFont.applyTo(alertDialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        }
        if (isAdded() && getDialog() != null && getDialog().findViewById(R.id.fcv) != null
                && getChildFragmentManager().findFragmentByTag(TAG_PREFERENCES) == null) {
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.fcv, new PreferencesFragment(), TAG_PREFERENCES)
                    .commit();
        }
    }

    public static class PreferencesFragment extends PreferenceFragmentCompat {
        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            setPreferencesFromResource(R.xml.color_picker_preferences, rootKey);
            TranslationViews.translatePreferences(getPreferenceScreen(), requireContext().getResources());
        }
    }
}
