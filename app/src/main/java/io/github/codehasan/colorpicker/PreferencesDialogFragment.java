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

public class PreferencesDialogFragment extends DialogFragment {

    private static final String TAG_PREFERENCES = "color_picker_preferences";

    @NonNull
    @Override
    public AlertDialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireActivity()).inflate(R.layout.color_picker_settings, null);
        return new MaterialAlertDialogBuilder(requireActivity())
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setView(view)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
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
        }
    }
}
