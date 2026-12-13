package io.github.abdurazaaqmohammed.re.compare;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Options dialog shown before launching ARSC comparison: displays the old (left)
 * and new (right) files with a swap button plus persistent ARSC compare options.
 */
public class CompareArscOptionsDialog {

    private static final String KEY_IGNORE_RESOURCE_IDS = "cmp_arsc_ignore_resource_ids";
    private static final String KEY_INCLUDE_TYPE_INFO = "cmp_arsc_include_type_info";
    private static final String KEY_INCLUDE_STRING_POOL = "cmp_arsc_include_string_pool";

    private final Context context;
    private File left;
    private File right;
    private String leftLabel;
    private String rightLabel;

    public CompareArscOptionsDialog(Context context, File file1, File file2) {
        this(context, file1, file2, null, null);
    }

    public CompareArscOptionsDialog(Context context, File file1, File file2,
                                    @Nullable String label1, @Nullable String label2) {
        this.context = context;
        this.left = file1;
        this.right = file2;
        this.leftLabel = TextUtils.isEmpty(label1) ? file1.getName() : label1;
        this.rightLabel = TextUtils.isEmpty(label2) ? file2.getName() : label2;
    }

    public void show() {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_compare_arsc_options, null);
        TextView oldName = view.findViewById(R.id.cmp_arsc_old_name);
        TextView newName = view.findViewById(R.id.cmp_arsc_new_name);
        View exchange = view.findViewById(R.id.cmp_arsc_exchange);
        CheckBox ignoreIds = view.findViewById(R.id.cb_arsc_ignore_resource_ids);
        CheckBox includeTypeInfo = view.findViewById(R.id.cb_arsc_include_type_info);
        CheckBox includeStringPool = view.findViewById(R.id.cb_arsc_include_string_pool);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        ignoreIds.setChecked(prefs.getBoolean(KEY_IGNORE_RESOURCE_IDS, true));
        includeTypeInfo.setChecked(prefs.getBoolean(KEY_INCLUDE_TYPE_INFO, true));
        includeStringPool.setChecked(prefs.getBoolean(KEY_INCLUDE_STRING_POOL, false));
        ignoreIds.setOnCheckedChangeListener((b, checked) ->
                prefs.edit().putBoolean(KEY_IGNORE_RESOURCE_IDS, checked).apply());
        includeTypeInfo.setOnCheckedChangeListener((b, checked) ->
                prefs.edit().putBoolean(KEY_INCLUDE_TYPE_INFO, checked).apply());
        includeStringPool.setOnCheckedChangeListener((b, checked) ->
                prefs.edit().putBoolean(KEY_INCLUDE_STRING_POOL, checked).apply());

        Runnable refresh = () -> {
            oldName.setText(leftLabel);
            newName.setText(rightLabel);
        };
        refresh.run();
        exchange.setOnClickListener(v -> {
            File swapFile = left;
            left = right;
            right = swapFile;
            String swapLabel = leftLabel;
            leftLabel = rightLabel;
            rightLabel = swapLabel;
            refresh.run();
        });

        DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.compare_arsc)
                .setView(view)
                .setPositiveButton(R.string.compare_arsc, (dialog, which) -> {
                    prefs.edit()
                            .putBoolean(KEY_IGNORE_RESOURCE_IDS, ignoreIds.isChecked())
                            .putBoolean(KEY_INCLUDE_TYPE_INFO, includeTypeInfo.isChecked())
                            .putBoolean(KEY_INCLUDE_STRING_POOL, includeStringPool.isChecked())
                            .apply();
                    ArscCompareEngine.Options options = new ArscCompareEngine.Options(
                            ignoreIds.isChecked(),
                            includeTypeInfo.isChecked(),
                            includeStringPool.isChecked());
                    context.startActivity(CompareDexActivity.intentForArsc(
                            context, left, right, leftLabel, rightLabel, options));
                })
                .setNegativeButton(android.R.string.cancel, null));
    }
}
