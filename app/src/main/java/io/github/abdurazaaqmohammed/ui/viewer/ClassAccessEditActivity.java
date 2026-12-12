package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.jasm.ClassAccessEditor;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Lists the class header and its fields and methods, and edits the access
 * flags of one row at a time. Only flags that leave existing code untouched
 * are offered; the class file is rewritten atomically with a one-time .bak.
 */
public class ClassAccessEditActivity extends BaseActivity {

    public static final String EXTRA_PATH = "class_access_path";
    public static final String EXTRA_LABEL = "class_access_label";

    private static final int[] VISIBILITY_BITS = {
            org.objectweb.asm.Opcodes.ACC_PUBLIC,
            org.objectweb.asm.Opcodes.ACC_PRIVATE,
            org.objectweb.asm.Opcodes.ACC_PROTECTED
    };

    private LinearLayout list;
    private File file;
    private boolean saving;
    @Nullable
    private AlertDialog activeDialog;

    public static Intent intent(Context context, File file, @Nullable String label) {
        Intent intent = new Intent(context, ClassAccessEditActivity.class);
        intent.putExtra(EXTRA_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_LABEL, label);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_class_access_edit);

        MaterialToolbar toolbar = findViewById(R.id.classAccessToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());

        list = findViewById(R.id.classAccessList);
        String path = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PATH);
        String label = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_LABEL);
        if (label != null && !label.isEmpty()) toolbar.setSubtitle(label);
        if (path == null) {
            showText(getString(R.string.class_file_unreadable, getString(R.string.cannot_open_item)),
                    false);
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
        showText(getString(R.string.class_file_loading), false);
        AppExecutors.io().execute(() -> {
            List<ClassAccessEditor.Entry> entries = null;
            String failure = null;
            try {
                entries = ClassAccessEditor.list(file);
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            List<ClassAccessEditor.Entry> result = entries;
            String finalFailure = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (finalFailure != null) {
                    list.removeAllViews();
                    showText(getString(R.string.class_file_unreadable, finalFailure), false);
                    return;
                }
                render(result);
            });
        });
    }

    private void render(List<ClassAccessEditor.Entry> entries) {
        list.removeAllViews();
        int fields = 0;
        int methods = 0;
        for (ClassAccessEditor.Entry entry : entries) {
            if (entry.target == ClassAccessEditor.Target.FIELD) fields++;
            if (entry.target == ClassAccessEditor.Target.METHOD) methods++;
        }
        boolean classHeader = true;
        boolean fieldsHeader = true;
        boolean methodsHeader = true;
        for (ClassAccessEditor.Entry entry : entries) {
            if (entry.target == ClassAccessEditor.Target.CLASS && classHeader) {
                addHeader(getString(R.string.jasm_access_section_class));
                classHeader = false;
            } else if (entry.target == ClassAccessEditor.Target.FIELD && fieldsHeader) {
                addHeader(getString(R.string.jasm_access_section_fields, fields));
                fieldsHeader = false;
            } else if (entry.target == ClassAccessEditor.Target.METHOD && methodsHeader) {
                addHeader(getString(R.string.jasm_access_section_methods, methods));
                methodsHeader = false;
            }
            addRow(entry);
        }
    }

    private void addHeader(String text) {
        TextView header = new TextView(this);
        header.setText(text);
        header.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge);
        header.setTextColor(MaterialColors.getColor(header,
                com.google.android.material.R.attr.colorPrimary));
        int pad = dp(16);
        header.setPadding(pad, dp(14), pad, dp(4));
        AppFont.applyTo(header);
        list.addView(header);
    }

    private void addRow(ClassAccessEditor.Entry entry) {
        TextView row = new TextView(this);
        row.setText(entry.display);
        row.setTypeface(Typeface.MONOSPACE);
        row.setTextSize(13);
        row.setTextColor(MaterialColors.getColor(row,
                entry.editable
                        ? com.google.android.material.R.attr.colorOnSurface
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
            row.setOnClickListener(v -> showFlags(entry));
        } else if (entry.reason != null) {
            row.setContentDescription(entry.reason);
        }
        AppFont.applyTo(row);
        list.addView(row);
    }

    private void showText(String text, boolean editable) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(MaterialColors.getColor(view,
                com.google.android.material.R.attr.colorOnSurface));
        int pad = dp(16);
        view.setPadding(pad, pad, pad, pad);
        view.setTextIsSelectable(editable);
        AppFont.applyTo(view);
        list.addView(view);
    }

    private void showFlags(ClassAccessEditor.Entry entry) {
        if (saving) return;
        int[] bits = flagBits(entry.target);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        MaterialCheckBox[] boxes = new MaterialCheckBox[bits.length];
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        int horizontal = dp(16);
        int top = dp(4);
        box.setPadding(horizontal, top, horizontal, 0);
        for (int i = 0; i < bits.length; i++) {
            MaterialCheckBox check = MpFields.checkBox(dialogContext,
                    flagLabel(entry.target, bits[i]), (entry.access & bits[i]) != 0, null);
            boxes[i] = check;
            box.addView(check);
        }
        for (int i = 0; i < bits.length; i++) {
            if (!isVisibility(bits[i])) continue;
            final int index = i;
            boxes[i].setOnCheckedChangeListener((button, checked) -> {
                if (!checked) return;
                for (int other = 0; other < boxes.length; other++) {
                    if (other != index && isVisibility(bits[other]) && boxes[other].isChecked()) {
                        boxes[other].setChecked(false);
                    }
                }
            });
        }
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
        scroll.addView(box, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        activeDialog = DialogUtil.showHorizontal(builder
                .setTitle(entry.display)
                .setMessage(R.string.jasm_access_note)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    int requested = 0;
                    for (int i = 0; i < bits.length; i++) {
                        if (boxes[i].isChecked()) requested |= bits[i];
                    }
                    saveFlags(entry, requested);
                }));
        applyChrome(activeDialog);
    }

    private void saveFlags(ClassAccessEditor.Entry entry, int requested) {
        saving = true;
        AppExecutors.io().execute(() -> {
            String failure = null;
            try {
                ClassAccessEditor.save(file, entry.target, entry.name, entry.descriptor, requested);
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String finalFailure = failure;
            AppExecutors.runOnUiIfAlive(this, () -> {
                saving = false;
                if (finalFailure != null) {
                    MpFeedback.show(this,
                            getString(R.string.jasm_access_save_failed, finalFailure), null);
                    return;
                }
                MpFeedback.show(this, getString(R.string.jasm_access_saved), null);
                reportSavedFile();
                reload();
            });
        });
    }

    /**
     * Hands the saved staged copy to the viewer, like the method and
     * annotation editors, so archive-backed edits reach the write-back
     * prompt instead of dying in the cache copy.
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

    private int[] flagBits(ClassAccessEditor.Target target) {
        switch (target) {
            case CLASS:
                return new int[]{
                        org.objectweb.asm.Opcodes.ACC_PUBLIC,
                        org.objectweb.asm.Opcodes.ACC_FINAL,
                        org.objectweb.asm.Opcodes.ACC_SYNTHETIC
                };
            case FIELD:
                return new int[]{
                        org.objectweb.asm.Opcodes.ACC_PUBLIC,
                        org.objectweb.asm.Opcodes.ACC_PRIVATE,
                        org.objectweb.asm.Opcodes.ACC_PROTECTED,
                        org.objectweb.asm.Opcodes.ACC_VOLATILE,
                        org.objectweb.asm.Opcodes.ACC_TRANSIENT,
                        org.objectweb.asm.Opcodes.ACC_SYNTHETIC
                };
            default:
                return new int[]{
                        org.objectweb.asm.Opcodes.ACC_PUBLIC,
                        org.objectweb.asm.Opcodes.ACC_PRIVATE,
                        org.objectweb.asm.Opcodes.ACC_PROTECTED,
                        org.objectweb.asm.Opcodes.ACC_FINAL,
                        org.objectweb.asm.Opcodes.ACC_SYNCHRONIZED,
                        org.objectweb.asm.Opcodes.ACC_BRIDGE,
                        org.objectweb.asm.Opcodes.ACC_VARARGS,
                        org.objectweb.asm.Opcodes.ACC_STRICT,
                        org.objectweb.asm.Opcodes.ACC_SYNTHETIC
                };
        }
    }

    private String flagLabel(ClassAccessEditor.Target target, int bit) {
        if (bit == org.objectweb.asm.Opcodes.ACC_PUBLIC) {
            return getString(R.string.jasm_flag_public);
        }
        if (bit == org.objectweb.asm.Opcodes.ACC_PRIVATE) {
            return getString(R.string.jasm_flag_private);
        }
        if (bit == org.objectweb.asm.Opcodes.ACC_PROTECTED) {
            return getString(R.string.jasm_flag_protected);
        }
        if (bit == org.objectweb.asm.Opcodes.ACC_FINAL) {
            return getString(R.string.jasm_flag_final);
        }
        if (bit == org.objectweb.asm.Opcodes.ACC_SYNTHETIC) {
            return getString(R.string.jasm_flag_synthetic);
        }
        if (target == ClassAccessEditor.Target.METHOD) {
            if (bit == org.objectweb.asm.Opcodes.ACC_SYNCHRONIZED) {
                return getString(R.string.jasm_flag_synchronized);
            }
            if (bit == org.objectweb.asm.Opcodes.ACC_BRIDGE) {
                return getString(R.string.jasm_flag_bridge);
            }
            if (bit == org.objectweb.asm.Opcodes.ACC_VARARGS) {
                return getString(R.string.jasm_flag_varargs);
            }
            return getString(R.string.jasm_flag_strict);
        }
        if (bit == org.objectweb.asm.Opcodes.ACC_VOLATILE) {
            return getString(R.string.jasm_flag_volatile);
        }
        return getString(R.string.jasm_flag_transient);
    }

    private static boolean isVisibility(int bit) {
        for (int visibility : VISIBILITY_BITS) if (visibility == bit) return true;
        return false;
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
