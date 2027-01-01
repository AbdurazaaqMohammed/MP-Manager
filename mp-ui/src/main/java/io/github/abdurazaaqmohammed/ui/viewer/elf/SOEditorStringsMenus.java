package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

/**
 * String sort and filter popup menus for SOEditorStringsTab.
 * Extracted from SOEditorStringsTab. W-13 satellite shrink.
 */
final class SOEditorStringsMenus {
    // ---- String sort / filter popup menus ----

    static void showStringSortMenu(SOEditorActivity activity, SOEditorStringsTab tab) {
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        List<String> items = new ArrayList<>();
        items.add(activity.getString(R.string.so_editor_sort_address));
        items.add(activity.getString(R.string.so_editor_strings_sort_content));
        items.add(activity.getString(R.string.so_editor_strings_sort_size));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.getString(R.string.so_editor_strings_sort_title));
        int checked = tab.sstrSortMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            tab.sstrSortMode = which;
            d.dismiss();
            tab.rebuildStringList(activity);
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(builder);
    }

    static void showStringFilterMenu(SOEditorActivity activity, SOEditorStringsTab tab) {
        List<String> items = new ArrayList<>();
        items.add(activity.getString(R.string.so_editor_strings_filter_all));
        items.add(activity.getString(R.string.so_editor_strings_filter_with_va));
        items.add(activity.getString(R.string.so_editor_strings_filter_off_only));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(R.string.filter_strings);
        int checked = tab.sstrFilterMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            tab.sstrFilterMode = which;
            d.dismiss();
            tab.rebuildStringList(activity);
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(builder);
    }
}
