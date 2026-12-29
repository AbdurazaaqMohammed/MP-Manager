package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SavedDictionaryHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.AutoTranslateClient;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Service options and replace dialog builders for TranslationModeActivity.
 * Host state and callbacks arrive as explicit parameters.
 */
public final class TranslationModeActivityMergeHelperService {

    private TranslationModeActivityMergeHelperService() {
    }

    public interface ReplaceExecutor {
        int apply(String find, String replace, boolean matchCase, boolean regex, boolean exact, Pattern pattern);
    }

    /** Service options: provider, endpoint, API key, model, saved dictionary, target info,
     *  and privacy warning. Passing a runnable runs it after the config is saved. */
    public static void showServiceOptionsDialog(Activity activity, UiStorePort.Store prefs,
                                                File dictDir, String language, Runnable onConfigured) {
        String[] displayNames = providerDisplayNames(activity);
        int provider = prefs.getInt(TranslationModeActivity.PREF_AT_PROVIDER, AutoTranslateClient.DEFAULT_PROVIDER);
        if (provider < 0 || provider >= displayNames.length) {
            provider = AutoTranslateClient.DEFAULT_PROVIDER;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout providerLayout = MpFields.exposedSelect(dialogContext,
                activity.getString(R.string.translation_provider), displayNames, provider, null);
        final EditText providerEdit = providerLayout.getEditText();
        LinearLayout.LayoutParams providerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        providerParams.topMargin = Extensions.dp2px(dialogContext, 0);
        root.addView(providerLayout, providerParams);

        List<File> allDicts = SavedDictionaryHelper.listAllDictionaries(dictDir);
        List<String> dictLabels = new ArrayList<>(allDicts.size() + 1);
        List<String> dictValues = new ArrayList<>(allDicts.size() + 1);
        dictLabels.add(activity.getString(R.string.translation_dict_all));
        dictValues.add(SavedDictionaryHelper.ALL_DICTIONARIES);
        for (File f : allDicts) {
            dictLabels.add(f.getName());
            dictValues.add(f.getName());
        }
        String savedDict = prefs.getString(TranslationModeActivity.PREF_AT_DICTIONARY,
                SavedDictionaryHelper.ALL_DICTIONARIES);
        int dictSel = dictValues.indexOf(savedDict);
        if (dictSel < 0) dictSel = 0;

        TextInputLayout dictionaryLayout = MpFields.exposedSelect(dialogContext,
                activity.getString(R.string.translation_dictionary_source),
                dictLabels.toArray(new String[0]), dictSel, null);
        final EditText dictionaryView = dictionaryLayout.getEditText();
        LinearLayout.LayoutParams dictionaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dictionaryParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(dictionaryLayout, dictionaryParams);

        TextInputLayout endpointLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_endpoint), null, false);
        final EditText endpointInput = endpointLayout.getEditText();
        endpointInput.setText(prefs.getString(TranslationModeActivity.PREF_AT_ENDPOINT,
                AutoTranslateClient.defaultEndpoint(provider)));
        endpointInput.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams endpointParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        endpointParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(endpointLayout, endpointParams);

