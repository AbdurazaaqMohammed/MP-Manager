package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.feature.files.BottomBarShortcutCatalog;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;
import io.github.abdurazaaqmohammed.feature.files.BottomBarShortcutCatalog.ActionItem;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Searchable, chip-filtered dialog for assigning a long-press shortcut to one of the
 * 5 bottom bar buttons from Right Menu or Left Menu.
 */
public final class BottomBarShortcutPickerDialog {

    private BottomBarShortcutPickerDialog() {}

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    public static void show(Activity activity, BottomBarButtonId button, Runnable onChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_shortcut_picker, null);
        TextInputEditText searchInput = view.findViewById(R.id.shortcutSearchInput);
        ChipGroup chips = view.findViewById(R.id.shortcutCategoryChips);
        View defaultRow = view.findViewById(R.id.shortcutDefaultRow);
        View defaultCheck = view.findViewById(R.id.shortcutDefaultCheck);
        RecyclerView recyclerView = view.findViewById(R.id.shortcutActionList);
        TextView emptyView = view.findViewById(R.id.shortcutEmptyView);

        BottomBarShortcutTarget current = ServiceLocator.get().bottomBarShortcuts().getTarget(button);
        String currentRaw = current.isCustom() ? current.rawValue() : "";
        defaultCheck.setVisibility(current.isCustom() ? View.GONE : View.VISIBLE);

        List<ActionItem> cachedActions = BottomBarShortcutCatalog.peekCachedActions();
        final List<ActionItem> allActions = cachedActions != null ? cachedActions : new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        AlertDialog[] dialogRef = new AlertDialog[1];

