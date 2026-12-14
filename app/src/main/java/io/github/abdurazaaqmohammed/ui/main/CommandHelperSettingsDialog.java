package io.github.abdurazaaqmohammed.ui.main;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDivider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager;
import io.github.abdurazaaqmohammed.feature.text.ProfileManager.Profile;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

public class CommandHelperSettingsDialog extends DialogFragment {
    private ProfileManager profileManager;
    private List<Profile> profiles;
    private ArrayAdapter<String> listAdapter;
    private ListView profileListView;
    public Runnable onProfilesChanged;

    private void feedback(CharSequence message) {
        android.app.Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        android.app.Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity.getString(resId));
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (onProfilesChanged != null) onProfilesChanged.run();
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        Context activityContext = requireContext();
        profileManager = new ProfileManager(activityContext);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activityContext);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activityContext);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(dialogContext, 16);
        root.setPadding(padding, padding, padding, padding);

        MaterialCheckBox autoCopyCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.auto_copy), prefs.getBoolean("auto_copy", false),
                checked -> prefs.edit().putBoolean("auto_copy", checked).apply());
        root.addView(autoCopyCheck);

        TextView autoCopyDesc = new TextView(dialogContext);
        autoCopyDesc.setText(R.string.auto_copy_desc);
        autoCopyDesc.setTextAppearance(android.R.style.TextAppearance_Small);
        autoCopyDesc.setTextColor(onSurfaceVariant(dialogContext));
        AppFont.applyTo(autoCopyDesc);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.setMargins(dp(dialogContext, 32), 0, 0, dp(dialogContext, 8));
        root.addView(autoCopyDesc, descParams);
        root.addView(divider(dialogContext));

        TextView profilesTitle = new TextView(dialogContext);
        profilesTitle.setText(R.string.profiles);
        profilesTitle.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        profilesTitle.setTypeface(profilesTitle.getTypeface(), android.graphics.Typeface.BOLD);
        AppFont.applyTo(profilesTitle);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.setMargins(dp(dialogContext, 4), dp(dialogContext, 12), 0, dp(dialogContext, 4));
        root.addView(profilesTitle, titleParams);

        loadProfiles();
        listAdapter = new ArrayAdapter<>(dialogContext, R.layout.dropdownitem,
                android.R.id.text1, getProfileNames()) {
            @NonNull
            @Override
            public View getView(int pos, View convertView, @NonNull ViewGroup parent) {
                View view = super.getView(pos, convertView, parent);
                if (view instanceof TextView text) {
                    text.setText(profiles.get(pos).name);
                    text.setPadding(dp(dialogContext, 16), dp(dialogContext, 12),
                            dp(dialogContext, 16), dp(dialogContext, 12));
                    AppFont.applyTo(text);
                }
                return view;
            }
        };
        profileListView = new ListView(dialogContext);
        profileListView.setAdapter(listAdapter);
        profileListView.setOnItemClickListener((parent, view, position, id) -> showEditDialog(position));
        profileListView.setOnItemLongClickListener((parent, view, position, id) -> {
            showDeleteDialog(position);
            return true;
        });
        int maxListHeight = Math.min(dp(dialogContext, 280), Math.round(
                dialogContext.getResources().getDisplayMetrics().heightPixels * 0.32f));
        int listHeight = Math.min(maxListHeight,
                Math.max(dp(dialogContext, 96), profiles.size() * dp(dialogContext, 56)));
        root.addView(profileListView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));
        profileListView.setOnTouchListener((view, event) -> {
            ViewParent parent = view.getParent();
            if (parent == null) return false;
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                parent.requestDisallowInterceptTouchEvent(
                        view.canScrollVertically(1) || view.canScrollVertically(-1));
            } else if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                    || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                parent.requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        MaterialButton addButton = UiButtons.create(
                dialogContext, R.string.add_profile, R.drawable.add_24px, UiButtons.Variant.TONAL);
        AppFont.applyTo(addButton);
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.setMargins(0, dp(dialogContext, 8), 0, 0);
        addButton.setOnClickListener(v -> showAddDialog());
        root.addView(addButton, addParams);

        ScrollView managerScroll = boundedScroll(dialogContext, root, 0.72f, 560);
        builder.setTitle(R.string.settings)
                .setView(managerScroll)
                .setPositiveButton(R.string.close, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> DialogUtil.keepButtonsHorizontal(dialog));
        return dialog;
    }

    private void loadProfiles() { profiles = profileManager.getProfiles(); }

    private List<String> getProfileNames() {
        List<String> names = new ArrayList<>();
        for (Profile profile : profiles) names.add(profile.name);
        return names;
    }

    private void refreshList() {
        loadProfiles();
        listAdapter.clear();
        for (String name : getProfileNames()) listAdapter.add(name);
        listAdapter.notifyDataSetChanged();
    }

    private void showAddDialog() {
        showProfileDialog(-1, null, null);
    }

    private void showEditDialog(int index) {
        Profile profile = profiles.get(index);
        showProfileDialog(index, profile.name, profile.command);
    }

    private void showProfileDialog(int index, String existingName, String existingCommand) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        builder.setTitle(index < 0 ? R.string.add_profile : R.string.edit_profile);

        LinearLayout fields = new LinearLayout(dialogContext);
        fields.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(dialogContext, 16);
        fields.setPadding(padding, padding, padding, padding);

        TextInputLayout nameLayout = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.profile_name), null, false);
        TextInputEditText nameInput = (TextInputEditText) nameLayout.getEditText();
        if (existingName != null) nameInput.setText(existingName);
        fields.addView(nameLayout);

        TextInputLayout commandLayout = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.command_template_hint), null, true);
        TextInputEditText commandInput = (TextInputEditText) commandLayout.getEditText();
        commandInput.setSingleLine(false);
        commandInput.setLines(3);
        if (existingCommand != null) commandInput.setText(existingCommand);
        LinearLayout.LayoutParams commandParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        commandParams.topMargin = dp(dialogContext, 8);
        fields.addView(commandLayout, commandParams);

        MaterialButton helpButton = UiButtons.create(dialogContext, R.string.placeholder_help,
                R.drawable.baseline_info_24, UiButtons.Variant.OUTLINED);
        AppFont.applyTo(helpButton);
        LinearLayout.LayoutParams helpParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        helpParams.topMargin = dp(dialogContext, 8);
        fields.addView(helpButton, helpParams);
        helpButton.setOnClickListener(v -> showPlaceholderHelp(dialogContext));

        builder.setView(boundedScroll(dialogContext, fields, 0.62f, 440));
        builder.setPositiveButton(R.string.save, (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            String command = commandInput.getText().toString().trim();
            if (TextUtils.isEmpty(name)) {
                feedback(R.string.command_helper_name_empty);
                return;
            }
            if (TextUtils.isEmpty(command)) {
                feedback(R.string.command_helper_template_empty);
                return;
            }
            if (index < 0) profileManager.addProfile(new Profile(name, command));
            else profileManager.updateProfile(index, new Profile(name, command));
            refreshList();
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        if (index >= 0) {
            builder.setNeutralButton(R.string.delete, (dialog, which) -> showDeleteDialog(index));
        }
        DialogUtil.showHorizontal(builder);
    }

    private void showPlaceholderHelp(Context parentDialogContext) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(parentDialogContext);
        Context dialogContext = builder.getContext();
        LinearLayout rows = new LinearLayout(dialogContext);
        rows.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(dialogContext, 12);
        rows.setPadding(padding, padding, padding, padding);

        String[][] items = new String[][]{
                {"%FPATH%", "%FPATH% - " + getString(R.string.full_file_path_safe)},
                {"%FILE%", "%FILE% - " + getString(R.string.full_file_path_raw)},
                {"%FNAME%", "%FNAME% - " + getString(R.string.fn_with_extension)},
                {"%NAME%", "%NAME% - " + getString(R.string.fn_without_extension)},
                {"%EXT%", "%EXT% - " + getString(R.string.extension_only)},
        };

        for (int i = 0; i < items.length; i++) {
            String token = items[i][0];
            LinearLayout row = new LinearLayout(dialogContext);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView description = new TextView(dialogContext);
            description.setText(items[i][1]);
            description.setTextColor(onSurfaceColor(dialogContext));
            AppFont.applyTo(description);
            row.addView(description, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            MaterialButton copyButton = UiButtons.create(dialogContext, android.R.string.copy,
                    UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(copyButton);
            AppFont.applyTo(copyButton);
            copyButton.setOnClickListener(view -> {
                ClipboardManager clipboard = (ClipboardManager)
                        dialogContext.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("placeholder", token));
                feedback(getString(R.string.copied_to_clipboard, token));
            });
            row.addView(copyButton);

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = dp(dialogContext, 4);
            rowParams.bottomMargin = dp(dialogContext, 4);
            rows.addView(row, rowParams);
            if (i < items.length - 1) rows.addView(divider(dialogContext));
        }

        TextView example = new TextView(dialogContext);
        example.setText(getString(R.string.example_x, "java -jar tool.jar -i %FPATH% -o %NAME%_modified.%EXT%"));
        example.setTextColor(onSurfaceVariant(dialogContext));
        AppFont.applyTo(example);
        LinearLayout.LayoutParams exampleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exampleParams.topMargin = dp(dialogContext, 12);
        rows.addView(example, exampleParams);

        builder.setTitle(R.string.command_template_placeholders)
                .setView(boundedScroll(dialogContext, rows, 0.66f, 480))
                .setPositiveButton(R.string.close, null);
        DialogUtil.showHorizontal(builder);
    }

    private void showDeleteDialog(int index) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        builder.setTitle(R.string.delete_profile)
                .setMessage(dialogContext.getString(R.string.delete_confirm, profiles.get(index).name))
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    profileManager.deleteProfile(index);
                    refreshList();
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showHorizontal(builder);
    }

    private static MaterialDivider divider(Context context) {
        MaterialDivider divider = new MaterialDivider(context);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return divider;
    }

    private static ScrollView boundedScroll(Context context, View content,
                                            float screenFraction, int maxHeightDp) {
        BoundedScrollView scroll = new BoundedScrollView(context,
                Math.min(dp(context, maxHeightDp), Math.round(
                        context.getResources().getDisplayMetrics().heightPixels * screenFraction)));
        scroll.setFillViewport(false);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private static int onSurfaceColor(Context context) {
        int surface = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurface, 0xFFFFFFFF);
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, surface);
    }

    private static int onSurfaceVariant(Context context) {
        return MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, onSurfaceColor(context));
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, context.getResources().getDisplayMetrics()));
    }

    private static final class BoundedScrollView extends ScrollView {
        private final int maxHeight;

        BoundedScrollView(Context context, int maxHeight) {
            super(context);
            this.maxHeight = maxHeight;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            if (mode == MeasureSpec.UNSPECIFIED || size > maxHeight) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