        TextInputLayout keyLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_api_key), null, false);
        final EditText keyInput = keyLayout.getEditText();
        keyInput.setText(prefs.getString(TranslationModeActivity.PREF_AT_KEY, ""));
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AppFont.applyTo(keyInput);
        LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(keyLayout, keyParams);

        TextInputLayout modelLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_model), null, false);
        final EditText modelInput = modelLayout.getEditText();
        modelInput.setText(prefs.getString(TranslationModeActivity.PREF_AT_MODEL, "gpt-4o-mini"));
        modelInput.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams modelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modelParams.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(modelLayout, modelParams);

        TextView warning = smallLabel(dialogContext);
        warning.setText(R.string.translation_warning);
        warning.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorError, 0xFFB3261E));
        warning.setPadding(0, Extensions.dp2px(dialogContext, 8), 0, 0);
        root.addView(warning);

        TextView targetInfo = smallLabel(dialogContext);
        targetInfo.setText(activity.getString(R.string.translation_target_info, language));
        targetInfo.setPadding(0, Extensions.dp2px(dialogContext, 4), 0, 0);
        root.addView(targetInfo);

        Runnable syncProviderUi = () -> {
            int p = resolveProviderIndex(displayNames, providerEdit.getText().toString());
            if (p < 0) return;
            boolean isDict = p == AutoTranslateClient.PROVIDER_DICTIONARY;
            dictionaryLayout.setVisibility(isDict ? View.VISIBLE : View.GONE);
            endpointLayout.setVisibility(isDict ? View.GONE : View.VISIBLE);
            boolean needsKey = !isDict && p != AutoTranslateClient.PROVIDER_GOOGLE_WEB;
            keyLayout.setVisibility(needsKey ? View.VISIBLE : View.GONE);
            warning.setVisibility(isDict ? View.GONE : View.VISIBLE);
            targetInfo.setVisibility(isDict ? View.GONE : View.VISIBLE);
            boolean showModel = !isDict && (p == AutoTranslateClient.PROVIDER_OPENAI
                    || p == AutoTranslateClient.PROVIDER_YANDEX
                    || p == AutoTranslateClient.PROVIDER_BAIDU
                    || p == AutoTranslateClient.PROVIDER_PLUGIN);
            modelLayout.setVisibility(showModel ? View.VISIBLE : View.GONE);
            if (!isDict && endpointLayout.getEditText() != null
                    && endpointLayout.getEditText().getText().length() == 0) {
                endpointLayout.getEditText().setText(AutoTranslateClient.defaultEndpoint(p));
            }
        };
        providerEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                syncProviderUi.run();
            }
        });
        syncProviderUi.run();

        TranslationModeActivityMergeHelper.applyDialogInsets(builder, dialogContext);

        final AlertDialog dialog = builder
                .setTitle(R.string.translation_service_options)
                .setView(TranslationModeActivityMergeHelper.boundedDialogScroll(dialogContext, root))
                .setPositiveButton(R.string.save, (d, w) -> {
                    int p = resolveProviderIndex(displayNames, providerEdit.getText().toString());
                    if (p < 0) p = AutoTranslateClient.DEFAULT_PROVIDER;
                    int chosenDictIdx = dictLabels.indexOf(dictionaryView.getText().toString());
                    String chosenDict = chosenDictIdx >= 0
                            ? dictValues.get(chosenDictIdx)
                            : SavedDictionaryHelper.ALL_DICTIONARIES;
                    prefs.edit()
                            .putInt(TranslationModeActivity.PREF_AT_PROVIDER, p)
                            .putString(TranslationModeActivity.PREF_AT_ENDPOINT,
                                    String.valueOf(endpointInput.getText()).trim())
                            .putString(TranslationModeActivity.PREF_AT_KEY,
                                    String.valueOf(keyInput.getText()).trim())
                            .putString(TranslationModeActivity.PREF_AT_MODEL,
                                    String.valueOf(modelInput.getText()).trim())
                            .putString(TranslationModeActivity.PREF_AT_DICTIONARY, chosenDict)
                            .apply();
                    MpFeedback.show(activity, activity.getString(R.string.translation_service_saved), null);
                    if (onConfigured != null) onConfigured.run();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        TranslationModeActivityMergeHelper.applyChrome(dialog);
    }

    public static void showReplaceDialog(Activity activity, ReplaceExecutor replaceExecutor,
                                         Consumer<String> toastText, Runnable markDirty,
                                         BiConsumer<TextInputLayout, PatternSyntaxException> onInvalidRegex) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        container.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout findLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.find), null, false);
        final EditText findInput = findLayout.getEditText();
        findInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(findLayout);
        container.addView(findLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextInputLayout replaceLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.replace_with), null, false);
        final EditText replaceInput = replaceLayout.getEditText();
        replaceInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(replaceLayout);
        LinearLayout.LayoutParams repLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        repLp.topMargin = Extensions.dp2px(dialogContext, 8);
        container.addView(replaceLayout, repLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox matchCaseBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        matchCaseBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(matchCaseBox);
        final MaterialCheckBox regexBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_regex), false, null);
        regexBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(regexBox);
        container.addView(optionsRow1);

        final MaterialCheckBox exactBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exactly), false, null);
        container.addView(exactBox);

        TranslationModeActivityMergeHelper.applyDialogInsets(builder, dialogContext);

        AlertDialog dialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(TranslationModeActivityMergeHelper.boundedDialogScroll(dialogContext, container))
                .setPositiveButton(R.string.replace, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        TranslationModeActivityMergeHelper.applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = String.valueOf(findInput.getText());
            String replace = String.valueOf(replaceInput.getText());
            if (find.isEmpty()) {
                MpFields.setError(findLayout, activity.getString(R.string.dex_search_find_empty));
                toastText.accept(activity.getString(R.string.dex_search_find_empty));
                return;
            }
            Pattern compiledPattern = null;
            if (regexBox.isChecked()) {
                try {
                    compiledPattern = Pattern.compile(find,
                            matchCaseBox.isChecked() ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    onInvalidRegex.accept(findLayout, e);
                    return;
                }
            }
            int count = replaceExecutor.apply(find, replace,
                    matchCaseBox.isChecked(), regexBox.isChecked(), exactBox.isChecked(),
                    compiledPattern);
            if (count < 0) return;
            dialog.dismiss();
            if (count == 0) {
                toastText.accept(activity.getString(R.string.translation_nothing_matched));
            } else {
                markDirty.run();
                toastText.accept(activity.getString(R.string.translation_replaced, count));
            }
        });
    }

    private static String[] providerDisplayNames(Activity activity) {
        String[] names = new String[AutoTranslateClient.PROVIDER_COUNT];
        for (int i = 0; i < AutoTranslateClient.PROVIDER_NAMES.length; i++) {
            names[i] = i == AutoTranslateClient.PROVIDER_DICTIONARY
                    ? activity.getString(R.string.translation_provider_dictionary)
                    : AutoTranslateClient.PROVIDER_NAMES[i];
        }
        return names;
    }

    private static int resolveProviderIndex(String[] displayNames, String value) {
        int idx = indexIn(displayNames, value);
        return idx >= 0 ? idx : indexIn(AutoTranslateClient.PROVIDER_NAMES, value);
    }

    private static int indexIn(String[] array, String value) {
        for (int i = 0; i < array.length; i++) {
            if (array[i].equalsIgnoreCase(value)) return i;
        }
        return -1;
    }

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }
}
