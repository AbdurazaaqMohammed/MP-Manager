package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import com.google.android.material.button.MaterialButtonToggleGroup;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.LauncherIconChoices;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayList;
import java.util.List;

/** Theme pack dialog and launcher icon operations. */
final class SettingsThemePackDialogOps {

    private SettingsThemePackDialogOps() {
    }    /** Theme-editor launcher row: exposes the bundled alias choices without
     *  letting ui.common depend on ui.main. */
    static LauncherIconChoices themeEditorLauncherIcons() {
        LauncherIcons.Choice[] choices = LauncherIcons.choices();
        List<LauncherIconChoices.Entry> entries = new ArrayList<>(choices.length);
        for (LauncherIcons.Choice choice : choices) {
            entries.add(new LauncherIconChoices.Entry(choice.id, choice.labelRes));
        }
        return () -> entries;
    }

    static void updateInstalledThemeButton(BaseActivity activity, TextView valueView, ThemePacks.Snapshot pack) {
        // The row title carries the base label. The body shows only an
        // active theme pack name.
        CharSequence text = pack == null ? ""
                : activity.getString(R.string.installed_theme_current, pack.name);
        valueView.setText(text);
        if (valueView.getParent() instanceof View host) {
            host.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
        }
    }

    static void showInstalledThemes(BaseActivity activity, View button, TextView valueView, MaterialButtonToggleGroup builtIns, Runnable refreshTheme) {
        button.setEnabled(false);
        Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            var entries = ThemePacks.discover(app);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                button.setEnabled(true);
                if (activity.isFinishing() || activity.isDestroyed()) return;
                var dialog = BaseDialog.builder(activity) .setTitle(R.string.installed_themes)
                        .setNegativeButton(android.R.string.cancel, null);
                if (entries.isEmpty()) {
                    dialog.setMessage(R.string.installed_themes_empty);
                    DialogUtil.showStyled(dialog);
                    return;
                }
                ThemePacks.Snapshot active = ThemePacks.active(activity);
                var adapter = new ArrayAdapter<ThemePacks.Entry>(activity,
                        android.R.layout.simple_list_item_1, entries) {
                    @Override
                    public View getView(int position, View convertView, ViewGroup parent) {
                        TextView row = (TextView) super.getView(position, convertView, parent);
                        ThemePacks.Entry entry = getItem(position);
                        boolean selected = active != null && active.packageName.equals(entry.packageName);
                        row.setText(selected ? activity.getString(R.string.installed_theme_selected, entry.label)
                                : entry.label);
                        row.setContentDescription(activity.getString(R.string.installed_theme_description,
                                row.getText(), entry.packageName));
                        int size = Math.round(24 * row.getResources().getDisplayMetrics().density);
                        var icon = entry.icon;
                        if (icon != null) icon.setBounds(0, 0, size, size);
                        row.setCompoundDrawablesRelative(icon, null, null, null);
                        row.setCompoundDrawablePadding(size / 2);
                        return row;
                    }
                };
                DialogUtil.showStyled(dialog.setAdapter(adapter, (d, index) -> {
                    button.setEnabled(false);
                    builtIns.setSelectionRequired(false);
                    for (int i = 0; i < builtIns.getChildCount(); i++) builtIns.getChildAt(i).setEnabled(false);
                    AppExecutors.io().execute(() -> {
                        boolean imported = ThemePacks.importAndSelect(app, entries.get(index));
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            button.setEnabled(true);
                            for (int i = 0; i < builtIns.getChildCount(); i++) builtIns.getChildAt(i).setEnabled(true);
                            if (!imported) {
                                builtIns.setSelectionRequired(ThemePacks.active(activity) == null);
                                MpFeedback.show(activity, activity.getString(R.string.installed_theme_import_failed), null);
                                return;
                            }
                            builtIns.clearChecked();
                            updateInstalledThemeButton(activity, valueView, ThemePacks.active(activity));
                            refreshTheme.run();
                        });
                    });
                }));
            });
        });
    }
}
