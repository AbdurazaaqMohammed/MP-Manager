package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** Builds the syntax chooser dialog for {@link UnifiedEditorFragment}. */
final class UnifiedEditorDialogHelper {

    private UnifiedEditorDialogHelper() {}

    static void showSyntaxDialog(final UnifiedEditorFragment host) {
        Context ctx = host.requireContext();
        List<UnifiedEditorFragment.SyntaxEntry> entries = UnifiedEditorFragment.buildVisibleSyntaxEntries(ctx);
        String activeScope = host.currentEffectiveScope(ctx);
        final int[] selectedIndex = { UnifiedEditorFragment.indexOfSyntaxScope(entries, activeScope) };
        final AlertDialog[] hostDialog = new AlertDialog[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctx);
        Context dialogContext = builder.getContext();

        ArrayAdapter<UnifiedEditorFragment.SyntaxEntry> adapter = new ArrayAdapter<UnifiedEditorFragment.SyntaxEntry>(dialogContext, 0, entries) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                Context itemCtx = parent.getContext();
                LinearLayout row;
                UnifiedEditorFragment.SyntaxRowHolder holder;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof UnifiedEditorFragment.SyntaxRowHolder) {
                    row = (LinearLayout) convertView;
                    holder = (UnifiedEditorFragment.SyntaxRowHolder) convertView.getTag();
                } else {
                    row = new LinearLayout(itemCtx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPaddingRelative(UnifiedEditorFragment.dpToPx(itemCtx, 16), UnifiedEditorFragment.dpToPx(itemCtx, 4),
                            UnifiedEditorFragment.dpToPx(itemCtx, 8), UnifiedEditorFragment.dpToPx(itemCtx, 4));
                    row.setMinimumHeight(UnifiedEditorFragment.dpToPx(itemCtx, 48));
                    int rowBg = UnifiedEditorFragment.resolveThemeResource(itemCtx, android.R.attr.selectableItemBackground);
                    if (rowBg != 0) row.setBackgroundResource(rowBg);

                    RadioButton radio = new RadioButton(itemCtx);
                    radio.setLayoutParams(new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    radio.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                    AppFont.applyTo(radio);
                    radio.setTextColor(UnifiedEditorFragment.resolveThemeColor(itemCtx, android.R.attr.textColorPrimary, 0xFF000000));
                    radio.setClickable(false);
                    radio.setFocusable(false);
                    radio.setFocusableInTouchMode(false);
                    radio.setBackground(null);

                    int iconColor = UnifiedEditorFragment.resolveThemeColor(itemCtx, android.R.attr.textColorSecondary, 0xFF757575);
                    int borderlessBg = UnifiedEditorFragment.resolveThemeResource(
                            itemCtx, android.R.attr.selectableItemBackgroundBorderless);
                    ImageButton btnExport = host.createSyntaxActionButton(
                            itemCtx, R.drawable.save_24px, R.string.syntax_export, iconColor, borderlessBg);
                    ImageButton btnDelete = host.createSyntaxActionButton(
                            itemCtx, R.drawable.baseline_delete_24, R.string.syntax_delete, iconColor, borderlessBg);

                    row.addView(radio);
                    row.addView(btnExport);
                    row.addView(btnDelete);
                    holder = new UnifiedEditorFragment.SyntaxRowHolder(radio, btnExport, btnDelete);
                    row.setTag(holder);
                }

                UnifiedEditorFragment.SyntaxEntry entry = getItem(position);
                if (entry == null) return row;

                holder.radio.setText(entry.label);
                holder.radio.setChecked(position == selectedIndex[0]);
                int actionVisibility = entry.scope != null ? View.VISIBLE : View.GONE;
                holder.btnExport.setVisibility(actionVisibility);
                holder.btnDelete.setVisibility(actionVisibility);

                row.setOnClickListener(v -> {
                    selectedIndex[0] = position;
                    if (hostDialog[0] != null) hostDialog[0].dismiss();
                    host.applySyntax(entry.scope);
                    if (host.getActivity() != null) {
                        MpFeedback.show(host.requireActivity(),
                                host.getString(R.string.syntax_set_to, entry.label), null);
                    }
                });
                holder.btnExport.setOnClickListener(v -> host.showExportFormatDialog(entry));
                holder.btnDelete.setOnClickListener(v ->
                        host.confirmDeleteSyntax(entry, entries, selectedIndex, this));
                return row;
            }
        };

