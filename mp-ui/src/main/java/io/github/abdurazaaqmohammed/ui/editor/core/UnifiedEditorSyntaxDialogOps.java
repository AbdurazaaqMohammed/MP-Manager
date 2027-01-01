package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.List;

/** Syntax export/delete dialog flows extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorSyntaxDialogOps {
    private UnifiedEditorSyntaxDialogOps() { }

    static ImageButton createSyntaxActionButton(UnifiedEditorFragment fragment, @NonNull Context context, int iconRes,
            int contentDescRes, int iconColor, int borderlessBgRes) {
        int size = UnifiedEditorSyntaxCatalog.dpToPx(context, 48);
        int pad = UnifiedEditorSyntaxCatalog.dpToPx(context, 12);
        ImageButton button = new ImageButton(context);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        button.setPadding(pad, pad, pad, pad);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setImageResource(iconRes);
        button.setColorFilter(iconColor);
        button.setContentDescription(fragment.getString(contentDescRes));
        button.setFocusable(false);
        if (borderlessBgRes != 0) button.setBackgroundResource(borderlessBgRes);
        return button;
    }

    static void showExportFormatDialog(UnifiedEditorFragment fragment, @NonNull UnifiedEditorFragment.SyntaxEntry entry) {
        if (entry.scope == null) return;
        String[] formats = {
                fragment.getString(R.string.syntax_export_format_json),
                fragment.getString(R.string.syntax_export_format_mtsx)
        };
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.syntax_export_format_title)
                .setItems(formats, (d, which) -> launchSyntaxExport(fragment, entry, which == 1))
                .setNegativeButton(R.string.cancel, null));
        UnifiedEditorFragmentMergeHelper.applyFontToListRows(dialog);
    }

    private static void launchSyntaxExport(UnifiedEditorFragment fragment,
            @NonNull UnifiedEditorFragment.SyntaxEntry entry, boolean asMtsx) {
        if (entry.scope == null) return;
        fragment.pendingExportSyntaxScope = entry.scope;
        fragment.pendingExportSyntaxLabel = entry.label;
        fragment.pendingExportSyntaxCustom = entry.custom;
        fragment.pendingExportAsMtsx = asMtsx;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE,
                CustomSyntaxManager.suggestedExportFileName(entry.label, asMtsx));
        try {
            fragment.syntaxExportLauncher.launch(intent);
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Failed to launch syntax export picker", e);
            if (fragment.getActivity() != null) {
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.syntax_export_failed), null);
            }
        }
    }

    static void confirmDeleteSyntax(UnifiedEditorFragment fragment, @NonNull UnifiedEditorFragment.SyntaxEntry entry,
            @NonNull List<UnifiedEditorFragment.SyntaxEntry> entries,
            @NonNull int[] selectedIndex, @NonNull ArrayAdapter<UnifiedEditorFragment.SyntaxEntry> adapter) {
        if (entry.scope == null) return;
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.syntax_delete)
                .setMessage(fragment.getString(R.string.syntax_delete_confirm, entry.label))
                .setPositiveButton(R.string.syntax_delete, (d, which) ->
                        performDeleteSyntax(fragment, entry, entries, selectedIndex, adapter))
                .setNegativeButton(R.string.cancel, null));
    }

    private static void performDeleteSyntax(UnifiedEditorFragment fragment,
            @NonNull UnifiedEditorFragment.SyntaxEntry entry,
            @NonNull List<UnifiedEditorFragment.SyntaxEntry> entries,
            @NonNull int[] selectedIndex, @NonNull ArrayAdapter<UnifiedEditorFragment.SyntaxEntry> adapter) {
        Context ctx = fragment.getContext();
        if (ctx == null || entry.scope == null) return;
        if (entry.custom) {
            CustomSyntaxManager.deleteCustomSyntax(ctx, entry.scope);
        } else {
            CustomSyntaxManager.hideBuiltInSyntax(ctx, entry.label);
        }
        String currentScope = fragment.currentEffectiveScope(ctx);
        boolean deletedWasActive = entry.scope.equals(currentScope);
        entries.remove(entry);
        if (deletedWasActive) {
            String nextScope = UnifiedEditorSyntaxCatalog.hasSyntaxScope(entries, entry.scope)
                    ? entry.scope
                    : resolveFallbackScopeAfterDelete(fragment, ctx, entry.scope);
            fragment.syntaxPolicy.onViewDestroyed();
            UnifiedEditorSyntaxApplyOps.applySyntax(fragment, nextScope);
            selectedIndex[0] = UnifiedEditorSyntaxCatalog.indexOfSyntaxScope(entries, nextScope);
        } else {
            selectedIndex[0] = UnifiedEditorSyntaxCatalog.indexOfSyntaxScope(entries, currentScope);
        }
        adapter.notifyDataSetChanged();
        if (fragment.getActivity() != null) {
            MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.syntax_deleted, entry.label), null);
        }
    }

    @Nullable
    private static String resolveFallbackScopeAfterDelete(UnifiedEditorFragment fragment,
            @NonNull Context context, @NonNull String deletedScope) {
        if (fragment.isSmali) {
            return CustomSyntaxManager.isBuiltInHidden(context, "Smali") ? null : "source.smali";
        }
        String fallback = UnifiedEditorSyntaxApplyOps.resolveAutoScope(fragment);
        return deletedScope.equals(fallback) ? null : fallback;
    }
}