        PickerAdapter adapter = new PickerAdapter(activity, rows, currentRaw, item -> {
            ServiceLocator.get().bottomBarShortcuts().setTarget(button, item.category(), item.payload());
            if (onChanged != null) onChanged.run();
            if (dialogRef[0] != null) dialogRef[0].dismiss();
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        int maxListHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.44f);
        ViewGroup.LayoutParams listLp = recyclerView.getLayoutParams();
        if (listLp != null) {
            listLp.height = Math.max((int) (200 * activity.getResources().getDisplayMetrics().density), maxListHeight);
            recyclerView.setLayoutParams(listLp);
        }
        recyclerView.setAdapter(adapter);

        BottomBarShortcutCategory[] activeFilter = {BottomBarShortcutCategory.DEFAULT}; // DEFAULT = All
        String[] activeQuery = {""};
        final boolean[] loadingActions = {true};

        Runnable rebuild = () -> {
            rebuildRows(activity, allActions, activeFilter[0], activeQuery[0], rows);
            adapter.notifyDataSetChanged();
            boolean isEmpty = rows.isEmpty();
            recyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            if (isEmpty) {
                emptyView.setText(loadingActions[0] ? R.string.loading : R.string.shortcut_no_matches);
                emptyView.setVisibility(View.VISIBLE);
            } else {
                emptyView.setVisibility(View.GONE);
            }
        };
        if (!allActions.isEmpty()) {
            loadingActions[0] = false;
        }
        rebuild.run();

        final android.content.Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<ActionItem> fresh = BottomBarShortcutCatalog.collectAllActions(appCtx);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                AlertDialog dlg = dialogRef[0];
                if (dlg != null && !dlg.isShowing()) return;
                loadingActions[0] = false;
                allActions.clear();
                if (fresh != null) allActions.addAll(fresh);
                rebuild.run();
            });
        });

        defaultRow.setOnClickListener(v -> {
            ServiceLocator.get().bottomBarShortcuts().clearTarget(button);
            if (onChanged != null) onChanged.run();
            if (dialogRef[0] != null) dialogRef[0].dismiss();
        });

        chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checked = group.getCheckedChipId();
            if (checked == R.id.chipShortcutRight) activeFilter[0] = BottomBarShortcutCategory.RIGHT_MENU;
            else if (checked == R.id.chipShortcutLeft) activeFilter[0] = BottomBarShortcutCategory.LEFT_MENU;
            else activeFilter[0] = BottomBarShortcutCategory.DEFAULT;
            rebuild.run();
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                activeQuery[0] = s == null ? "" : s.toString();
                rebuild.run();
            }
        });

        String buttonTitle = activity.getString(BottomBarShortcutCatalog.buttonLabelRes(button));
        AlertDialog dialog = builder
                .setTitle(activity.getString(R.string.shortcut_picker_title, buttonTitle))
                .setIcon(BottomBarShortcutCatalog.buttonIconRes(button))
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogRef[0] = dialog;
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private static void rebuildRows(Activity activity,
                                    List<ActionItem> allActions,
                                    BottomBarShortcutCategory selectedFilter,
                                    String query,
                                    List<Row> out) {
        out.clear();
        boolean grouped = selectedFilter == null || selectedFilter == BottomBarShortcutCategory.DEFAULT;
        if (!grouped) {
            for (ActionItem item : allActions) {
                if (ServiceLocator.get().bottomBarShortcuts().matchesFilter(item.category(), selectedFilter,
                        item.title(), item.subtitle(), query)) {
                    out.add(Row.action(item));
                }
            }
            return;
        }

        Map<BottomBarShortcutCategory, List<ActionItem>> buckets = new EnumMap<>(BottomBarShortcutCategory.class);
        BottomBarShortcutCategory[] order = {BottomBarShortcutCategory.RIGHT_MENU, BottomBarShortcutCategory.LEFT_MENU};
        for (BottomBarShortcutCategory c : order) buckets.put(c, new ArrayList<>());
        for (ActionItem item : allActions) {
            if (ServiceLocator.get().bottomBarShortcuts().matchesFilter(item.category(), null,
                    item.title(), item.subtitle(), query)) {
                List<ActionItem> list = buckets.get(item.category());
                if (list != null) list.add(item);
            }
        }
        for (BottomBarShortcutCategory c : order) {
            List<ActionItem> groupItems = buckets.get(c);
            if (groupItems == null || groupItems.isEmpty()) continue;
            out.add(Row.header(BottomBarShortcutCatalog.categoryLabel(activity, c) + " (" + groupItems.size() + ")"));
            for (ActionItem item : groupItems) {
                out.add(Row.action(item));
            }
        }
    }

    private record Row(String headerTitle, ActionItem item) {
        static Row header(String title) { return new Row(title, null); }
        static Row action(ActionItem item) { return new Row(null, item); }
        boolean isHeader() { return headerTitle != null; }
    }

    private interface OnPickListener {
        void onActionSelected(ActionItem item);
    }

    private static final class PickerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_HEADER = 0;
        private static final int TYPE_ITEM = 1;

        private final Activity activity;
        private final List<Row> rows;
        private final String selectedEncoded;
        private final OnPickListener listener;

        PickerAdapter(Activity activity, List<Row> rows, String selectedEncoded, OnPickListener listener) {
            this.activity = activity;
            this.rows = rows;
            this.selectedEncoded = selectedEncoded;
            this.listener = listener;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).isHeader() ? TYPE_HEADER : TYPE_ITEM;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_HEADER) {
                float d = activity.getResources().getDisplayMetrics().density;
                TextView tv = new TextView(activity);
                tv.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                tv.setPadding((int) (8 * d), (int) (12 * d), (int) (8 * d), (int) (4 * d));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                tv.setTypeface(null, Typeface.BOLD);
                TypedValue color = new TypedValue();
                activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimary, color, true);
                tv.setTextColor(color.data);
                return new HeaderHolder(tv);
            }
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shortcut_picker_row, parent, false);
            return new ItemHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            if (holder instanceof HeaderHolder hh) {
                ((TextView) hh.itemView).setText(row.headerTitle());
                return;
            }
            ItemHolder ih = (ItemHolder) holder;
            ActionItem item = row.item();
            ih.title.setText(item.title());
            ih.subtitle.setText(item.subtitle());
            ih.icon.setImageResource(item.iconRes());
            boolean isSelected = selectedEncoded != null && !selectedEncoded.isEmpty()
                    && selectedEncoded.equals(item.encodedValue());
            ih.title.setTypeface(null, isSelected ? Typeface.BOLD : Typeface.NORMAL);
            ih.selectedIcon.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            ih.itemView.setOnClickListener(v -> listener.onActionSelected(item));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        static final class HeaderHolder extends RecyclerView.ViewHolder {
            HeaderHolder(@NonNull View itemView) { super(itemView); }
        }

        static final class ItemHolder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView title;
            final TextView subtitle;
            final ImageView selectedIcon;

            ItemHolder(@NonNull View itemView) {
                super(itemView);
                icon = itemView.findViewById(R.id.shortcutActionIcon);
                title = itemView.findViewById(R.id.shortcutActionTitle);
                subtitle = itemView.findViewById(R.id.shortcutActionSubtitle);
                selectedIcon = itemView.findViewById(R.id.shortcutActionSelectedIcon);
            }
        }
    }
}
