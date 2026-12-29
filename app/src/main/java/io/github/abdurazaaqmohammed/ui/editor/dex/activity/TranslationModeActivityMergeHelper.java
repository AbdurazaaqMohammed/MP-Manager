package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONObject;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Dialog builders and shared dialog chrome helpers for TranslationModeActivity.
 * Method bodies move from TranslationModeActivity with host state passed in.
 */
public final class TranslationModeActivityMergeHelper {

    private TranslationModeActivityMergeHelper() {
    }

    public interface TranslateSingleAction {
        void translate(String original, EditText target, Button button);
    }

    /** MT-style: original read-only on top, editable translation below, and a
     *  Translate button that fills the field via the configured API service. */
    public static void showEditDialog(Activity activity, int index, String original,
                                      String pendingValue, int onSurfaceColor,
                                      Consumer<String> onSave,
                                      TranslateSingleAction translateAction,
                                      Consumer<String> launchAppAction) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        final TextView originalView = new TextView(dialogContext);
        originalView.setText(original);
        originalView.setTextIsSelectable(true);
        originalView.setTextColor(onSurfaceColor);
        AppFont.applyTo(originalView);

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        container.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);
        container.addView(originalView);

        TextInputLayout translationBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_hint), null, true);
        final EditText translationInput = translationBox.getEditText();
        translationInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        translationInput.setHorizontallyScrolling(false);
        translationInput.setMinLines(3);
        translationInput.setMaxLines(6);
        translationInput.setVerticalScrollBarEnabled(true);
        translationInput.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        AppFont.applyTo(translationInput);
        translationInput.setOnTouchListener((v, event) -> {
            if (v.getParent() != null) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                } else if (v.canScrollVertically(-1) || v.canScrollVertically(1)) {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                }
            }
            return false;
        });
        translationInput.setText(pendingValue);
        translationInput.setSelection(translationInput.getText().length());
        LinearLayout.LayoutParams translationParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        translationParams.topMargin = Extensions.dp2px(dialogContext, 8);
        container.addView(translationBox, translationParams);

        LinearLayout translationActions = new LinearLayout(dialogContext);
        translationActions.setOrientation(LinearLayout.HORIZONTAL);
        int actionGap = Extensions.dp2px(dialogContext, 8);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actionParams.setMarginEnd(actionGap);
        MaterialButton apiTranslateButton = UiButtons.create(dialogContext, "API",
                R.drawable.ic_translate_mt, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(apiTranslateButton);
        translationActions.addView(apiTranslateButton, actionParams);

        MaterialButton appTranslateButton = UiButtons.create(dialogContext, R.string.app,
                R.drawable.ic_translate_mt, UiButtons.Variant.PRIMARY);
        AppFont.applyTo(appTranslateButton);
        LinearLayout.LayoutParams appActionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        translationActions.addView(appTranslateButton, appActionParams);
        container.addView(translationActions);

        NestedScrollView scroll = boundedDialogScroll(dialogContext, container);
        applyDialogInsets(builder, dialogContext);

        final AlertDialog dialog = builder
                .setTitle(activity.getString(R.string.translation_string_n, index + 1))
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            onSave.accept(translationInput.getText().toString());
            dialog.dismiss();
        });
        apiTranslateButton.setOnClickListener(v ->
                translateAction.translate(original, translationInput, apiTranslateButton));
        appTranslateButton.setOnClickListener(v -> launchAppAction.accept(original));
        showKeyboard(activity, translationInput);
    }

    public static void showFilterDialog(Activity activity, StringAdapter adapter,
                                        UiStorePort.Store prefs, String filterHistoryKey,
                                        String prefLastFilter,
                                        BiConsumer<TextInputLayout, PatternSyntaxException> onInvalidRegex,
                                        Consumer<String> onFilterHistory) {
        String lastSpecJson = prefs.getString(prefLastFilter, null);

        StringAdapter.FilterSpec activeSpec = adapter.getCurrentSpec();
        StringAdapter.FilterSpec last = (activeSpec != null && activeSpec.active) ? activeSpec : null;
        if (last == null && lastSpecJson != null) {
            try {
                JSONObject json = new JSONObject(lastSpecJson);
                last = new StringAdapter.FilterSpec();
                last.query = json.optString("q", "");
                last.status = json.optInt("status", 0);
                last.exclude = json.optBoolean("exclude", false);
                last.matchCase = json.optBoolean("mc", false);
                last.regex = json.optBoolean("re", false);
                last.exact = json.optBoolean("ex", false);
            } catch (Exception ignored) {
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout queryLayout = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_filter_query), null, false);
        final EditText queryView = queryLayout.getEditText();
        queryView.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(queryLayout);
        queryView.setText(last != null ? last.query : "");
        root.addView(queryLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String[] scopes = {activity.getString(R.string.translation_scope_all),
                activity.getString(R.string.translation_scope_translated),
                activity.getString(R.string.translation_scope_untranslated)};
        int scopeIndex = last != null ? Math.max(0, Math.min(scopes.length - 1, last.status)) : 0;
        TextInputLayout scopeLayout = MpFields.exposedSelect(dialogContext,
                activity.getString(R.string.translation_filter_scope), scopes, scopeIndex,
                position -> { /* no side effects needed; status derived from text at Apply as before */ });
        final EditText scopeEdit = scopeLayout.getEditText();
        LinearLayout.LayoutParams scopeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scopeLp.topMargin = Extensions.dp2px(dialogContext, 8);
        root.addView(scopeLayout, scopeLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox excludeBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exclude),
                last != null && last.exclude, null);
        excludeBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(excludeBox);
        final MaterialCheckBox caseBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case),
                last != null && last.matchCase, null);
        caseBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(caseBox);
        root.addView(optionsRow1);

        LinearLayout optionsRow2 = new LinearLayout(dialogContext);
        optionsRow2.setOrientation(LinearLayout.HORIZONTAL);
        final MaterialCheckBox regexBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_regex),
                last != null && last.regex, null);
        regexBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(regexBox);
        final MaterialCheckBox exactBox = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.translation_exactly),
                last != null && last.exact, null);
        exactBox.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(exactBox);
        root.addView(optionsRow2);

        NestedScrollView scroll = boundedDialogScroll(dialogContext, root);
        applyDialogInsets(builder, dialogContext);

        AlertDialog dialog = builder
                .setTitle(R.string.filter_strings)
                .setView(scroll)
                .setPositiveButton(R.string.apply, null)
                .setNegativeButton(R.string.clear, (d, w) -> {
                    adapter.applyFilter(new StringAdapter.FilterSpec());
                    prefs.edit().remove(prefLastFilter).apply();
                })
                .create();
        SearchHistoryDropdown.attach(queryLayout, queryView, filterHistoryKey, activity, dialog);
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String rawQuery = String.valueOf(queryView.getText());
            if (regexBox.isChecked() && !rawQuery.isEmpty()) {
                try {
                    Pattern.compile(rawQuery,
                            caseBox.isChecked() ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                } catch (PatternSyntaxException e) {
                    onInvalidRegex.accept(queryLayout, e);
                    return;
                }
            }
            StringAdapter.FilterSpec spec = new StringAdapter.FilterSpec();
            spec.query = rawQuery;
            String scope = String.valueOf(scopeEdit.getText());
            spec.status = scope.equals(scopes[1]) ? 1 : scope.equals(scopes[2]) ? 2 : 0;
            spec.exclude = excludeBox.isChecked();
            spec.matchCase = caseBox.isChecked();
            spec.regex = regexBox.isChecked();
            spec.exact = exactBox.isChecked();
            spec.active = !spec.query.isEmpty() || spec.status != 0;
            try {
                adapter.applyFilter(spec);
            } catch (PatternSyntaxException e) {
                onInvalidRegex.accept(queryLayout, e);
                return;
            }
            onFilterHistory.accept(spec.query);
            try {
                JSONObject json = new JSONObject();
                json.put("q", spec.query);
                json.put("status", spec.status);
                json.put("exclude", spec.exclude);
                json.put("mc", spec.matchCase);
                json.put("re", spec.regex);
                json.put("ex", spec.exact);
                prefs.edit().putString(prefLastFilter, json.toString()).apply();
            } catch (Exception ignored) {
            }
            dialog.dismiss();
        });
        showKeyboard(activity, queryView);
    }

    public static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public static NestedScrollView boundedDialogScroll(Context dialogContext, View content) {
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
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
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(content, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    public static void applyDialogInsets(MaterialAlertDialogBuilder builder, Context dialogContext) {
        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
    }

    public static void showKeyboard(Context context, EditText editText) {
        editText.requestFocus();
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT);
    }
}
