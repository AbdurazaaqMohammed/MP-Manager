package io.github.abdurazaaqmohammed.ui.apk;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2Optimizer;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2MultiSelectAdapter;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkSpecs;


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

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2Filter;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptInitialProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileResolution;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecs;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.re.api.ReGateway;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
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
public class Aapt2OptimizeDialog {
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
                ApkOptSpecs scanned = ServiceLocator.get().apkOptAapt2Specs().scan(input);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                activity.handler.post(() -> {
                    if (pm.isCancelling() || activity.isFinishing() || activity.isDestroyed()) return;
                    showDialog(activity, uiHelper, input, new Aapt2ApkSpecs.Specs(
                            scanned.getDensities(), scanned.getLanguages(), scanned.getAbis()));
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
        ApkOptSpecs domainSpecs = new ApkOptSpecs(specs.densities, specs.languages, specs.abis);
        ApkOptAapt2SpecPort specPort = ServiceLocator.get().apkOptAapt2Specs();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.dialog_aapt2_optimize, null);
        ApkOptSettings settings = ServiceLocator.get().apkOptSettings();
        ApkOptProfileStore profiles = ServiceLocator.get().apkOptAapt2Profiles();
        CheckBox sign = view.findViewById(R.id.aapt2_autosign);
        sign.setChecked(settings.isAutosign());
        sign.setOnCheckedChangeListener((button, checked) -> settings.setAutosign(checked));
        view.findViewById(R.id.aapt2_sign_settings).setOnClickListener(uiHelper.showSignSettingsDialog());
        setupFields(activity, view, profiles, domainSpecs);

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
                    ApkOptAapt2Filter options;
                    try {
                        String densities = selected(view, R.id.aapt2_densities);
                        String configurations = selected(view, R.id.aapt2_configurations);
                        String abis = selected(view, R.id.aapt2_abis);
                        String minSdk = text(view, R.id.aapt2_min_sdk);
                        String targetSdk = text(view, R.id.aapt2_target_sdk);
                        ServiceLocator.get().apkOptAapt2Optimize().validateOptions(
                                densities, configurations, abis, minSdk, targetSdk);
                        options = new ApkOptAapt2Filter(densities, configurations, abis, minSdk, targetSdk);
                    } catch (IllegalArgumentException e) {
                        feedback(activity, e.getMessage());
                        return;
                    }
                    ApkOptProfile current = currentProfile(view);
                    profiles.setLastUsed(current);
                    List<String> missing = specPort.findMissingFilters(options.getDensities(),
                            options.getConfigurations(), specPort.split(options.getAbis()), domainSpecs);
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
                                    ApkOptProfileStore profiles, ApkOptSpecs specs) {
        view.setTag(R.id.aapt2_specs_tag, specs);
        setupMultiSelect(activity, view, R.id.aapt2_densities, R.id.aapt2_densities_layout,
                R.string.aapt2_densities,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.getDensities())));
        setupMultiSelect(activity, view, R.id.aapt2_configurations, R.id.aapt2_configurations_layout,
                R.string.aapt2_configurations,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.getLanguages())));
        setupMultiSelect(activity, view, R.id.aapt2_abis, R.id.aapt2_abis_layout,
                R.string.aapt2_abis,
                new Aapt2MultiSelectAdapter(view.getContext(), new ArrayList<>(specs.getAbis())));

        List<ApkOptProfile> list = profiles.getProfiles();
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

        ApkOptInitialProfile initial = ServiceLocator.get().apkOptAapt2Specs().initialProfile(
                list, profiles.lastSelectedIndex(), profiles.getLastUsed(),
                activity.getString(R.string.aapt2_profile_last_used));
        profileField.setText(initial.getProfileFieldText(), false);
        applyProfile(initial.getProfileToApply(), view, specs);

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

    private static void applyProfile(ApkOptProfile profile, View view, ApkOptSpecs specs) {
        if (profile == null) return;
        ApkOptProfileResolution resolution = ServiceLocator.get().apkOptAapt2Specs()
                .resolveProfile(profile, specs);
        ApkOptProfile resolved = resolution.getProfile();
        setMulti(view, R.id.aapt2_densities, resolved.getDensities());
        setMulti(view, R.id.aapt2_configurations, resolved.getConfigurations());
        setMulti(view, R.id.aapt2_abis, resolved.getAbis());
        ((TextInputEditText) view.findViewById(R.id.aapt2_min_sdk)).setText(resolved.getMinSdk());
        ((TextInputEditText) view.findViewById(R.id.aapt2_target_sdk)).setText(resolved.getTargetSdk());
        showWarning(view, resolution.getMissing());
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
        multi.setSelected(ServiceLocator.get().apkOptAapt2Specs().split(values));
        ((TextInputEditText) field).setText(multi.getCount() == 0
                ? view.getContext().getString(R.string.aapt2_none_in_apk)
                : multi.getValue());
    }

    private static List<String> profileNames(List<ApkOptProfile> profiles) {
        List<String> names = new ArrayList<>();
        for (ApkOptProfile profile : profiles) {
            String name = profile.getName();
            names.add(TextUtils.isEmpty(name) ? "" : name);
        }
        return names;
    }

    private static ApkOptProfile currentProfile(View view) {
        return new ApkOptProfile(text(view, R.id.aapt2_profile),
                selected(view, R.id.aapt2_densities), selected(view, R.id.aapt2_configurations),
                selected(view, R.id.aapt2_abis), text(view, R.id.aapt2_min_sdk),
                text(view, R.id.aapt2_target_sdk), false);
    }

    private static void showProfileManager(MainActivity activity, ApkOptProfileStore manager,
                                           View view, ArrayAdapter<String> profileAdapter,
                                           ApkOptSpecs specs) {
        List<ApkOptProfile> profiles = manager.getProfiles();
        CharSequence[] names = profileNames(profiles).toArray(new String[0]);
        AlertDialog managerDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.aapt2_profile_manage)
                .setItems(names, (dialog, which) -> {
                    dialog.dismiss();
                    ApkOptProfile profile = manager.getProfile(which);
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

    private static void showEditProfile(MainActivity activity, ApkOptProfileStore manager,
                                        View view, ArrayAdapter<String> profileAdapter,
                                        int index, ApkOptSpecs specs) {
        ApkOptProfile existing = index >= 0 ? manager.getProfile(index) : null;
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
                    ApkOptProfile profile = currentProfile(view);
                    String nameValue = name.getText().toString().trim();
                    if (nameValue.isEmpty()) nameValue = activity.getString(R.string.aapt2_profile_last_used);
                    profile = profile.withName(nameValue);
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

    private static void refreshProfiles(MainActivity activity, ApkOptProfileStore manager,
                                        View view, ArrayAdapter<String> profileAdapter,
                                        int selected, ApkOptSpecs specs) {
        List<ApkOptProfile> profiles = manager.getProfiles();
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
        ApkOptAapt2Filter filter = new ApkOptAapt2Filter(
                options.densities, options.configurations, TextUtils.join(",", options.abis),
                options.minSdk != null ? String.valueOf(options.minSdk) : "",
                options.targetSdk != null ? String.valueOf(options.targetSdk) : "");
        ensureBinaryThenStart(activity, input, filter, shouldSign);
    }

    private static void ensureBinaryThenStart(MainActivity activity, File input,
                                              ApkOptAapt2Filter options, boolean shouldSign) {
        ApkOptBinaryPort binary = ServiceLocator.get().apkOptAapt2Binary();
        if (binary.isReady()) {
            requestSignAndStart(activity, input, options, shouldSign);
            return;
        }
        AlertDialog installDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.aapt2_install_title)
                .setMessage(activity.getString(R.string.aapt2_install_message,
                        binary.approximateSizeMb()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.download, (d, w) ->
                        downloadAndStart(activity, input, options, shouldSign)));
        applyChrome(installDialog);
    }

    private static void requestSignAndStart(MainActivity activity, File input,
                                            ApkOptAapt2Filter options, boolean shouldSign) {
        if (shouldSign) {
            ReGatewayHolder.gateway().requireSigningAuth(activity,
                    session -> start(activity, input, options, session));
        } else {
            start(activity, input, options, null);
        }
    }

    private static void downloadAndStart(MainActivity activity, File input,
                                         ApkOptAapt2Filter options, boolean shouldSign) {
        ProgressManager progress = new ProgressManager(activity, false);
        progress.setOperation(R.string.aapt2_install_title)
                .setText(activity.getString(R.string.aapt2_installing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        AppExecutors.io().execute(() -> {
            try {
                ServiceLocator.get().apkOptAapt2Binary().download(progress::setBytes, progress::isCancelling);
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
                              ApkOptAapt2Filter options, ReGateway.SigningSession session) {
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
                ApkOptProgressCallback progressCallback = (done, total) -> {
                    if (total > 0) {
                        progress.setProgress((int) Math.min(total, Math.max(0L, done)), (int) total);
                    }
                };
                ApkOptTaskControl control = progress::isCancelling;
                ApkOptSigner signer = session == null ? null : (in, out) -> {
                    progress.setText(activity.getString(R.string.signing, in.getName()));
                    session.signApkPreAligned(in, out, progress, 75, 100);
                };
                ApkOptAapt2OptimizePort optimizePort = ServiceLocator.get().apkOptAapt2Optimize();
                output = optimizePort.optimize(input, options, session != null, signer,
                        progressCallback, control);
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
