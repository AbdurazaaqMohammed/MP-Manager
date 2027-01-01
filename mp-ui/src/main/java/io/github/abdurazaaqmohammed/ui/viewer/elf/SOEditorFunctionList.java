package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;

import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.view.ContextThemeWrapper;
import android.widget.PopupWindow;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Function list rebuild, sort, filter and submission for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 3 (part 1).
 */
final class SOEditorFunctionList {

    void rebuildFunctionList(SOEditorActivity activity) {
        List<SOEditorActivity.FunctionEntry> source = new ArrayList<>(activity.allFunctions);
        applyFilterTo(activity, source);
        applySort(activity, source);
        activity.filteredFunctions = source;
        String query = (activity.currentTab == SOEditorActivity.TAB_FUNCTIONS && activity.searchInput != null)
                ? activity.searchInput.getText().toString() : "";
        if (query == null || query.trim().isEmpty()) {
            submitFunctionList(activity, activity.filteredFunctions);
        } else {
            submitFunctionList(activity, findMatchingFunctions(activity, activity.filteredFunctions, query));
        }
        updateSortLabel(activity);
        updateFilterLabel(activity);
    }

    void applyFilterTo(SOEditorActivity activity, List<SOEditorActivity.FunctionEntry> list) {
        if (activity.isDartMode) {
            switch (activity.dartFilterMode) {
                case SOEditorActivity.DFILTER_ALL:
                    break;
                case SOEditorActivity.DFILTER_NAMED:
                    list.removeIf(f -> f.isAnonymous);
                    break;
                case SOEditorActivity.DFILTER_UNNAMED:
                    list.removeIf(f -> !f.isAnonymous);
                    break;
                case SOEditorActivity.DFILTER_ANONYMOUS:
                    list.removeIf(f -> !f.isAnonymousClosure);
                    break;
                default:
                    break;
            }
        } else {
            switch (activity.filterMode) {
                case SOEditorActivity.FILTER_ALL:
                    break;
                case SOEditorActivity.FILTER_WITHOUT_PLT:
                    list.removeIf(f -> f.isPltStub);
                    break;
                case SOEditorActivity.FILTER_WITH_SYMBOLS:
                    list.removeIf(f -> !f.hasSymbol || f.isPltStub);
                    break;
                case SOEditorActivity.FILTER_WITHOUT_SYMBOLS:
                    list.removeIf(f -> f.hasSymbol || f.isPltStub);
                    break;
                case SOEditorActivity.FILTER_PLT_STUBS:
                    list.removeIf(f -> !f.isPltStub);
                    break;
                default:
                    break;
            }
        }
    }

    void applySort(SOEditorActivity activity, List<SOEditorActivity.FunctionEntry> list) {
        Comparator<SOEditorActivity.FunctionEntry> c;
        switch (activity.sortMode) {
            case SOEditorActivity.SORT_NAME:
                c = Comparator.comparing(f -> f.name.toLowerCase(Locale.ROOT));
                break;
            case SOEditorActivity.SORT_SIZE:
                c = Comparator.comparingLong(f -> f.size);
                break;
            case SOEditorActivity.SORT_ADDRESS:
            default:
                c = Comparator.comparingLong(f -> f.va);
                break;
        }
        if (activity.sortReverse) {
            c = c.reversed();
        }
        Collections.sort(list, c);
    }

