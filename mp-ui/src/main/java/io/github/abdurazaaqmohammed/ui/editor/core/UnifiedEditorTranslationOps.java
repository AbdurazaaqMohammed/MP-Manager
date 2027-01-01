package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Intent;
import android.content.pm.ResolveInfo;

import androidx.appcompat.app.AlertDialog;

import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Translation-services dialog extracted from UnifiedEditorFragment (W-13 pass 2). */
final class UnifiedEditorTranslationOps {

    private UnifiedEditorTranslationOps() {
    }

    private static List<ResolveInfo> queryTranslationServices(UnifiedEditorFragment fragment) {
        if (UnifiedEditorFragment.translationServicesOverrideForTest != null) {
            List<ResolveInfo> override = UnifiedEditorFragment.translationServicesOverrideForTest.get();
            return override != null ? override : Collections.emptyList();
        }
        Intent intent = new Intent("android.intent.action.PROCESS_TEXT");
        intent.addCategory("android.intent.category.DEFAULT");
        intent.setType("text/plain");
        return fragment.packageManager.queryIntentActivities(intent, 0);
    }

    static void showAvailableTranslationDlg(UnifiedEditorFragment fragment) {
        final List<ResolveInfo> resolveInfoList = queryTranslationServices(fragment);
        if (resolveInfoList.isEmpty()) {
            MpFeedback.show(fragment.requireActivity(), fragment.requireActivity().getString(R.string.translation_no_services), null);
            return;
        }
        String currentPkg = fragment.sharedPreferences.getString("selectedPackage", "");
        final String[] selectedPackage = { currentPkg };
        int selectedIndex = -1;
        String[] items = new String[resolveInfoList.size()];
        for (int i = 0; i < resolveInfoList.size(); i++) {
            ResolveInfo ri = resolveInfoList.get(i);
            String pkg = ri.activityInfo.packageName;
            items[i] = ri.activityInfo.applicationInfo.loadLabel(fragment.packageManager) + " - " + ri.loadLabel(fragment.packageManager);
            if (pkg.equals(currentPkg)) {
                selectedIndex = i;
            }
        }
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.available_tl)
                .setSingleChoiceItems(items, selectedIndex, (d, which) -> {
                    selectedPackage[0] = resolveInfoList.get(which).activityInfo.packageName;
                })
                .setPositiveButton(R.string.save, (d, which) -> {
                    if (selectedPackage[0] == null || selectedPackage[0].isEmpty()) {
                        MpFeedback.show(fragment.requireActivity(), fragment.requireActivity().getString(R.string.translation_select_app), null);
                        return;
                    }
                    fragment.preferencesEditor.putString("selectedPackage", selectedPackage[0]);
                    fragment.preferencesEditor.apply();
                    MpFeedback.show(fragment.requireActivity(), fragment.requireActivity().getString(R.string.translation_service_saved), null);
                })
                .setNegativeButton(android.R.string.cancel, null));
        UnifiedEditorFragmentMergeHelper.applyFontToListRows(dialog);
    }

}