        LinearLayout headerRow = new LinearLayout(dialogContext);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPaddingRelative(UnifiedEditorFragment.dpToPx(dialogContext, 24), UnifiedEditorFragment.dpToPx(dialogContext, 18),
                UnifiedEditorFragment.dpToPx(dialogContext, 16), UnifiedEditorFragment.dpToPx(dialogContext, 8));

        TextView titleView = new TextView(dialogContext);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleView.setText(R.string.choose_syntax);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleView.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        AppFont.applyTo(titleView);
        titleView.setTextColor(UnifiedEditorFragment.resolveThemeColor(dialogContext, android.R.attr.textColorPrimary, 0xFF000000));
        headerRow.addView(titleView);

        int accentColor = UnifiedEditorFragment.resolveThemeColor(dialogContext, androidx.appcompat.R.attr.colorPrimary,
                UnifiedEditorFragment.resolveThemeColor(dialogContext, android.R.attr.colorAccent, 0xFF1976D2));
        LinearLayout importBtn = new LinearLayout(dialogContext);
        importBtn.setOrientation(LinearLayout.HORIZONTAL);
        importBtn.setGravity(Gravity.CENTER_VERTICAL);
        importBtn.setClickable(true);
        importBtn.setFocusable(true);
        importBtn.setMinimumHeight(UnifiedEditorFragment.dpToPx(dialogContext, 48));
        importBtn.setContentDescription(host.getString(R.string.syntax_import));
        importBtn.setPaddingRelative(UnifiedEditorFragment.dpToPx(dialogContext, 10), UnifiedEditorFragment.dpToPx(dialogContext, 6),
                UnifiedEditorFragment.dpToPx(dialogContext, 12), UnifiedEditorFragment.dpToPx(dialogContext, 6));
        int itemBg = UnifiedEditorFragment.resolveThemeResource(dialogContext, android.R.attr.selectableItemBackground);
        if (itemBg != 0) importBtn.setBackgroundResource(itemBg);

        ImageView importIcon = new ImageView(dialogContext);
        int iconSize = UnifiedEditorFragment.dpToPx(dialogContext, 18);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(UnifiedEditorFragment.dpToPx(dialogContext, 4));
        importIcon.setLayoutParams(iconLp);
        importIcon.setImageResource(R.drawable.add_24px);
        importIcon.setColorFilter(accentColor);
        importBtn.addView(importIcon);

        TextView importLabel = new TextView(dialogContext);
        importLabel.setText(R.string.imports);
        importLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        importLabel.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        AppFont.applyTo(importLabel);
        importLabel.setTextColor(accentColor);
        importBtn.addView(importLabel);

        importBtn.setOnClickListener(v -> {
            host.pendingSyntaxImportRefresh = () -> {
                Context aliveCtx = host.getContext();
                if (aliveCtx == null) return;
                entries.clear();
                entries.addAll(UnifiedEditorFragment.buildVisibleSyntaxEntries(aliveCtx));
                selectedIndex[0] = UnifiedEditorFragment.indexOfSyntaxScope(entries, host.currentEffectiveScope(aliveCtx));
                adapter.notifyDataSetChanged();
            };
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                host.syntaxImportLauncher.launch(intent);
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed to launch syntax import picker", e);
                if (host.getActivity() != null) {
                    String reason = Exceptions.briefMessage(e);
                    MpFeedback.show(host.requireActivity(),
                            host.getString(R.string.syntax_import_failed, reason), null);
                }
            }
        });
        headerRow.addView(importBtn);

        hostDialog[0] = DialogUtil.showHorizontal(builder.setCustomTitle(headerRow)
                .setAdapter(adapter, null)
                .setNegativeButton(R.string.close, null)
                .setOnDismissListener(d -> host.pendingSyntaxImportRefresh = null));
        UnifiedEditorFragment.applyMessageDialogChrome(hostDialog[0]);
    }
}
