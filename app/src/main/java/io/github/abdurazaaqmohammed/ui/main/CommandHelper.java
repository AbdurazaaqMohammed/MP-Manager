package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDivider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager.Profile;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;

public class CommandHelper {

    private final MainActivity context;

    public CommandHelper(MainActivity context) {
        this.context = context;
    }

    public void showCommandHelperDialog(ArrayList<String> filePaths) {
        if (filePaths == null || filePaths.isEmpty()) return;
        ProfileManager chPm = new ProfileManager(context);
        List<Profile> profiles = chPm.getProfiles();
        if (profiles.isEmpty()) {
            DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(R.string.no_profiles)
                    .setMessage(R.string.no_profiles_msg)
                    .setPositiveButton(R.string.settings, (d, w) -> new CommandHelperSettingsDialog().show(context.getSupportFragmentManager(), "CommandHelperSettings"))
                    .setNegativeButton(android.R.string.cancel, null));
            return;
        }
        if (filePaths.size() > 1) showMultiFileCommandDialog(profiles, filePaths, chPm);
        else buildAndShowCommandDialog(profiles, filePaths, true, chPm);
    }

    private void showMultiFileCommandDialog(List<Profile> profiles, ArrayList<String> filePaths, ProfileManager chPm) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        builder.setTitle(R.string.multiple_files);
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        layout.setPadding(pad, pad, pad, pad);
        MaterialCheckBox sameProfileCb = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.use_same_profile), true, null);
        layout.addView(sameProfileCb);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.copy, (d, w) -> buildAndShowCommandDialog(profiles, filePaths, sameProfileCb.isChecked(), chPm));
        builder.setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private static class ProfileSelection {
        TextInputLayout field;
        int index;

        ProfileSelection(int index) {
            this.index = index;
        }
    }

    private static class CmdViewHolder {
        LinearLayout card;
        TextView fileLabel;
        ProfileSelection selection;
        TextView cmdText;
        MaterialButton copyBtn;
        MaterialButton termuxBtn;
        String filePath;
    }

    private void buildAndShowCommandDialog(List<Profile> profiles, ArrayList<String> filePaths, boolean sameProfile, ProfileManager chPm) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean autoCopy = prefs.getBoolean("auto_copy", false);
        int lastProfileIdx = safeProfileIndex(prefs.getInt("last_profile_idx", 0), profiles.size());
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        builder.setTitle(R.string.command_helper);
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);
        boolean multipleFiles = filePaths.size() > 1;
        ArrayList<Profile> mutableProfiles = new ArrayList<>(profiles);
        ProfileSelection sharedSelection = sameProfile && multipleFiles
                ? new ProfileSelection(lastProfileIdx) : null;
        List<CmdViewHolder> holders = new ArrayList<>();
        Runnable updateCommands = () -> {
            for (CmdViewHolder holder : holders) {
                int index = sharedSelection != null ? sharedSelection.index : holder.selection.index;
                boolean hasProfile = index >= 0 && index < mutableProfiles.size();
                holder.cmdText.setText(hasProfile
                        ? mutableProfiles.get(index).getGeneratedCommand(holder.filePath) : "");
                holder.copyBtn.setEnabled(hasProfile);
                holder.termuxBtn.setEnabled(hasProfile);
            }
        };
        MpFields.ValueListener<Integer> onSelected = index -> {
            updateCommands.run();
            prefs.edit().putInt("last_profile_idx", index).apply();
        };
        if (sharedSelection != null) {
            root.addView(createProfileSelect(dialogContext, mutableProfiles, sharedSelection, onSelected));
            root.addView(spacer(dialogContext, dp(8)));
        }
        for (int i = 0; i < filePaths.size(); i++) {
            String fp = filePaths.get(i);
            CmdViewHolder h = new CmdViewHolder();
            h.filePath = fp;
            h.card = new LinearLayout(dialogContext);
            h.card.setOrientation(LinearLayout.VERTICAL);
            h.card.setPadding(0, dp(4), 0, dp(4));
            if (multipleFiles) {
                h.fileLabel = new TextView(dialogContext);
                h.fileLabel.setText((i + 1) + ". " + new File(fp).getName());
                h.fileLabel.setTextAppearance(dialogContext, android.R.style.TextAppearance_Small);
                AppFont.applyTo(h.fileLabel);
                h.card.addView(h.fileLabel);
            }
            if (sharedSelection == null) {
                h.selection = new ProfileSelection(lastProfileIdx);
                h.card.addView(createProfileSelect(dialogContext, mutableProfiles, h.selection, onSelected));
            }
            h.cmdText = new TextView(dialogContext);
            h.cmdText.setTextAppearance(dialogContext, android.R.style.TextAppearance_Medium);
            // Command previews retain their deliberate monospace presentation.
            h.cmdText.setTypeface(Typeface.MONOSPACE);
            h.cmdText.setPadding(0, dp(4), 0, dp(4));
            h.cmdText.setTextIsSelectable(true);
            h.card.addView(h.cmdText);
            ResponsiveButtonBar btnRow = new ResponsiveButtonBar(dialogContext);
            btnRow.setGapsDp(8, 6);
            btnRow.setPadding(0, UiButtons.dp(context, 4), 0, 0);

            h.copyBtn = UiButtons.create(
                    dialogContext,
                    multipleFiles ? (dialogContext.getString(android.R.string.copy) + " #" + (i + 1)) : dialogContext.getString(android.R.string.copy),
                    R.drawable.ic_copy,
                    UiButtons.Variant.OUTLINED);
            btnRow.addView(h.copyBtn);

            h.termuxBtn = UiButtons.create(
                    dialogContext,
                    dialogContext.getString(R.string.termux),
                    R.drawable.terminal_24px,
                    UiButtons.Variant.TONAL);
            btnRow.addView(h.termuxBtn);
            h.card.addView(btnRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(h.card);
            if (i < filePaths.size() - 1) root.addView(divider(dialogContext));
            holders.add(h);
        }
        final MaterialButton copyAllBtn;
        final MaterialButton termuxAllBtn;
        if (multipleFiles) {
            root.addView(spacer(dialogContext, dp(8)));
            ResponsiveButtonBar multiBtnRow = new ResponsiveButtonBar(dialogContext);
            multiBtnRow.setGapsDp(8, 6);
            copyAllBtn = UiButtons.create(
                    dialogContext, R.string.copy_all, R.drawable.ic_copy, UiButtons.Variant.OUTLINED);
            multiBtnRow.addView(copyAllBtn);
            termuxAllBtn = UiButtons.create(
                    dialogContext, R.string.run_all_in_termux, R.drawable.terminal_24px, UiButtons.Variant.TONAL);
            multiBtnRow.addView(termuxAllBtn);
            root.addView(multiBtnRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            copyAllBtn.setOnClickListener(v -> {
                StringBuilder sb = new StringBuilder();
                for (CmdViewHolder hldr : holders) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(hldr.cmdText.getText());
                }
                CopyUtil.copyToClipboard(context, sb);
            });
            termuxAllBtn.setOnClickListener(v -> {
                for (CmdViewHolder hldr : holders) {
                    String cmd = hldr.cmdText.getText().toString();
                    if (!cmd.isEmpty()) runInTermux(cmd);
                }
            });
        } else {
            copyAllBtn = null;
            termuxAllBtn = null;
        }
        root.addView(spacer(dialogContext, dp(8)));
        MaterialButton manageBtn = UiButtons.create(
                dialogContext, R.string.manage_profiles, R.drawable.baseline_settings_24, UiButtons.Variant.OUTLINED);
        root.addView(manageBtn);
        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(root);
        builder.setView(scroll);
        builder.setNegativeButton(R.string.close, null);
        AlertDialog mainDialog = DialogUtil.showHorizontal(builder);

        Runnable refreshCallback = () -> {
            if (!mainDialog.isShowing()) return;
            List<Profile> freshProfiles = chPm.getProfiles();
            mutableProfiles.clear();
            mutableProfiles.addAll(freshProfiles);
            for (CmdViewHolder h : holders) {
                if (h.selection != null) {
                    refreshProfileSelect(dialogContext, mutableProfiles, h.selection, onSelected);
                }
            }
            if (sharedSelection != null) {
                refreshProfileSelect(dialogContext, mutableProfiles, sharedSelection, onSelected);
            }
            updateCommands.run();
            if (copyAllBtn != null) copyAllBtn.setEnabled(!mutableProfiles.isEmpty());
            if (termuxAllBtn != null) termuxAllBtn.setEnabled(!mutableProfiles.isEmpty());
            prefs.edit().putInt("last_profile_idx", Math.max(0,
                    safeProfileIndex(prefs.getInt("last_profile_idx", 0), mutableProfiles.size()))).apply();
        };

        manageBtn.setOnClickListener(v -> {
            CommandHelperSettingsDialog settingsDialog = new CommandHelperSettingsDialog();
            settingsDialog.onProfilesChanged = refreshCallback;
            settingsDialog.show(context.getSupportFragmentManager(), "CommandHelperSettings");
        });

        for (CmdViewHolder h : holders) {
            h.copyBtn.setOnClickListener(v -> CopyUtil.copyToClipboard(context, h.cmdText.getText()));
            h.termuxBtn.setOnClickListener(v -> {
                String cmd = h.cmdText.getText().toString();
                if (!cmd.isEmpty()) runInTermux(cmd);
            });
        }
        updateCommands.run();
        // Spinner previously persisted this through its initial selection callback.
        prefs.edit().putInt("last_profile_idx", Math.max(0, lastProfileIdx)).apply();
        if (autoCopy && !holders.isEmpty()) {
            CopyUtil.copyToClipboard(context, holders.get(0).cmdText.getText());
        }
    }

    private TextInputLayout createProfileSelect(Context dialogContext, List<Profile> profiles,
                                                ProfileSelection selection,
                                                MpFields.ValueListener<Integer> onSelected) {
        selection.index = safeProfileIndex(selection.index, profiles.size());
        String[] names = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) names[i] = profiles.get(i).name;
        selection.field = MpFields.exposedSelect(dialogContext,
                dialogContext.getString(R.string.select_profile), names, selection.index, index -> {
                    if (index < 0 || index >= profiles.size()) return;
                    selection.index = index;
                    onSelected.onChanged(index);
                });
        selection.field.setEnabled(!profiles.isEmpty());
        if (profiles.isEmpty()) {
            ((MaterialAutoCompleteTextView) selection.field.getEditText())
                    .setText(dialogContext.getString(R.string.no_profiles), false);
        }
        return selection.field;
    }

    private void refreshProfileSelect(Context dialogContext, List<Profile> profiles,
                                      ProfileSelection selection,
                                      MpFields.ValueListener<Integer> onSelected) {
        TextInputLayout previous = selection.field;
        ((MaterialAutoCompleteTextView) previous.getEditText()).dismissDropDown();
        ViewGroup parent = (ViewGroup) previous.getParent();
        int position = parent.indexOfChild(previous);
        ViewGroup.LayoutParams params = previous.getLayoutParams();
        parent.removeView(previous);
        // MpFields owns a non-filtering, fixed-entry adapter; replace the field
        // so reopening the menu exposes the complete refreshed profile list.
        parent.addView(createProfileSelect(dialogContext, profiles, selection, onSelected), position, params);
    }

    private static int safeProfileIndex(int index, int size) {
        return size == 0 ? -1 : Math.max(0, Math.min(index, size - 1));
    }

    private void runInTermux(String command) {
        try {
            context.getPackageManager().getPackageInfo("com.termux", PackageManager.GET_ACTIVITIES);
        } catch (PackageManager.NameNotFoundException e) {
            DialogUtil.showHorizontal(BaseDialog.builder(context)
                    .setTitle(R.string.command_helper)
                    .setMessage(R.string.termux_no)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.get_termux, (dialog, which) -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-app/releases")))));
            return;
        }
        Intent intent = new Intent();
        intent.setClassName("com.termux", "com.termux.app.RunCommandService");
        intent.setAction("com.termux.RUN_COMMAND");
        intent.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", command + "; exec bash"});
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", false);
        intent.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0");
        try {
            context.startService(intent);
        } catch (SecurityException e) {
            DialogUtil.showHorizontal(BaseDialog.builder(context).setMessage(R.string.termux_perm).setTitle(context.rss.getString(R.string.permissions)).setPositiveButton(android.R.string.ok, (dialog, which) -> context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.getPackageName())))).setNegativeButton(android.R.string.cancel, null));
        } catch (IllegalStateException ise) {
            // This can happen if Termux is force stopped even if you granted draw over other apps permission
            context.startActivity(new Intent().setClassName("com.termux", "com.termux.app.TermuxActivity"));
            context.handler.postDelayed(() -> context.startService(intent), 2000);
        }
    }

    private View spacer(Context dialogContext, int height) {
        View v = new View(dialogContext);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        return v;
    }

    private View divider(Context dialogContext) {
        MaterialDivider divider = new MaterialDivider(dialogContext);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return divider;
    }

    private int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