    void applySearchFilter(SOEditorActivity activity, String query) {
        if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) {
            activity.applyStructureSearch(query);
            return;
        }
        if (activity.currentTab != SOEditorActivity.TAB_FUNCTIONS) return;
        if (query == null || query.trim().isEmpty()) {
            submitFunctionList(activity, activity.filteredFunctions);
            return;
        }
        submitFunctionList(activity, findMatchingFunctions(activity, activity.filteredFunctions, query));
    }

    List<SOEditorActivity.FunctionEntry> findMatchingFunctions(SOEditorActivity activity, List<SOEditorActivity.FunctionEntry> source, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        String hexQ = q.startsWith("0x") ? q.substring(2) : q;
        List<SOEditorActivity.FunctionEntry> out = new ArrayList<>();
        for (SOEditorActivity.FunctionEntry f : source) {
            if (f.name != null && f.name.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(f);
            } else if (f.rawName != null && f.rawName.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(f);
            } else if (!hexQ.isEmpty()
                    && Long.toHexString(f.va).toLowerCase(Locale.ROOT).contains(hexQ)) {
                out.add(f);
            }
        }
        return out;
    }

    void submitFunctionList(SOEditorActivity activity, List<SOEditorActivity.FunctionEntry> list) {
        if (activity.functionAdapter == null || activity.emptyView == null) return;
        activity.functionAdapter.submit(list);
        boolean isEmpty = list == null || list.isEmpty();
        if (isEmpty) {
            if (activity.allFunctions.isEmpty() && activity.loading) {
                activity.emptyView.setText(R.string.so_editor_functions_loading);
            } else if (activity.allFunctions.isEmpty()) {
                activity.emptyView.setText(R.string.so_editor_no_functions);
            } else {
                activity.emptyView.setText(R.string.so_editor_no_matches);
            }
            activity.emptyView.setVisibility(View.VISIBLE);
        } else {
            activity.emptyView.setVisibility(View.GONE);
            if (activity.functionRecycler != null) activity.functionRecycler.scrollToPosition(0);
        }
    }

    static final class FunctionAdapter extends RecyclerView.Adapter<FunctionAdapter.ViewHolder> {
        private List<SOEditorActivity.FunctionEntry> items = new ArrayList<>();
        private final SOEditorActivity activity;

        FunctionAdapter(SOEditorActivity activity) {
            this.activity = activity;
        }

        void submit(List<SOEditorActivity.FunctionEntry> list) {
            items = list == null ? new ArrayList<>() : new ArrayList<>(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
            int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(activity.dp(56));
            row.setPadding(activity.dp(16), activity.dp(8), activity.dp(16), activity.dp(8));
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
            row.setClickable(true);
            row.setFocusable(true);

            ImageView icon = new ImageView(activity);
            icon.setImageResource(R.drawable.code_24px);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            DrawableCompat.setTint(icon.getDrawable(), onSurfaceVariant);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24));
            iconLp.setMarginEnd(activity.dp(12));
            row.addView(icon, iconLp);

            LinearLayout textColumn = new LinearLayout(activity);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            textColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameView = new TextView(activity);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            AppFont.bold(nameView);
            nameView.setTextColor(onSurface);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.START);
            AppFont.applyTo(nameView);

            TextView subView = new TextView(activity);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            subView.setTextColor(onSurfaceVariant);
            subView.setMaxLines(2);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            subView.setPadding(0, activity.dp(2), 0, 0);
            AppFont.applyTo(subView);

            textColumn.addView(nameView);
            textColumn.addView(subView);
            row.addView(textColumn);

            return new ViewHolder(row, icon, nameView, subView);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            if (position < 0 || position >= items.size()) return;
            SOEditorActivity.FunctionEntry fe = items.get(position);
            String alias = activity.getFunctionMeta("alias", fe.va);
            String displayName = (alias != null && !alias.isEmpty()) ? alias : fe.name;
            boolean bookmarked = "1".equals(activity.getFunctionMeta("bm", fe.va));
            holder.nameView.setText(bookmarked ? ("★ " + displayName) : displayName);
            String base;
            if (activity.isDart) {
                base = String.format(Locale.US, "VA %s · %d B",
                        activity.formatHex(fe.va), fe.size);
                if (fe.library != null && !fe.library.isEmpty()) {
                    base += " · " + fe.library;
                }
            } else {
                base = String.format(Locale.US, "VA %s · %d B",
                        activity.formatHex(fe.va), fe.size);
            }
            holder.subView.setText(base);
            holder.icon.setImageResource(activity.isDart
                    ? R.drawable.ic_so_flutter
                    : R.drawable.code_24px);
            DrawableCompat.setTint(holder.icon.getDrawable(),
                    MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT));
            holder.itemView.setContentDescription(fe.name + ", " + base);
            holder.itemView.setOnClickListener(v -> activity.openDisassemblyAt(fe));
            holder.itemView.setOnLongClickListener(v -> {
                activity.showFunctionContextMenu(fe);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView nameView;
            final TextView subView;

            ViewHolder(View itemView, ImageView icon, TextView nameView, TextView subView) {
                super(itemView);
                this.icon = icon;
                this.nameView = nameView;
                this.subView = subView;
            }
        }
    }

    // ---- Sort / Filter popup panels ----

    static final class PanelRow {
        final String label;
        final int count;
        final boolean dividerAfter;
        final Runnable action;
        boolean selected;

        PanelRow(String label, int count, boolean dividerAfter, boolean selected, Runnable action) {
            this.label = label;
            this.count = count;
            this.dividerAfter = dividerAfter;
            this.selected = selected;
            this.action = action;
        }
    }

    void showSortMenu(SOEditorActivity activity) {
        Context overlay = new ContextThemeWrapper(activity, R.style.AppTheme_PopupOverlay);
        int onSurface = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int colorPrimary = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int outline = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000);

        LinearLayout panel = new LinearLayout(overlay);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorSurface, Color.WHITE));
        final PopupWindow[] popupRef = new PopupWindow[1];

        List<PanelRow> rows = new ArrayList<>();
        rows.add(new PanelRow(activity.getString(R.string.so_editor_sort_address), -1,
                false, activity.sortMode == SOEditorActivity.SORT_ADDRESS, () -> activity.sortMode = SOEditorActivity.SORT_ADDRESS));
        rows.add(new PanelRow(activity.getString(R.string.so_editor_sort_name), -1,
                false, activity.sortMode == SOEditorActivity.SORT_NAME, () -> activity.sortMode = SOEditorActivity.SORT_NAME));
        rows.add(new PanelRow(activity.getString(R.string.so_editor_sort_size), -1,
                true, activity.sortMode == SOEditorActivity.SORT_SIZE, () -> activity.sortMode = SOEditorActivity.SORT_SIZE));
        for (PanelRow row : rows) {
            panel.addView(makeRadioPanelRow(activity, overlay, row, onSurface, onSurfaceVariant,
                    colorPrimary, outline, popupRef, true));
        }
        appendCheckPanelRow(activity, panel, overlay,
                activity.getString(R.string.so_editor_sort_reverse), activity.sortReverse,
                onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, () -> {
                    activity.sortReverse = !activity.sortReverse;
                    rebuildFunctionList(activity);
                });
        if (hasDemangledFunctionNames(activity)) {
            appendCheckPanelRow(activity, panel, overlay,
                    activity.getString(R.string.so_editor_sort_readable_names),
                    activity.soEditorReadableNamesPref(),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, () -> {
                        boolean next = !activity.soEditorReadableNamesPref();
                        activity.setSoEditorReadableNamesPref(next);
                        applyFunctionNames(activity);
                        rebuildFunctionList(activity);
                    });
        }
        showAnchoredPanel(activity, popupRef, panel, overlay, activity.sortLabel, Gravity.START, activity.dp(196));
    }

    void showFilterMenu(SOEditorActivity activity) {
        Context overlay = new ContextThemeWrapper(activity, R.style.AppTheme_PopupOverlay);
        int onSurface = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
        int colorPrimary = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorPrimary, Color.BLUE);
        int outline = com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000);

        LinearLayout panel = new LinearLayout(overlay);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(com.google.android.material.color.MaterialColors.getColor(overlay,
                com.google.android.material.R.attr.colorSurface, Color.WHITE));
        final PopupWindow[] popupRef = new PopupWindow[1];

        int all = activity.allFunctions.size();
        int withoutPlt = 0, withSymbols = 0, withoutSymbols = 0, pltStubs = 0;
        int named = 0, unnamed = 0, closures = 0;
        for (SOEditorActivity.FunctionEntry f : activity.allFunctions) {
            if (f.isPltStub) pltStubs++;
            else {
                withoutPlt++;
                if (f.hasSymbol) withSymbols++;
                else withoutSymbols++;
            }
            if (f.isAnonymous) unnamed++;
            else named++;
            if (f.isAnonymousClosure) closures++;
        }
        if (activity.isDartMode) {
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_dfilter_all), all, false,
                    activity.dartFilterMode == SOEditorActivity.DFILTER_ALL, () -> activity.dartFilterMode = SOEditorActivity.DFILTER_ALL),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_dfilter_named), named, false,
                    activity.dartFilterMode == SOEditorActivity.DFILTER_NAMED, () -> activity.dartFilterMode = SOEditorActivity.DFILTER_NAMED),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_dfilter_unnamed), unnamed, false,
                    activity.dartFilterMode == SOEditorActivity.DFILTER_UNNAMED, () -> activity.dartFilterMode = SOEditorActivity.DFILTER_UNNAMED),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_dfilter_anonymous), closures, false,
                    activity.dartFilterMode == SOEditorActivity.DFILTER_ANONYMOUS, () -> activity.dartFilterMode = SOEditorActivity.DFILTER_ANONYMOUS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
        } else {
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_filter_all), all, false,
                    activity.filterMode == SOEditorActivity.FILTER_ALL, () -> activity.filterMode = SOEditorActivity.FILTER_ALL),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_filter_without_plt), withoutPlt, true,
                    activity.filterMode == SOEditorActivity.FILTER_WITHOUT_PLT, () -> activity.filterMode = SOEditorActivity.FILTER_WITHOUT_PLT),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_filter_with_symbols), withSymbols, false,
                    activity.filterMode == SOEditorActivity.FILTER_WITH_SYMBOLS, () -> activity.filterMode = SOEditorActivity.FILTER_WITH_SYMBOLS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_filter_without_symbols), withoutSymbols, false,
                    activity.filterMode == SOEditorActivity.FILTER_WITHOUT_SYMBOLS, () -> activity.filterMode = SOEditorActivity.FILTER_WITHOUT_SYMBOLS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
            panel.addView(makeRadioPanelRow(activity, overlay, new PanelRow(
                    activity.getString(R.string.so_editor_filter_plt_stubs), pltStubs, false,
                    activity.filterMode == SOEditorActivity.FILTER_PLT_STUBS, () -> activity.filterMode = SOEditorActivity.FILTER_PLT_STUBS),
                    onSurface, onSurfaceVariant, colorPrimary, outline, popupRef, true));
        }
        showAnchoredPanel(activity, popupRef, panel, overlay, activity.filterLabel, Gravity.END, activity.dp(280));
    }

    View makeRadioPanelRow(SOEditorActivity activity, Context overlay, PanelRow row, int onSurface,
                                   int onSurfaceVariant, int colorPrimary, int outline,
                                   PopupWindow[] popupRef, boolean closeOnPick) {
        LinearLayout item = new LinearLayout(overlay);
        item.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(overlay);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(activity.dp(48));
        line.setPadding(activity.dp(16), activity.dp(8), activity.dp(12), activity.dp(8));

        TextView label = new TextView(overlay);
        label.setText(row.label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setTextColor(onSurface);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(label);
        line.addView(label);

        if (row.count >= 0) {
            TextView count = new TextView(overlay);
            count.setText(String.valueOf(row.count));
            count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            count.setTextColor(onSurfaceVariant);
            count.setPadding(0, 0, activity.dp(12), 0);
            AppFont.applyTo(count);
            line.addView(count);
        }

        RadioButton radio = new RadioButton(overlay);
        radio.setClickable(false);
        radio.setFocusable(false);
        radio.setChecked(row.selected);
        radio.setButtonTintList(new ColorStateList(
                new int[][]{ {android.R.attr.state_checked}, {} },
                new int[]{colorPrimary, onSurfaceVariant}));
        line.addView(radio);

        line.setBackground(ContextCompat.getDrawable(overlay, R.drawable.bg_ripple));
        line.setClickable(true);
        line.setFocusable(true);
        line.setOnClickListener(v -> {
            row.action.run();
            rebuildFunctionList(activity);
            if (closeOnPick && popupRef[0] != null) popupRef[0].dismiss();
        });
        item.addView(line);
        if (row.dividerAfter) {
            View div = new View(overlay);
            div.setBackgroundColor(outline);
            item.addView(div, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        return item;
    }

    void appendCheckPanelRow(SOEditorActivity activity, LinearLayout panel, Context overlay, String labelText,
                                     boolean checked, int onSurface, int onSurfaceVariant,
                                     int colorPrimary, int outline, PopupWindow[] popupRef,
                                     Runnable onToggle) {
        LinearLayout line = new LinearLayout(overlay);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(activity.dp(48));
        line.setPadding(activity.dp(16), activity.dp(8), activity.dp(12), activity.dp(8));
        line.setBackground(ContextCompat.getDrawable(overlay, R.drawable.bg_ripple));
        line.setClickable(true);
        line.setFocusable(true);

        TextView label = new TextView(overlay);
        label.setText(labelText);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setTextColor(onSurface);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(label);
        line.addView(label);

        CheckBox check = new CheckBox(overlay);
        check.setClickable(false);
        check.setFocusable(false);
        check.setChecked(checked);
        check.setButtonTintList(new ColorStateList(
                new int[][]{ {android.R.attr.state_checked}, {} },
                new int[]{colorPrimary, onSurfaceVariant}));
        line.addView(check);
        line.setOnClickListener(v -> {
            onToggle.run();
            check.setChecked(!check.isChecked());
        });
        panel.addView(line);
    }

    void showAnchoredPanel(SOEditorActivity activity, PopupWindow[] popupRef, View content, Context overlay,
                                   View anchor, int gravity, int maxWidthPx) {
        if (anchor == null) return;
        PopupWindow popup = new PopupWindow(content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(com.google.android.material.color.MaterialColors
                .getColor(overlay, com.google.android.material.R.attr.colorSurface, Color.WHITE)));
        popup.setOutsideTouchable(true);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(activity.dp(8));
        }
        popupRef[0] = popup;
        int maxWidth = Math.min(maxWidthPx,
                activity.getResources().getDisplayMetrics().widthPixels - activity.dp(16));
        content.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = Math.min(content.getMeasuredWidth(), maxWidth);
        if (w <= 0) w = maxWidth;
        popup.setWidth(w);
        try {
            popup.showAsDropDown(anchor, 0, activity.dp(4), gravity);
        } catch (Exception e) {
            popup.showAsDropDown(anchor);
        }
    }

    void applyFunctionNames(SOEditorActivity activity) {
        boolean readable = activity.soEditorReadableNamesPref();
        for (SOEditorActivity.FunctionEntry f : activity.allFunctions) {
            boolean hasDemangled = f.demangledName != null && !f.demangledName.isEmpty()
                    && !f.demangledName.equals(f.rawName);
            f.name = (readable && hasDemangled) ? f.demangledName : f.rawName;
        }
    }

    boolean hasDemangledFunctionNames(SOEditorActivity activity) {
        for (SOEditorActivity.FunctionEntry f : activity.allFunctions) {
            if (f.demangledName != null && !f.demangledName.isEmpty()
                    && !f.demangledName.equals(f.rawName)) return true;
        }
        return false;
    }

    void updateSortLabel(SOEditorActivity activity) {
        String label;
        switch (activity.sortMode) {
            case SOEditorActivity.SORT_NAME: label = activity.getString(R.string.so_editor_sort_name); break;
            case SOEditorActivity.SORT_SIZE: label = activity.getString(R.string.so_editor_sort_size); break;
            case SOEditorActivity.SORT_ADDRESS:
            default: label = activity.getString(R.string.so_editor_sort_address); break;
        }
        if (activity.sortLabel != null) activity.sortLabel.setText(label);
    }

    void updateFilterLabel(SOEditorActivity activity) {
        String label;
        if (activity.isDartMode) {
            switch (activity.dartFilterMode) {
                case SOEditorActivity.DFILTER_NAMED: label = activity.getString(R.string.so_editor_dfilter_named); break;
                case SOEditorActivity.DFILTER_UNNAMED: label = activity.getString(R.string.so_editor_dfilter_unnamed); break;
                case SOEditorActivity.DFILTER_ANONYMOUS: label = activity.getString(R.string.so_editor_dfilter_anonymous); break;
                case SOEditorActivity.DFILTER_ALL:
                default: label = activity.getString(R.string.so_editor_dfilter_all); break;
            }
        } else {
            switch (activity.filterMode) {
                case SOEditorActivity.FILTER_ALL: label = activity.getString(R.string.so_editor_filter_all); break;
                case SOEditorActivity.FILTER_WITH_SYMBOLS: label = activity.getString(R.string.so_editor_filter_with_symbols); break;
                case SOEditorActivity.FILTER_WITHOUT_SYMBOLS: label = activity.getString(R.string.so_editor_filter_without_symbols); break;
                case SOEditorActivity.FILTER_PLT_STUBS: label = activity.getString(R.string.so_editor_filter_plt_stubs); break;
                case SOEditorActivity.FILTER_WITHOUT_PLT:
                default: label = activity.getString(R.string.so_editor_filter_without_plt); break;
            }
        }
        if (activity.filterLabel != null) activity.filterLabel.setText(label);
    }

}
