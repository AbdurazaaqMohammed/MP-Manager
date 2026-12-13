package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.jasm.ClassAnnotationEditor;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Lists class, field and method annotations and edits one scalar element value
 * at a time. Arrays, enums and nested annotations stay read-only. Saves go
 * through the annotation engine with its atomic replace and one-time .bak.
 */
public class ClassAnnotationEditActivity extends BaseActivity {

    public static final String EXTRA_PATH = "class_annotation_path";
    public static final String EXTRA_LABEL = "class_annotation_label";

    private LinearLayout list;
    private File file;
    private boolean saving;
    @Nullable
    private AlertDialog activeDialog;

    public static Intent intent(Context context, File file, @Nullable String label) {
        Intent intent = new Intent(context, ClassAnnotationEditActivity.class);
        intent.putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_LABEL, label);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_class_annotation_edit);

        MaterialToolbar toolbar = findViewById(R.id.classAnnotationToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());

        list = findViewById(R.id.classAnnotationList);
        String path = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PATH);
        String label = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LABEL);
        if (label != null && !label.isEmpty()) toolbar.setSubtitle(label);
        if (path == null) {
            showText(getString(R.string.class_file_unreadable, getString(R.string.cannot_open_item)));
            return;
        }
        file = new File(path);
        reload();
    }

    @Override
    protected void onDestroy() {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = null;
        super.onDestroy();
    }

    private void reload() {
        list.removeAllViews();
        showText(getString(R.string.class_file_loading));
        AppExecutors.io().execute(() -> {
            List<ClassAnnotationEditor.Entry> entries = null;
            String failure = null;
            try {
                entries = ClassAnnotationEditor.list(file);
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            List<ClassAnnotationEditor.Entry> result = entries;
            String finalFailure = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (finalFailure != null) {
                    list.removeAllViews();
                    showText(getString(R.string.class_file_unreadable, finalFailure));
                    return;
                }
                render(result);
            });
        });
    }

    private void render(List<ClassAnnotationEditor.Entry> entries) {
        list.removeAllViews();
        if (entries.isEmpty()) {
            showText(getString(R.string.jasm_annotations_none));
            return;
        }
        for (ClassAnnotationEditor.Entry entry : entries) {
            if (entry.header) {
                addHeader(entry.display + (entry.reason == null ? "" : "  [" + entry.reason + "]"),
                        entry.editable);
            } else {
                addRow(entry);
            }
        }
    }

    private void addHeader(String text, boolean editable) {
        TextView header = new TextView(this);
        header.setText(text);
        header.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        header.setTextColor(MaterialColors.getColor(header,
                editable ? com.google.android.material.R.attr.colorPrimary
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
        int pad = dp(16);
        header.setPadding(pad, dp(14), pad, dp(4));
        AppFont.applyTo(header);
        list.addView(header);
    }

    private void addRow(ClassAnnotationEditor.Entry entry) {
        TextView row = new TextView(this);
        row.setText("    " + entry.display);
        row.setTypeface(Typeface.MONOSPACE);
        row.setTextSize(13);
        row.setTextColor(MaterialColors.getColor(row,
                entry.editable ? com.google.android.material.R.attr.colorOnSurface
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        int horizontal = dp(16);
        row.setPadding(horizontal, dp(9), horizontal, dp(9));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (entry.editable) {
            row.setBackgroundResource(selectableBackground());
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> showEditor(entry));
        } else if (entry.reason != null) {
            row.setContentDescription(entry.reason);
        }
        AppFont.applyTo(row);
        list.addView(row);
    }

    private void showText(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(MaterialColors.getColor(view,
                com.google.android.material.R.attr.colorOnSurface));
        int pad = dp(16);
        view.setPadding(pad, pad, pad, pad);
        AppFont.applyTo(view);
        list.addView(view);
    }

    private void showEditor(ClassAnnotationEditor.Entry entry) {
        if (saving) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int horizontal = dp(20);
        root.setPadding(horizontal, dp(8), horizontal, 0);
        TextInputLayout inputBox = MpFields.outlinedText(dialogContext, entry.elementName, null, false);
        EditText input = inputBox.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setTypeface(Typeface.MONOSPACE);
        input.setText(ClassAnnotationEditor.valueText(entry.value));
        input.setSelection(input.getText().length());
        AppFont.applyTo(input);
        root.addView(inputBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Bound measurement because AppCompat replaces custom-view LayoutParams.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout initially reserves only the footer minimum.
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
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = DialogUtil.showHorizontal(builder
                .setTitle(entry.elementName + " : " + kindName(entry.value))
                .setMessage(R.string.jasm_annotations_note)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) ->
                        saveValue(entry, input.getText().toString())));
        applyChrome(activeDialog);
    }

    private void saveValue(ClassAnnotationEditor.Entry entry, String text) {
        saving = true;
        AppExecutors.io().execute(() -> {
            String failure = null;
            try {
                ClassAnnotationEditor.save(file, entry, text);
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String finalFailure = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                saving = false;
                if (finalFailure != null) {
                    MpFeedback.show(this,
                            getString(R.string.jasm_annotations_save_failed, finalFailure), null);
                    return;
                }
                MpFeedback.show(this, getString(R.string.jasm_annotations_saved), null);
                reportSavedFile();
                reload();
            });
        });
    }

    /**
     * Hands the saved staged copy to the viewer. The viewer decides whether it
     * has an archive context; the archive prompt stays with the opener.
     */
    private void reportSavedFile() {
        if (file == null) return;
        Intent result = new Intent();
        result.setData(Uri.fromFile(file));
        Intent source = getIntent();
        String zip = source == null ? null
                : source.getStringExtra(ClassFileViewerActivity.EXTRA_ZIP_FILE);
        String entry = source == null ? null
                : source.getStringExtra(ClassFileViewerActivity.EXTRA_ZIP_ENTRY);
        if (zip != null) result.putExtra(ClassFileViewerActivity.EXTRA_ZIP_FILE, zip);
        if (entry != null) result.putExtra(ClassFileViewerActivity.EXTRA_ZIP_ENTRY, entry);
        setResult(RESULT_OK, result);
    }

    private static String kindName(Object value) {
        if (value == null) return "value";
        if (value instanceof org.objectweb.asm.Type) return "class";
        if (value instanceof String) return "String";
        return value.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
    }

    private int selectableBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return value.resourceId;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
