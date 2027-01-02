package io.github.abdu.ui.files;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.UiButtons;


import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import io.github.abdu.ui.common.theme.ExternalSettingLauncher;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SettingAction;
import io.github.abdurazaaqmohammed.plugins.ext.SettingToggle;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SettingAction;
import io.github.abdurazaaqmohammed.plugins.ext.SettingToggle;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SettingAction;
import io.github.abdurazaaqmohammed.plugins.ext.SettingToggle;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdu.plugins.ipc.PluginTrust;
import io.github.abdu.ui.common.base.BaseActivity;

import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SettingAction;
import io.github.abdurazaaqmohammed.plugins.ext.SettingToggle;

/** Plugin settings section operations (part 1: setup + external settings). */
final class SettingsPluginSectionOps {

    private SettingsPluginSectionOps() {
    }

    static void setupPluginSettings(BaseActivity activity, ExternalSettingLauncher externalSettingLauncher, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        List<SettingToggle> toggles = ExtensionRegistry.settingToggles();
        List<SettingAction> actions = ExtensionRegistry.settingActions();
        renderPluginSettingsCard(activity, externalSettingLauncher, root, settings, toggles, actions, new ArrayList<>());
        final Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<ExternalActions.Entry> external = new ArrayList<>();
            try {
                external = ExternalActions.settingEntries(appCtx);
                for (ExternalActions.Entry e : external) {
                    if (e != null) ExternalActions.migrateSetting(appCtx, e,
                                UiPortsPrefs.uiStore().open(activity.getPackageName() + "_preferences"));
                }
            } catch (Exception ignored) {
            }
            if (external.isEmpty()) return;
            final List<ExternalActions.Entry> loaded = external;
            AppExecutors.runOnUiIfAlive(activity, () ->
                    renderPluginSettingsCard(activity, externalSettingLauncher, root, settings, toggles, actions, loaded));
        });
    }

    /** Opens an external setting config screen after consent; persists booleans. */
    static void openExternalSetting(BaseActivity activity, ExternalSettingLauncher externalSettingLauncher, ExternalActions.Entry e, String key,
                                     boolean isAction, AppSettingsPrefsPort settings) {
        try {
            Intent intent = ExternalActions.intent(activity, e,
                    PluginContracts.ACTION_SETTING_CONFIG);
            intent.putExtra(PluginContracts.EXTRA_PLUGIN_ID, e.plugin.pluginId);
            intent.putExtra(PluginContracts.EXTRA_KEY, key);
            if (!isAction) {
                intent.putExtra(PluginContracts.EXTRA_VALUE, settings.getBoolean(key, false));
            }
            PluginTrust.ensureTrusted(activity, e.plugin, () ->
                    externalSettingLauncher.launch(intent, result -> {
                        try {
                            if (result.getResultCode() != Activity.RESULT_OK
                                    || result.getData() == null) return;
                            io.github.abdu.plugins.ipc.PluginThemeRequests
                                    .handle(activity, e, result.getData());
                            if (isAction) return;
                            Bundle extras = result.getData().getExtras();
                            if (extras == null || !extras.containsKey(PluginContracts.EXTRA_VALUE)) return;
                            Object v = extras.get(PluginContracts.EXTRA_VALUE);
                            if (v instanceof Boolean) {
                                settings.putBoolean(key, (Boolean) v);
                            } else if (v != null) {
                                settings.putString(key, String.valueOf(v));
                            }
                        } catch (Exception ignored) {
                        }
                    }));
        } catch (Exception ignored) {
        }
    }
    static void renderPluginSettingsCard(BaseActivity activity, ExternalSettingLauncher externalSettingLauncher, SettingsController.ViewFinder root, AppSettingsPrefsPort settings,
                                          List<SettingToggle> toggles,
                                          List<SettingAction> actions,
                                          List<ExternalActions.Entry> external) {
        if ((toggles == null || toggles.isEmpty())
                && (actions == null || actions.isEmpty())
                && (external == null || external.isEmpty())) return;
        View rootView = root.findViewById(R.id.settingsRoot);
        if (!(rootView instanceof ViewGroup container)) return;
        View existingCard = root.findViewById(R.id.sectionPluginsCard);
        if (existingCard != null) container.removeView(existingCard);
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int spaceSm = UiButtons.dimen(activity, R.dimen.mp_space_sm);
        int spaceXs = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        int minTarget = UiButtons.dimen(activity, R.dimen.mp_touch_target);
        int onSurfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, 0);
        int onSurfaceVariantColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);

        View card = LayoutInflater.from(activity)
                .inflate(R.layout.view_settings_section, container, false);
        MpFields.SettingsSection section = MpFields.attachSection(
                card, activity.getString(R.string.plugins_section));
        card.setId(R.id.sectionPluginsCard);
        section.titleView.setTag("subsection_header");
        LinearLayout box = section.contentGroup;

        if (toggles != null) {
            for (SettingToggle toggle : toggles) {
                if (toggle == null || toggle.key() == null) continue;
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_list_row_min_height));
                row.setPaddingRelative(padH, spaceSm, padH, spaceSm);

                LinearLayout texts = new LinearLayout(activity);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textsParams.setMarginEnd(spaceSm);
                texts.setLayoutParams(textsParams);
                String toggleTitle = toggle.title() == null ? toggle.id() : toggle.title();
                TextView title = new TextView(activity);
                title.setText(toggleTitle);
                title.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
                title.setTextColor(onSurfaceColor);
                AppFont.applyTo(title);
                texts.addView(title);
                if (toggle.summary() != null && !toggle.summary().isEmpty()) {
                    TextView summary = new TextView(activity);
                    summary.setText(toggle.summary());
                    summary.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
                    summary.setTextColor(onSurfaceVariantColor);
                    AppFont.applyTo(summary);
                    texts.addView(summary);
                }
                row.addView(texts);

                MaterialSwitch sw = new MaterialSwitch(activity);
                sw.setMinimumWidth(minTarget);
                sw.setMinimumHeight(minTarget);
                sw.setContentDescription(toggleTitle);
                sw.setChecked(settings.getBoolean(toggle.key(), toggle.defaultValue()));
                final String key = toggle.key();
                sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                        settings.putBoolean(key, isChecked));
                row.addView(sw);
                android.util.TypedValue ripple = new android.util.TypedValue();
                if (activity.getTheme().resolveAttribute(
                        androidx.appcompat.R.attr.selectableItemBackground, ripple, true)
                        && ripple.resourceId != 0) {
                    row.setBackgroundResource(ripple.resourceId);
                }
                row.setOnClickListener(v -> {
                    if (sw.isEnabled()) sw.toggle();
                });
                box.addView(row);
            }
        }

        if (actions != null) {
            for (SettingAction action : actions) {
                if (action == null) continue;
                if (action.summary() != null && !action.summary().isEmpty()) {
                    TextView summary = new TextView(activity);
                    summary.setText(action.title() + "\n" + action.summary());
                    summary.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
                    summary.setTextColor(onSurfaceVariantColor);
                    summary.setPaddingRelative(padH, spaceSm, padH, 0);
                    AppFont.applyTo(summary);
                    box.addView(summary);
                }
                MaterialButton btn = UiButtons.create(
                        activity,
                        action.buttonText() == null || action.buttonText().isEmpty()
                                ? (action.title() == null ? action.id() : action.title())
                                : action.buttonText(),
                        UiButtons.Variant.TONAL);
                AppFont.applyTo(btn);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bp.setMarginStart(padH);
                bp.setMarginEnd(padH);
                bp.topMargin = spaceXs;
                bp.bottomMargin = spaceXs;
                btn.setLayoutParams(bp);
                btn.setOnClickListener(v -> {
                    try {
                        action.run(activity);
                    } catch (Exception ignored) {
                    }
                });
                box.addView(btn);
            }
        }

        // External (out-of-process) setting entries discovered by intent.
        try {
            for (ExternalActions.Entry e : external) {
                if (e == null) continue;
                final String key = ExternalActions.settingKey(e);
                final boolean isAction = ExternalActions.settingIsAction(e);
                String tl = TextUtils.isEmpty(e.title) ? e.id : e.title;
                if (!isAction) {
                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_list_row_min_height));
                    row.setPaddingRelative(padH, spaceSm, padH, spaceSm);
                    TextView title = new TextView(activity);
                    title.setText(tl);
                    title.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
                    title.setTextColor(onSurfaceColor);
                    AppFont.applyTo(title);
                    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    titleParams.setMarginEnd(spaceSm);
                    title.setLayoutParams(titleParams);
                    row.addView(title);
                    MaterialSwitch sw = new MaterialSwitch(activity);
                    sw.setMinimumWidth(minTarget);
                    sw.setMinimumHeight(minTarget);
                    sw.setContentDescription(tl);
                    sw.setChecked(settings.getBoolean(key, false));
                    sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                            settings.putBoolean(key, isChecked));
                    row.addView(sw);
                    box.addView(row);
                }
                MaterialButton setup = UiButtons.create(
                        activity,
                        isAction ? tl : activity.getString(R.string.setup),
                        UiButtons.Variant.TONAL);
                AppFont.applyTo(setup);
                LinearLayout.LayoutParams setupParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                setupParams.setMarginStart(padH);
                setupParams.setMarginEnd(padH);
                setupParams.topMargin = spaceXs;
                setupParams.bottomMargin = spaceXs;
                setup.setLayoutParams(setupParams);
                setup.setOnClickListener(v -> openExternalSetting(activity, externalSettingLauncher, e, key, isAction, settings));
                box.addView(setup);
            }
        } catch (Exception ignored) {
        }

        container.addView(card);
    }
}
