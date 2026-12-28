package io.github.abdurazaaqmohammed.feature.apk;

import android.content.SharedPreferences;
import android.os.Environment;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.InstallUtil;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.lsposed.lspatch.share.Constants;
import org.lsposed.patch.ApkPatcher;
import org.lsposed.patch.LSPatch;
import org.lsposed.patch.util.Logger;

/**
 * Xposed-patcher UI (integrated mode): patches an APK with Xposed modules
 * embedded so the result runs standalone without a manager app, using the
 * vendored JingMatrix LSPatch fork (org.lsposed.patch). See
 * docs/XPOSED_PATCHER.md.
 *
 * The output is always re-signed with the user's MP-Manager signing key
 * (Sign Settings); the engine's built-in signature only carries the
 * intermediate APK until that happens.
 */
public class XposedPatcherDialogs {

    private static final String PREF_SIGBYPASS = "npatch_sigbypass";
    private static final String PREF_DEBUGGABLE = "npatch_debuggable";
    private static final String PREF_INJECT_DEX = "npatch_injectdex";
    private static final String PREF_CLEARTEXT = "npatch_cleartext";
    private static final String PREF_EXTRACT_LIBS = "npatch_extractlibs";
    private static final String PREF_DOCS_PROVIDER = "npatch_docs_provider";
    private static final String PREF_FAKE_SIGNATURE = "npatch_fake_signature";
    private static final String PREF_GMS_REPLACEMENT = "npatch_gms_replacement";
    private static final String PREF_OVERRIDE_TARGET_SDK = "npatch_override_targetsdk";
    private static final String PREF_TARGET_SDK = "npatch_targetsdk";
    private static final String PREF_ALLOW_DOWN = "npatch_allowdown";
    private static final String PREF_VERSION_CODE = "npatch_versioncode";
    private static final String PREF_LABEL = "npatch_label";

    private static final String BKS_PASSWORD = "npatch-bks";
    private static final String BKS_ALIAS = "mpkey";

    private final MainActivity context;
    private final DialogUtil dialogUtil;
    private final boolean pane1;

