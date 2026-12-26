package io.github.abdurazaaqmohammed.feature.apk;


import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * AAPT2 optimize dialog: scans the APK once, offers profiles and multi-select
 * dropdowns for only the specs that exist in that APK, and downloads the AAPT2
 * binary on first use.
 */
final class Aapt2OptimizeDialog {
    private Aapt2OptimizeDialog() {
    }

    static void show(MainActivity activity, UIHelper uiHelper, File input) {
        ProgressManager pm = new ProgressManager(activity, true)
                .setCancellable(true)
                .setOperation(activity.getString(R.string.aapt2_optimize))
                .setFile(input.getName())
                .setText(activity.getString(R.string.aapt2_scanning))
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                Aapt2ApkSpecs.Specs specs = Aapt2ApkSpecs.scan(input);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                activity.handler.post(() -> {
                    if (pm.isCancelling() || activity.isFinishing() || activity.isDestroyed()) return;
                    showDialog(activity, uiHelper, input, specs);
                });
            } catch (Throwable e) {
                if (TransferCancelledException.isCancellation(e)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                activity.handler.post(() -> new ErrorUtil(activity).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void showDialog(MainActivity activity, UIHelper uiHelper, File input,
                                   Aapt2ApkSpecs.Specs specs) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.dialog_aapt2_optimize, null);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        Aapt2ProfileManager profiles = new Aapt2ProfileManager(activity);
        CheckBox sign = view.findViewById(R.id.aapt2_autosign);
        sign.setChecked(prefs.getBoolean("autosign", true));
        sign.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean("autosign", checked).apply());
        view.findViewById(R.id.aapt2_sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());
        setupFields(activity, view, profiles, specs);

        AlertDialog dialog = builder
                .setTitle(R.string.aapt2_optimize)
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.opt, null)
                .create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.setOnShowListener(ignored -> {
            DialogUtil.keepButtonsHorizontal(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    final Aapt2Optimizer.Options options;
                    try {
                        options = new Aapt2Optimizer.Options(selected(view, R.id.aapt2_densities),
                                selected(view, R.id.aapt2_configurations), selected(view, R.id.aapt2_abis),
                                text(view, R.id.aapt2_min_sdk), text(view, R.id.aapt2_target_sdk));
                    } catch (IllegalArgumentException e) {
                        feedback(activity, e.getMessage());
                        return;
                    }
                    Aapt2Profile current = currentProfile(view);
                    profiles.setLastUsed(current);
                    List<String> missing = new ArrayList<>();
                    missing.addAll(specs.missing(Aapt2ApkSpecs.split(options.densities), specs.densities));
                    missing.addAll(specs.missing(Aapt2ApkSpecs.split(options.configurations), specs.languages));
                    missing.addAll(specs.missing(options.abis, specs.abis));
                    if (!missing.isEmpty()) {
                        AlertDialog mismatch = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                                .setTitle(R.string.aapt2_profile_mismatch_title)
                                .setMessage(activity.getString(R.string.aapt2_profile_mismatch,
                                        TextUtils.join(", ", dedupe(missing))))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                    dialog.dismiss();
                                    ensureBinaryThenStart(activity, input, options, sign.isChecked());
                                }));
                        applyChrome(mismatch);
                        return;
                    }
                    dialog.dismiss();
                    ensureBinaryThenStart(activity, input, options, sign.isChecked());
                });
        });
        dialog.show();
        applyChrome(dialog);
    }

    private static void setupFields(MainActivity activity, View view,
                                    Aapt2ProfileManager profiles, Aapt2ApkSpecs.Specs specs) {
        view.setTag(R.id.aapt2_specs_tag, specs);
        setupMultiSelect(activity, view, R.id.aapt2_densities, R.id.aapt2_densities_layout,
                R.string.aapt2_densities,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.densities)));
        setupMultiSelect(activity, view, R.id.aapt2_configurations, R.id.aapt2_configurations_layout,
                R.string.aapt2_configurations,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.languages)));
        setupMultiSelect(activity, view, R.id.aapt2_abis, R.id.aapt2_abis_layout,
                R.string.aapt2_abis,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.abis)));

        List<Aapt2Profile> list = profiles.getProfiles();
        MaterialAutoCompleteTextView profileField = view.findViewById(R.id.aapt2_profile);
        ArrayAdapter<String> profileAdapter = new ArrayAdapter<>(view.getContext(),
                R.layout.dropdownitem, profileNames(list));
        profileField.setAdapter(profileAdapter);
        profileField.setKeyListener(null);
        profileField.setOnItemClickListener((parent, itemView, position, id) -> {
            if (position < 0 || position >= profiles.getProfiles().size()) return;
            applyProfile(profiles.getProfile(position), view, specs);
            profiles.setLastSelectedIndex(position);
        });
        profileField.setOnClickListener(v -> profileField.showDropDown());

        int selected = Math.max(0, Math.min(profiles.lastSelectedIndex(), list.size() - 1));
        Aapt2Profile lastUsed = profiles.getLastUsed();
        int lastMatch = -1;
        if (lastUsed != null) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).sameValues(lastUsed)) {
                    lastMatch = i;
                    break;
                }
            }
        }
        if (lastMatch >= 0) {
            selected = lastMatch;
            profileField.setText(profileAdapter.getItem(selected), false);
            applyProfile(list.get(selected), view, specs);
        } else if (lastUsed != null) {
            // Restore the exact values from the previous run even when they
            // were never saved as a named profile.
            String name = lastUsed.getName();
            if (TextUtils.isEmpty(name)) name = activity.getString(R.string.aapt2_profile_last_used);
            profileField.setText(name, false);
            applyProfile(lastUsed, view, specs);
        } else {
            profileField.setText(profileAdapter.getItem(selected), false);
            applyProfile(list.get(selected), view, specs);
        }

        view.findViewById(R.id.aapt2_manage_profiles).setOnClickListener(v ->
                showProfileManager(activity, profiles, view, profileAdapter, specs));
    }

    private static void setupMultiSelect(MainActivity activity, View view, int fieldId, int layoutId,
                                         int titleId, Aapt2MultiSelectAdapter adapter) {
        TextInputEditText field = view.findViewById(fieldId);
        TextInputLayout layout = view.findViewById(layoutId);
        field.setTag(adapter);
        field.setText("");
        View.OnClickListener open = v -> showChooser(activity, field, adapter, titleId);
        field.setOnClickListener(open);
        layout.setOnClickListener(open);
        layout.setEndIconOnClickListener(open);
        if (adapter.getCount() == 0) {
            field.setText(activity.getString(R.string.aapt2_none_in_apk));
            layout.setEnabled(false);
        }
    }

    /**
     * A dialog keeps its scroll position while items are toggled, unlike the
     * exposed dropdown which re-opens after every selection.
     */
    private static void showChooser(MainActivity activity, TextInputEditText field,
                                    Aapt2MultiSelectAdapter adapter, int titleId) {
        List<String> values = adapter.getItems();
        if (values.isEmpty()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        // A custom ListView keeps the dialog open on every row tap, unlike the
        // built-in item lists that dismiss themselves and reset the scroll.
        Aapt2MultiSelectAdapter chooser = new Aapt2MultiSelectAdapter(dialogContext, values);
        chooser.setSelected(adapter.getSelected());
        ListView list = new ListView(dialogContext);
        list.setAdapter(chooser);
        list.setDivider(null);
        View content = UiButtons.wrapWithMultiChoiceHeader(
                dialogContext,
                list,
                chooser.getSelected().size(),
                values.size(),
                activity.getString(allSelected(chooser) ? R.string.aapt2_clear_all : R.string.aapt2_select_all),
                v -> {
                    boolean all = allSelected(chooser);
                    chooser.setSelected(all ? new ArrayList<>() : chooser.getItems());
                    UiButtons.MultiChoiceHeader header = (UiButtons.MultiChoiceHeader) ((View) v.getParent().getParent()).getTag();
                    if (header != null) {
                        header.updateCount(chooser.getSelected().size(), values.size());
                        updateSelectAllLabel(header.actionButton, chooser);
                    }
                });
        UiButtons.MultiChoiceHeader header = (UiButtons.MultiChoiceHeader) content.getTag();
        list.setOnItemClickListener((parent, row, position, id) -> {
            chooser.toggleAt(position);
            header.updateCount(chooser.getSelected().size(), values.size());
            updateSelectAllLabel(header.actionButton, chooser);
        });
        AlertDialog dialog = builder
                .setTitle(titleId)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        dialog.setOnShowListener(ignored -> {
            DialogUtil.keepButtonsHorizontal(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                adapter.setSelected(chooser.getSelected());
                field.setText(adapter.getValue());
                dialog.dismiss();
            });
        });
        dialog.show();
        applyChrome(dialog);
    }

    private static boolean allSelected(Aapt2MultiSelectAdapter adapter) {
        return adapter.getCount() > 0 && adapter.getSelected().size() == adapter.getCount();
    }

    private static void updateSelectAllLabel(Button button, Aapt2MultiSelectAdapter adapter) {
        button.setText(allSelected(adapter) ? R.string.aapt2_clear_all : R.string.aapt2_select_all);
    }

    private static void applyProfile(Aapt2Profile profile, View view, Aapt2ApkSpecs.Specs specs) {
        if (profile == null) return;
        List<String> missing = new ArrayList<>();
        Aapt2Profile resolved = profile.isDeviceDefault()
                ? resolveDeviceProfile(profile, specs, missing) : profile;
        String densities = filterValues(specs, specs.densities, resolved.getDensities(), missing);
        String languages = filterValues(specs, specs.languages, resolved.getConfigurations(), missing);
        String abis = filterValues(specs, specs.abis, resolved.getAbis(), missing);

        setMulti(view, R.id.aapt2_densities, densities);
        setMulti(view, R.id.aapt2_configurations, languages);
        setMulti(view, R.id.aapt2_abis, abis);
        ((TextInputEditText) view.findViewById(R.id.aapt2_min_sdk)).setText(resolved.getMinSdk());
        ((TextInputEditText) view.findViewById(R.id.aapt2_target_sdk)).setText(resolved.getTargetSdk());
        showWarning(view, missing);
    }

    /** Adapts the "this device" profile to what the APK actually contains. */
    private static Aapt2Profile resolveDeviceProfile(Aapt2Profile profile,
                                                     Aapt2ApkSpecs.Specs specs,
                                                     List<String> missing) {
        String density = profile.getDensities();
        if (!density.isEmpty() && !specs.containsIgnoreCase(specs.densities, density)) {
            missing.add(density);
            density = "";
        }
        String language = profile.getConfigurations();
        if (!language.isEmpty() && !specs.containsIgnoreCase(specs.languages, language)) {
            String base = baseLanguage(language);
            List<String> variants = new ArrayList<>();
            for (String candidate : specs.languages) {
                if (baseLanguage(candidate).equalsIgnoreCase(base)) variants.add(candidate);
            }
            if (variants.isEmpty()) {
                missing.add(language);
                language = "";
            } else {
                language = TextUtils.join(",", variants);
            }
        }
        String abi = profile.getAbis();
        if (!abi.isEmpty() && !specs.containsIgnoreCase(specs.abis, abi)) {
            // Never pick another ABI here: that would make the result unusable
            // on this device. Keeping all ABIs is the safe fallback.
            missing.add(abi);
            abi = "";
        }
        return new Aapt2Profile(profile.getName(), density, language, abi,
                profile.getMinSdk(), profile.getTargetSdk(), true);
    }

    private static String filterValues(Aapt2ApkSpecs.Specs specs, Set<String> available,
                                       String csv, List<String> missing) {
        List<String> kept = new ArrayList<>();
        for (String value : Aapt2ApkSpecs.split(csv)) {
            if (specs.containsIgnoreCase(available, value)) kept.add(value);
            else missing.add(value);
        }
        return TextUtils.join(",", kept);
    }

    private static String baseLanguage(String qualifier) {
        if (qualifier.startsWith("b+")) {
            String[] parts = qualifier.split("\\+");
            return parts.length > 1 ? parts[1] : qualifier;
        }
        int dash = qualifier.indexOf("-r");
        return dash > 0 ? qualifier.substring(0, dash) : qualifier;
    }

    private static void showWarning(View view, List<String> missing) {
        View warning = view.findViewById(R.id.aapt2_profile_warning);
        List<String> values = dedupe(missing);
        if (values.isEmpty()) {
            warning.setVisibility(View.GONE);
            return;
        }
        ((android.widget.TextView) warning).setText(view.getContext().getString(
                R.string.aapt2_profile_warning, TextUtils.join(", ", values)));
        warning.setVisibility(View.VISIBLE);
    }

    private static List<String> dedupe(List<String> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private static void setMulti(View view, int fieldId, String values) {
        View field = view.findViewById(fieldId);
        if (!(field.getTag() instanceof Aapt2MultiSelectAdapter)) return;
        Aapt2MultiSelectAdapter multi = (Aapt2MultiSelectAdapter) field.getTag();
        multi.setSelected(Aapt2ApkSpecs.split(values));
        ((TextInputEditText) field).setText(multi.getCount() == 0
                ? view.getContext().getString(R.string.aapt2_none_in_apk)
                : multi.getValue());
    }

    private static List<String> profileNames(List<Aapt2Profile> profiles) {
        List<String> names = new ArrayList<>();
        for (Aapt2Profile profile : profiles) {
            String name = profile.getName();
            names.add(TextUtils.isEmpty(name) ? "" : name);
        }
        return names;
    }

    private static Aapt2Profile currentProfile(View view) {
        return new Aapt2Profile(text(view, R.id.aapt2_profile),
                selected(view, R.id.aapt2_densities), selected(view, R.id.aapt2_configurations),
                selected(view, R.id.aapt2_abis), text(view, R.id.aapt2_min_sdk),
                text(view, R.id.aapt2_target_sdk), false);
    }

    private static void showProfileManager(MainActivity activity, Aapt2ProfileManager manager,
                                           View view, ArrayAdapter<String> profileAdapter,
                                           Aapt2ApkSpecs.Specs specs) {
        List<Aapt2Profile> profiles = manager.getProfiles();
        CharSequence[] names = profileNames(profiles).toArray(new String[0]);
        AlertDialog managerDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.aapt2_profile_manage)
                .setItems(names, (dialog, which) -> {
                    dialog.dismiss();
                    Aapt2Profile profile = manager.getProfile(which);
                    if (profile == null) return;
                    applyProfile(profile, view, specs);
                    if (profile.isDeviceDefault()) {
                        ((MaterialAutoCompleteTextView) view.findViewById(R.id.aapt2_profile))
                                .setText(profile.getName(), false);
                        manager.setLastSelectedIndex(which);
                        return;
                    }
                    showEditProfile(activity, manager, view, profileAdapter, which, specs);
                })
                .setNeutralButton(R.string.aapt2_profile_add, (d, w) ->
                        showEditProfile(activity, manager, view, profileAdapter, -1, specs))
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(managerDialog);
    }

    private static void showEditProfile(MainActivity activity, Aapt2ProfileManager manager,
                                        View view, ArrayAdapter<String> profileAdapter,
                                        int index, Aapt2ApkSpecs.Specs specs) {
        Aapt2Profile existing = index >= 0 ? manager.getProfile(index) : null;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View edit = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.dialog_aapt2_profile_edit, null);
        EditText name = edit.findViewById(R.id.aapt2_profile_name);
        AppFont.applyTo(name);
        name.setText(existing != null ? existing.getName()
                : activity.getString(R.string.aapt2_profile_last_used));

        builder.setTitle(index >= 0 ? R.string.aapt2_profile_edit : R.string.aapt2_profile_add)
                .setView(KeyboardUtil.boundedScroll(builder.getContext(), edit))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    Aapt2Profile profile = currentProfile(view);
                    String nameValue = name.getText().toString().trim();
                    if (nameValue.isEmpty()) nameValue = activity.getString(R.string.aapt2_profile_last_used);
                    profile.setName(nameValue);
                    int selected;
                    if (index < 0) {
                        manager.add(profile);
                        selected = manager.getProfiles().size() - 1;
                    } else {
                        manager.update(index, profile);
                        selected = index;
                    }
                    refreshProfiles(activity, manager, view, profileAdapter, selected, specs);
                    feedback(activity, activity.getString(R.string.aapt2_profile_saved));
                });
        if (existing != null && !existing.isDeviceDefault()) {
            builder.setNeutralButton(R.string.aapt2_profile_delete, (d, w) -> {
                AlertDialog deleteDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setMessage(activity.getString(R.string.aapt2_profile_delete_confirm,
                                existing.getName()))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok, (dd, ww) -> {
                            manager.delete(index);
                            refreshProfiles(activity, manager, view, profileAdapter, 0, specs);
                        }));
                applyChrome(deleteDialog);
            });
        }
        AlertDialog editDialog = builder.show();
        KeyboardUtil.resizeForIme(editDialog);
        DialogUtil.keepButtonsHorizontal(editDialog);
        applyChrome(editDialog);
    }

    private static void refreshProfiles(MainActivity activity, Aapt2ProfileManager manager,
                                        View view, ArrayAdapter<String> profileAdapter,
                                        int selected, Aapt2ApkSpecs.Specs specs) {
        List<Aapt2Profile> profiles = manager.getProfiles();
        profileAdapter.clear();
        profileAdapter.addAll(profileNames(profiles));
        profileAdapter.notifyDataSetChanged();
        int safe = Math.max(0, Math.min(selected, profiles.size() - 1));
        MaterialAutoCompleteTextView field = view.findViewById(R.id.aapt2_profile);
        field.setText(profileAdapter.getItem(safe), false);
        manager.setLastSelectedIndex(safe);
        applyProfile(profiles.get(safe), view, specs);
    }

    private static void ensureBinaryThenStart(MainActivity activity, File input,
                                              Aapt2Optimizer.Options options, boolean shouldSign) {
        if (Aapt2BinaryManager.isReady(activity)) {
            requestSignAndStart(activity, input, options, shouldSign);
            return;
        }
        AlertDialog installDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.aapt2_install_title)
                .setMessage(activity.getString(R.string.aapt2_install_message,
                        Aapt2BinaryManager.approximateSizeMb()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.download, (d, w) ->
                        downloadAndStart(activity, input, options, shouldSign)));
        applyChrome(installDialog);
    }

    private static void requestSignAndStart(MainActivity activity, File input,
                                            Aapt2Optimizer.Options options, boolean shouldSign) {
        if (shouldSign) {
            io.github.abdurazaaqmohammed.re.apk.SignWrapper.requireAuth(activity, wrapper -> start(activity, input, options, wrapper));
        } else {
            start(activity, input, options, null);
        }
    }

    private static void downloadAndStart(MainActivity activity, File input,
                                         Aapt2Optimizer.Options options, boolean shouldSign) {
        ProgressManager progress = new ProgressManager(activity, false);
        progress.setOperation(R.string.aapt2_install_title)
                .setText(activity.getString(R.string.aapt2_installing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        AppExecutors.io().execute(() -> {
            try {
                Aapt2BinaryManager.download(activity, progress::setBytes, progress.control());
                progress.onFinished();
                progress.dismiss();
                activity.handler.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    feedback(activity, activity.getString(R.string.aapt2_install_done));
                    requestSignAndStart(activity, input, options, shouldSign);
                });
            } catch (Throwable e) {
                boolean cancelled = progress.isCancelling()
                        || io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e);
                progress.onFinished();
                progress.dismiss();
                activity.handler.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (cancelled) {
                        feedback(activity, activity.getString(R.string.op_cancelled));
                        return;
                    }
                    AlertDialog failed = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.aapt2_install_title)
                            .setMessage(activity.getString(R.string.aapt2_install_failed,
                                    Exceptions.briefMessage(e)))
                            .setPositiveButton(android.R.string.ok, null));
                    applyChrome(failed);
                });
            }
        });
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /** The selection, never the field text: the latter can hold a placeholder. */
    /** The selection, never the field text: the latter can hold a placeholder. */
    private static String selected(View view, int id) {
        View field = view.findViewById(id);
        if (field != null && field.getTag() instanceof Aapt2MultiSelectAdapter) {
            return ((Aapt2MultiSelectAdapter) field.getTag()).getValue();
        }
        return text(view, id);
    }

    private static String text(View view, int id) {
        View field = view.findViewById(id);
        Editable value;
        if (field instanceof TextInputEditText) {
            value = ((TextInputEditText) field).getText();
        } else if (field instanceof MaterialAutoCompleteTextView) {
            value = ((MaterialAutoCompleteTextView) field).getText();
        } else if (field instanceof EditText) {
            value = ((EditText) field).getText();
        } else {
            return "";
        }
        return value == null ? "" : value.toString().trim();
    }

    private static void start(MainActivity activity, File input,
                              Aapt2Optimizer.Options options, io.github.abdurazaaqmohammed.re.apk.SignWrapper signer) {
        ProgressManager progress = new ProgressManager(activity, false)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .setOperation(activity.getString(R.string.aapt2_optimize))
                .setFile(input.getName())
                .show();
        progress.setText(activity.getString(R.string.aapt2_optimize));
        Future<?> future = AppExecutors.io().submit(() -> {
            File output = null;
            try {
                output = Aapt2Optimizer.optimize(activity, input, options, progress);
                if (signer != null) {
                    progress.setText(activity.getString(R.string.signing, output.getName()));
                    Aapt2Optimizer.signOutput(activity, output, signer, progress);
                } else {
                    progress.setProgress(100, 100);
                }
                File result = output;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.refreshAllPanes();
                    feedback(activity, activity.getString(R.string.aapt2_opt_done, result.getName()));
                });
            } catch (Throwable e) {
                if (output != null) //noinspection ResultOfMethodCallIgnored
                    output.delete();
                if (TransferCancelledException.isCancellation(e) || progress.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            feedback(activity, activity.getString(R.string.cancelled)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(e));
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }
}