    public XposedPatcherDialogs(MainActivity context, DialogUtil dialogUtil, boolean pane1) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.pane1 = pane1;
    }

    private static class PatchOptions {
        final List<String> modules = new ArrayList<>();
        int sigBypassLevel = 2;
        boolean debuggable = false;
        boolean injectDex = false;
        boolean usesCleartextTraffic = false;
        boolean extractNativeLibs = false;
        boolean documentsProvider = false;
        boolean fakeSignature = false;
        String gmsReplacement = "";
        boolean overrideTargetSdk = false;
        int targetSdkValue = 28;
        boolean allowDowngrade = false;
        int versionCodeValue = 1;
        String labelOverride = "";
        boolean autoSign = true;
        File userKeyStore;
    }

    public void showDialog(File file, String fileName) {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        PatchOptions options = new PatchOptions();
        options.sigBypassLevel = settings.getInt(PREF_SIGBYPASS, 2);
        options.debuggable = settings.getBoolean(PREF_DEBUGGABLE, false);
        options.injectDex = settings.getBoolean(PREF_INJECT_DEX, false);
        options.usesCleartextTraffic = settings.getBoolean(PREF_CLEARTEXT, false);
        options.extractNativeLibs = settings.getBoolean(PREF_EXTRACT_LIBS, false);
        options.documentsProvider = settings.getBoolean(PREF_DOCS_PROVIDER, false);
        options.fakeSignature = settings.getBoolean(PREF_FAKE_SIGNATURE, false);
        options.gmsReplacement = settings.getString(PREF_GMS_REPLACEMENT, "");
        options.overrideTargetSdk = settings.getBoolean(PREF_OVERRIDE_TARGET_SDK, false);
        options.targetSdkValue = settings.getInt(PREF_TARGET_SDK, 28);
        options.allowDowngrade = settings.getBoolean(PREF_ALLOW_DOWN, false);
        options.versionCodeValue = settings.getInt(PREF_VERSION_CODE, 1);
        options.labelOverride = settings.getString(PREF_LABEL, "");
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        android.content.Context dialogContext = builder.getContext();
        View dialogView = BaseDialog.inflate(dialogContext, R.layout.dialog_xposed_patcher);
        // Inflated through the dialog context, the body bypasses the
        // activity inflater's app-font factory; apply it explicitly.
        applyBodyChrome(dialogView);

        MaterialButton bypassBtn = dialogView.findViewById(R.id.npatch_sigbypass);
        Runnable updateBypassLabel = () -> {
            String[] names = bypassNames();
            bypassBtn.setText(names[Math.min(options.sigBypassLevel, names.length - 1)]);
        };
        updateBypassLabel.run();

        dialogView.findViewById(R.id.npatch_profiles)
                .setOnClickListener(v -> showProfilesDialog(settings, options, dialogView));

        MaterialButton modulesBtn = dialogView.findViewById(R.id.npatch_modules);
        Runnable updateModulesLabel = () -> modulesBtn.setText(options.modules.isEmpty()
                ? context.getString(R.string.npatch_embed_modules_zero)
                : context.getString(R.string.npatch_embed_modules, options.modules.size()));
        updateModulesLabel.run();
        modulesBtn.setOnClickListener(v -> {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_mode = FilePickerDialog.MULTI_MODE;
            props.selection_type = FilePickerDialog.FILE_SELECT;
            props.root = new File(Environment.getExternalStorageDirectory().getPath());
            props.offset = file.getParentFile();
            props.extensions = new String[]{"apk"};
            props.preferenceKey = "npatch_module_pick";
            FilePickerDialog fpd = new FilePickerDialog(context, props);
            fpd.setTitle(context.getString(R.string.npatch_embed_modules_title));
            fpd.setDialogSelectionListener(files -> {
                options.modules.clear();
                if (files != null) options.modules.addAll(Arrays.asList(files));
                updateModulesLabel.run();
            });
            fpd.show();
        });

        bypassBtn.setOnClickListener(v -> {
            String[] names = bypassNames();
            AlertDialog bypassDialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(R.string.npatch_sigbypass_title)
                    .setSingleChoiceItems(names, options.sigBypassLevel, (d, which) -> {
                        options.sigBypassLevel = which;
                        bypassBtn.setText(names[which]);
                        persistInt(settings, PREF_SIGBYPASS, which);
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyChrome(bypassDialog);
        });

        bindSwitch(dialogView, R.id.npatch_debuggable, options.debuggable,
                value -> persist(settings, PREF_DEBUGGABLE, value), val -> options.debuggable = val);
        bindSwitch(dialogView, R.id.npatch_injectdex, options.injectDex,
                value -> persist(settings, PREF_INJECT_DEX, value), val -> options.injectDex = val);
        bindSwitch(dialogView, R.id.npatch_cleartext, options.usesCleartextTraffic,
                value -> persist(settings, PREF_CLEARTEXT, value), val -> options.usesCleartextTraffic = val);
        bindSwitch(dialogView, R.id.npatch_extractlibs, options.extractNativeLibs,
                value -> persist(settings, PREF_EXTRACT_LIBS, value), val -> options.extractNativeLibs = val);
        bindSwitch(dialogView, R.id.npatch_documents_provider, options.documentsProvider,
                value -> persist(settings, PREF_DOCS_PROVIDER, value), val -> options.documentsProvider = val);
        bindSwitch(dialogView, R.id.npatch_fake_signature, options.fakeSignature,
                value -> persist(settings, PREF_FAKE_SIGNATURE, value), val -> options.fakeSignature = val);

        EditText gmsInput = dialogView.findViewById(R.id.npatch_gms_replacement);
        gmsInput.setText(options.gmsReplacement);
        gmsInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            protected void onChanged(CharSequence s) {
                options.gmsReplacement = s.toString();
                settings.edit().putString(PREF_GMS_REPLACEMENT, s.toString()).apply();
            }
        });

        MaterialSwitch targetSdkSwitch = dialogView.findViewById(R.id.npatch_override_targetsdk);
        EditText targetSdkInput = dialogView.findViewById(R.id.npatch_targetsdk);
        targetSdkSwitch.setChecked(options.overrideTargetSdk);
        targetSdkInput.setText(String.valueOf(options.targetSdkValue));
        targetSdkSwitch.setOnCheckedChangeListener((bv, isChecked) -> {
            options.overrideTargetSdk = isChecked;
            persist(settings, PREF_OVERRIDE_TARGET_SDK, isChecked);
        });
        targetSdkInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            protected void onChanged(CharSequence s) {
                parseInt(settings, s, PREF_TARGET_SDK, i -> options.targetSdkValue = i);
            }
        });

        MaterialSwitch downSwitch = dialogView.findViewById(R.id.npatch_allowdown);
        EditText versionCodeInput = dialogView.findViewById(R.id.npatch_versioncode);
        downSwitch.setChecked(options.allowDowngrade);
        versionCodeInput.setText(String.valueOf(options.versionCodeValue));
        downSwitch.setOnCheckedChangeListener((bv, isChecked) -> {
            options.allowDowngrade = isChecked;
            persist(settings, PREF_ALLOW_DOWN, isChecked);
        });
        versionCodeInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            protected void onChanged(CharSequence s) {
                parseInt(settings, s, PREF_VERSION_CODE, i -> options.versionCodeValue = i);
            }
        });

        EditText labelInput = dialogView.findViewById(R.id.npatch_label);
        labelInput.setText(options.labelOverride);
        labelInput.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            protected void onChanged(CharSequence s) {
                options.labelOverride = s.toString();
                settings.edit().putString(PREF_LABEL, s.toString()).apply();
            }
        });

        // Same Auto Sign pattern as the Optimize dialog: when checked the output
        // is re-signed with the user's key (layout-preserving, see SignWrapper);
        // when unchecked the engine's built-in signature is kept.
        CheckBox autoSignBox = dialogView.findViewById(R.id.autosign);
        autoSignBox.setChecked(options.autoSign = settings.getBoolean("autosign", true));
        autoSignBox.setOnCheckedChangeListener((bv, isChecked) -> {
            options.autoSign = isChecked;
            settings.edit().putBoolean("autosign", isChecked).apply();
        });
        dialogView.findViewById(R.id.sign_settings)
                .setOnClickListener(context.uiHelper.showSignSettingsDialog());

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog patchDialog = DialogUtil.showHorizontal(builder
                .setTitle(context.getString(R.string.npatch_title, fileName))
                .setView(boundedScroll(dialogContext, dialogView))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.npatch_patch, (d, w) -> {
                    for (String module : options.modules) {
                        if (!new File(module).isFile()) {
                            feedback(context.getString(R.string.npatch_module_missing, module));
                            return;
                        }
                    }
                    startPatch(file, options);
                }));
        applyChrome(patchDialog);
    }

    /** A named snapshot of every patch option, persisted as JSON in prefs. */
    public static class Profile {
        List<String> modules = new ArrayList<>();
        int sigBypassLevel = 2;
        boolean debuggable;
        boolean injectDex;
        boolean usesCleartextTraffic;
        boolean extractNativeLibs;
        boolean documentsProvider;
        boolean fakeSignature;
        String gmsReplacement = "";
        boolean overrideTargetSdk;
        int targetSdkValue = 28;
        boolean allowDowngrade;
        int versionCodeValue = 1;
        String labelOverride = "";

        static Profile of(PatchOptions o) {
            Profile p = new Profile();
            p.modules = new ArrayList<>(o.modules);
            p.sigBypassLevel = o.sigBypassLevel;
            p.debuggable = o.debuggable;
            p.injectDex = o.injectDex;
            p.usesCleartextTraffic = o.usesCleartextTraffic;
            p.extractNativeLibs = o.extractNativeLibs;
            p.documentsProvider = o.documentsProvider;
            p.fakeSignature = o.fakeSignature;
            p.gmsReplacement = o.gmsReplacement;
            p.overrideTargetSdk = o.overrideTargetSdk;
            p.targetSdkValue = o.targetSdkValue;
            p.allowDowngrade = o.allowDowngrade;
            p.versionCodeValue = o.versionCodeValue;
            p.labelOverride = o.labelOverride;
            return p;
        }

        void into(PatchOptions o) {
            o.modules.clear();
            o.modules.addAll(modules);
            o.sigBypassLevel = sigBypassLevel;
            o.debuggable = debuggable;
            o.injectDex = injectDex;
            o.usesCleartextTraffic = usesCleartextTraffic;
            o.extractNativeLibs = extractNativeLibs;
            o.documentsProvider = documentsProvider;
            o.fakeSignature = fakeSignature;
            o.gmsReplacement = gmsReplacement;
            o.overrideTargetSdk = overrideTargetSdk;
            o.targetSdkValue = targetSdkValue;
            o.allowDowngrade = allowDowngrade;
            o.versionCodeValue = versionCodeValue;
            o.labelOverride = labelOverride;
        }
    }

    private static final String PREF_PROFILES = "npatch_profiles";
    private static final Type PROFILE_MAP_TYPE =
            new TypeToken<LinkedHashMap<String, Profile>>() { }.getType();

    private static Map<String, Profile> loadProfiles(SharedPreferences settings) {
        String json = settings.getString(PREF_PROFILES, null);
        if (TextUtils.isEmpty(json)) return new LinkedHashMap<>();
        try {
            Map<String, Profile> map = new Gson().fromJson(json, PROFILE_MAP_TYPE);
            return map == null ? new LinkedHashMap<>() : map;
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private void saveProfiles(SharedPreferences settings, Map<String, Profile> profiles) {
        settings.edit().putString(PREF_PROFILES, new Gson().toJson(profiles)).apply();
    }

    /**
     * Lists saved profiles (tap = load, long-press = delete) and lets the user
     * save the current options - modules and everything else - under a name.
     */
    private void showProfilesDialog(SharedPreferences settings, PatchOptions options, View dialogView) {
        Map<String, Profile> profiles = loadProfiles(settings);
        List<String> names = new ArrayList<>(profiles.keySet());

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * dialogContext.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, 0);

        TextView empty = new TextView(dialogContext);
        AppFont.applyTo(empty);
        empty.setText(R.string.npatch_profile_none);
        empty.setTextSize(12);
        empty.setVisibility(names.isEmpty() ? View.VISIBLE : View.GONE);
        box.addView(empty);

        ListView list = new ListView(dialogContext);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(dialogContext, android.R.layout.simple_list_item_1, names);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            String name = names.get(position);
            profiles.get(name).into(options);
            applyLoadedProfile(dialogView, options);
            feedback(context.getString(R.string.npatch_profile_loaded, name));
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            String name = names.get(position);
            AlertDialog deleteDialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(name)
                    .setPositiveButton(R.string.delete, (d, w) -> {
                        profiles.remove(name);
                        saveProfiles(settings, profiles);
                        names.remove(position);
                        adapter.notifyDataSetChanged();
                        empty.setVisibility(names.isEmpty() ? View.VISIBLE : View.GONE);
                        feedback(context.getString(R.string.npatch_profile_deleted, name));
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyChrome(deleteDialog);
            return true;
        });
        box.addView(list);

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog profilesDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.npatch_profiles)
                .setView(boundedScroll(dialogContext, box))
                .setNeutralButton(R.string.npatch_profile_save, (d, w) ->
                        promptSaveProfile(settings, options, profiles))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(profilesDialog);
    }

    private void promptSaveProfile(SharedPreferences settings, PatchOptions options,
                                   Map<String, Profile> profiles) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout nameField = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.npatch_profile_name), null, false);
        EditText nameInput = nameField.getEditText();
        nameInput.setSingleLine(true);
        AppFont.applyTo(nameInput);
        int pad = (int) (20 * dialogContext.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(nameField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog saveDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.npatch_profile_save)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = nameInput.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) return;
                    profiles.put(name, Profile.of(options));
                    saveProfiles(settings, profiles);
                    feedback(context.getString(R.string.npatch_profile_saved, name));
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(saveDialog);
    }

    private void feedback(String message) {
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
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
        if (dialog.getListView() != null) applyListChrome(dialog.getListView());
    }

    private static void applyListChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyListChrome(group.getChildAt(i));
            }
        }
    }

    private static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }

    /**
     * Bounded-scroll precedent (48dp minimum viewport, 55% cap): AppCompat
     * replaces custom-view LayoutParams during attachment, so measurement
     * is bounded instead, respecting the space left by the title/actions.
     */
    private static NestedScrollView boundedScroll(android.content.Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(cap55, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(android.content.Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * Pushes a loaded profile back into the dialog widgets. The widgets'
     * listeners write the loaded values into {@code options} as they fire, so
     * {@code options} ends up mirroring the profile.
     */
    private void applyLoadedProfile(View dialogView, PatchOptions options) {
        bindSwitchSilently(dialogView, R.id.npatch_debuggable, options.debuggable);
        bindSwitchSilently(dialogView, R.id.npatch_injectdex, options.injectDex);
        bindSwitchSilently(dialogView, R.id.npatch_cleartext, options.usesCleartextTraffic);
        bindSwitchSilently(dialogView, R.id.npatch_extractlibs, options.extractNativeLibs);
        bindSwitchSilently(dialogView, R.id.npatch_documents_provider, options.documentsProvider);
        bindSwitchSilently(dialogView, R.id.npatch_fake_signature, options.fakeSignature);
        bindSwitchSilently(dialogView, R.id.npatch_override_targetsdk, options.overrideTargetSdk);
        bindSwitchSilently(dialogView, R.id.npatch_allowdown, options.allowDowngrade);
        ((EditText) dialogView.findViewById(R.id.npatch_targetsdk)).setText(String.valueOf(options.targetSdkValue));
        ((EditText) dialogView.findViewById(R.id.npatch_versioncode)).setText(String.valueOf(options.versionCodeValue));
        ((EditText) dialogView.findViewById(R.id.npatch_gms_replacement)).setText(options.gmsReplacement);
        ((EditText) dialogView.findViewById(R.id.npatch_label)).setText(options.labelOverride);
        updateBypassLabel(dialogView, options);
    }

    private void updateBypassLabel(View dialogView, PatchOptions options) {
        MaterialButton bypassBtn = dialogView.findViewById(R.id.npatch_sigbypass);
        String[] names = bypassNames();
        bypassBtn.setText(names[Math.min(options.sigBypassLevel, names.length - 1)]);
    }

    private String[] bypassNames() {
        return new String[]{
                context.getString(R.string.npatch_bypass_lsp_0),
                context.getString(R.string.npatch_bypass_lsp_1),
                context.getString(R.string.npatch_bypass_lsp_2),
                context.getString(R.string.npatch_bypass_lsp_3)};
    }

    private interface SwitchSetter {
        void set(boolean value);
    }

    private interface SwitchPersist {
        void persist(boolean value);
    }

    private void bindSwitch(View root, int id, boolean initial, SwitchPersist persist, SwitchSetter setter) {
        MaterialSwitch sw = root.findViewById(id);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((bv, isChecked) -> {
            setter.set(isChecked);
            persist.persist(isChecked);
        });
    }

    private void bindSwitchSilently(View root, int id, boolean value) {
        MaterialSwitch sw = root.findViewById(id);
        sw.setChecked(value);
    }

    private void persist(SharedPreferences settings, String key, boolean value) {
        settings.edit().putBoolean(key, value).apply();
    }

    private void persistInt(SharedPreferences settings, String key, int value) {
        settings.edit().putInt(key, value).apply();
    }

    private void parseInt(SharedPreferences settings, CharSequence s, String key, IntConsumer setter) {
        try {
            int value = Integer.parseInt(s.toString());
            setter.accept(value);
            persistInt(settings, key, value);
        } catch (NumberFormatException ignored) {
        }
    }

    private abstract static class SimpleTextWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            onChanged(s);
        }
        @Override public void afterTextChanged(Editable s) { }
        protected abstract void onChanged(CharSequence s);
    }

    private void startPatch(File file, PatchOptions options) {
        if (options.autoSign) {
            // Resolve (and possibly password-prompt) the user's key BEFORE
            // opening ProgressManager so no auth dialog ever hides behind it.
            SignWrapper.requireAuth(context, sw -> launchPatchWorker(file, options, sw));
        } else {
            launchPatchWorker(file, options, null);
        }
    }

    private void launchPatchWorker(File file, PatchOptions options, SignWrapper sw) {
        ProgressManager pm = new ProgressManager(context, false)
                .setOperation(R.string.npatch_integrated)
                .setFile(file.getName())
                .setText(context.getString(R.string.npatch_integrated))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(true)
                .show();
        LsBridgeLogger logger = new LsBridgeLogger(pm);
        File stageDir = new File(context.getCacheDir(), "lspatch_work_" + System.nanoTime());
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                if (!stageDir.isDirectory() && !stageDir.mkdirs()) {
                    throw new java.io.IOException("Cannot create temp workspace: " + stageDir);
                }
                pm.control().checkpoint();
                if (sw != null) {
                    exportUserKeys(sw, options);
                    pm.control().checkpoint();
                }
                File stagedApk = runLSPatch(file, stageDir, options, logger);
                pm.control().checkpoint();
                File produced = moveToFinalOutput(stagedApk, outputDir(file), baseName(file),
                        Constants.PATCH_FILE_SUFFIX);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    feedback(context.getString(R.string.npatch_done, produced.getName()));
                    context.loadFolderInPane(file.getParentFile(), pane1, false);
                    AlertDialog installDialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                            .setTitle(R.string.npatch_done_title)
                            .setMessage(context.getString(R.string.npatch_install_prompt, produced.getName()))
                            .setPositiveButton(R.string.install, (d2, w2) ->
                                    InstallUtil.installApkWithDialog(context, produced))
                            .setNegativeButton(android.R.string.cancel, null));
                    applyChrome(installDialog);
                });
            } catch (OutOfMemoryError oom) {
                com.reandroid.apkeditor.Util.deleteDir(stageDir);
                System.gc();
                AppExecutors.runOnUiIfAlive(context, () -> new ErrorUtil(context).showError(
                        new OutOfMemoryError(context.getString(R.string.out_of_memory_operation))));
            } catch (Throwable t) {
                if (TransferCancelledException.isCancellation(t) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(context,
                            () -> feedback(context.getString(R.string.cancelled)));
                    return;
                }
                logger.e(rootCauseMessage(t));
                try {
                    PrintWriter pw = new PrintWriter(
                            new File(context.getCacheDir(), "xposed-patcher-last-error.txt"), "UTF-8");
                    pw.print(rootCauseMessage(t));
                    for (Throwable c = t; c != null; c = c.getCause()) {
                        for (StackTraceElement el : c.getStackTrace()) pw.println("    at " + el);
                    }
                    pw.close();
                } catch (Exception ignored) {
                }
                AppExecutors.runOnUiIfAlive(context,
                        () -> new ErrorUtil(context).showError(rootCauseMessage(t)));
            } finally {
                com.reandroid.apkeditor.Util.deleteDir(stageDir);
                if (options.userKeyStore != null) {
                    //noinspection ResultOfMethodCallIgnored
                    options.userKeyStore.delete();
                    options.userKeyStore = null;
                }
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    /**
     * Writes the user's configured signing key into an engine-readable
     * keystore in the app-private cache (deleted on exit). LSPatch reads
     * KeyStore.getDefaultType(), which is JKS on some Android versions and
     * BKS on others; if that type cannot hold the key, the BKS format is
     * produced instead.
     */
    private void exportUserKeys(SignWrapper sw, PatchOptions options) throws Exception {
        String defaultType = KeyStore.getDefaultType();
        File keystore = new File(context.getCacheDir(), "xposed-user-key."
                + defaultType.toLowerCase(Locale.ROOT));
        try {
            sw.exportKey(keystore, defaultType, BKS_PASSWORD, BKS_ALIAS);
        } catch (Exception e) {
            keystore = new File(context.getCacheDir(), "xposed-user-key.bks");
            sw.exportKey(keystore, "BKS", BKS_PASSWORD, BKS_ALIAS);
        }
        options.userKeyStore = keystore;
        keystore.deleteOnExit();
    }

    private static String rootCauseMessage(Throwable t) {
        StringBuilder sb = new StringBuilder(t.toString());
        Throwable c = t.getCause();
        int depth = 0;
        while (c != null && depth < 5) {
            sb.append("\n  caused by: ").append(c);
            c = c.getCause();
            depth++;
        }
        return sb.toString();
    }

    private static boolean is16KbPageDevice() {
        try {
            return android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) > 4096L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Runs the vendored LSPatch (JingMatrix) engine via its CLI front end and
     * ApkPatcher. Parse errors throw ParameterException, and the engine raises
     * PatchException with an actionable message. Its built-in keystore
     * signature is likewise replaced right after by the caller's Auto Sign key.
     */
    private File runLSPatch(File srcApk, File stageDir, PatchOptions options, Logger logger) throws Exception {
        final String baseName = baseName(srcApk);
        List<String> args = new ArrayList<>();
        args.add("-o");
        args.add(stageDir.getAbsolutePath());
        args.add("--force");
        if (options.debuggable) args.add("-d");
        args.add("-l");
        args.add(String.valueOf(options.sigBypassLevel));
        if (options.injectDex) args.add("--injectdex");
        if (options.allowDowngrade) {
            args.add("--version-code");
            args.add(String.valueOf(options.versionCodeValue));
        }
        if (options.overrideTargetSdk) {
            args.add("--target-sdk");
            args.add(String.valueOf(options.targetSdkValue));
        }
        for (String module : options.modules) {
            args.add("-m");
            args.add(module);
        }
        if (options.usesCleartextTraffic) args.add("--cleartext");
        if (options.extractNativeLibs || is16KbPageDevice()) args.add("--extract-libs");
        if (options.documentsProvider) args.add("--documents-provider");
        if (options.fakeSignature) args.add("--fake-signature");
        if (!TextUtils.isEmpty(options.gmsReplacement.trim())) {
            args.add("--gms-replacement");
            args.add(options.gmsReplacement.trim());
        }
        if (!TextUtils.isEmpty(options.labelOverride.trim())) {
            args.add("--name");
            args.add(options.labelOverride.trim());
        }
        if (options.userKeyStore != null) {
            args.add("-k");
            args.add(options.userKeyStore.getAbsolutePath());
            args.add(BKS_PASSWORD);
            args.add(BKS_ALIAS);
            args.add(BKS_PASSWORD);
        }
        args.add(srcApk.getAbsolutePath());

        LSPatch cli = new LSPatch(args.toArray(new String[0]));
        new ApkPatcher(logger, cli.toSpec()).patch();
        File[] candidates = stageDir.listFiles((dir, name) ->
                name.startsWith(baseName) && name.endsWith(Constants.PATCH_FILE_SUFFIX));
        File produced = null;
        if (candidates != null) {
            long best = -1;
            for (File c : candidates) {
                if (c.lastModified() > best) {
                    best = c.lastModified();
                    produced = c;
                }
            }
        }
        if (produced == null) {
            throw new IllegalStateException("Patcher produced no output APK");
        }
        return produced;
    }

    private File outputDir(File srcApk) {
        return srcApk.getParentFile() != null ? srcApk.getParentFile() : context.getCacheDir();
    }

    private static String baseName(File srcApk) {
        String base = srcApk.getName();
        if (base.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            base = base.substring(0, base.length() - 4);
        }
        return base;
    }

    /** Moves a completed staged APK to {@code <base><suffix>} (with _2, _3… dedup suffixes). */
    private static File moveToFinalOutput(File produced, File outputDir, String baseName, String suffix)
            throws Exception {
        if (!outputDir.isDirectory() && !outputDir.mkdirs() && !outputDir.isDirectory()) {
            throw new java.io.IOException("Cannot create output dir: " + outputDir);
        }
        File target = new File(outputDir, baseName + suffix);
        if (target.exists()) {
            int i = 1;
            while (target.exists()) {
                target = new File(outputDir, baseName + "_" + (++i) + suffix);
            }
        }
        if (!produced.renameTo(target)) {
            Files.copy(produced.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            //noinspection ResultOfMethodCallIgnored
            produced.delete();
        }
        return target;
    }

    /** Bridges LSPatch's Logger stages and messages to the progress dialog and cancellation token. */
    private static class LsBridgeLogger extends Logger {
        final ProgressManager pm;

        LsBridgeLogger(ProgressManager pm) {
            this.pm = pm;
        }

        @Override
        public void stage(Logger.Stage stage, int current, int total) {
            pm.control().checkpoint();
            int pct = mapStagePercent(stage, current, total);
            pm.setProgress(pct, 100);
            String label = stage.name().toLowerCase(Locale.ROOT).replace('_', ' ');
            if (total > 1) label += " (" + current + "/" + total + ")";
            pm.setText(label);
        }

        private static int mapStagePercent(Logger.Stage stage, int current, int total) {
            int stagePct;
            switch (stage) {
                case READING: stagePct = 10; break;
                case SIGNING: stagePct = 20; break;
                case PACKING_SPLIT: stagePct = 35; break;
                case REWRITING: stagePct = 50; break;
                case INJECTING: stagePct = 65; break;
                case EMBEDDING: stagePct = 80; break;
                case WRITING: stagePct = 90; break;
                case DONE:
                default: stagePct = 100; break;
            }
            if (total > 1 && current >= 1 && current <= total) {
                return Math.min(100, ((current - 1) * 100 + stagePct) / total);
            }
            return stagePct;
        }

        @Override
        public void d(String msg) {
            pm.control().checkpoint();
            if (verbose) pm.setText(msg);
        }

        @Override
        public void i(String msg) {
            pm.control().checkpoint();
            pm.setText(msg);
        }

        @Override
        public void e(String msg) {
            if (pm.isCancelling()) return;
            pm.setText(msg);
        }
    }
}
