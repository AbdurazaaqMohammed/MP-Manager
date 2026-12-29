package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog;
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
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.BarScope;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.ButtonAction;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Searchable picker for configuring a bottom bar slot (short press & long press)
 * or adding a new button in either {@link BarScope#NORMAL} or {@link BarScope#SELECTION}.
 */
public final class BottomBarButtonPickerDialog {

    private BottomBarButtonPickerDialog() {}

    /** Backwards-compatible add-button helper defaulting to {@link BarScope#NORMAL}. */
    public static void show(Activity activity, Set<String> unavailable, Consumer<BottomBarItem> onPick) {
        showAdd(activity, BarScope.NORMAL, unavailable, onPick);
    }

    /** Opens the picker to add a new button inside {@code scope}. */
    public static void showAdd(Activity activity, BarScope scope,
                               Set<String> unavailable, Consumer<BottomBarItem> onAdded) {
        showInternal(activity, scope, null, unavailable, onAdded, null);
    }

    /**
     * Opens a dual-tab picker ({@code Short press} | {@code Long press}) to customize an
     * existing slot's tap action or its long-press shortcut.
     */
    public static void showEdit(Activity activity, BarScope scope, @NonNull BottomBarItem currentItem,
                                Set<String> unavailableShortPress,
                                Consumer<BottomBarItem> onReplaced, Runnable onLongPressChanged) {
        showInternal(activity, scope, currentItem, unavailableShortPress, onReplaced, onLongPressChanged);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static void showInternal(Activity activity, BarScope scope, @Nullable BottomBarItem currentItem,
                                     Set<String> unavailableShortPress,
                                     Consumer<BottomBarItem> onShortPick, Runnable onLongPressChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final boolean isEdit = currentItem != null;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        View view = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_shortcut_picker, null);
        TabLayout modeTabs = view.findViewById(R.id.shortcutModeTabs);
        TextInputEditText searchInput = view.findViewById(R.id.shortcutSearchInput);
        ChipGroup chips = view.findViewById(R.id.shortcutCategoryChips);
        View defaultRow = view.findViewById(R.id.shortcutDefaultRow);
        View defaultCheck = view.findViewById(R.id.shortcutDefaultCheck);
        RecyclerView recyclerView = view.findViewById(R.id.shortcutActionList);
        TextView emptyView = view.findViewById(R.id.shortcutEmptyView);

        Chip allChip = view.findViewById(R.id.chipShortcutAll);
        Chip navChip = view.findViewById(R.id.chipShortcutNav);
        Chip fileChip = view.findViewById(R.id.chipShortcutFile);
        Chip selectionChip = view.findViewById(R.id.chipShortcutSelection);
        Chip rightChip = view.findViewById(R.id.chipShortcutRight);
        Chip leftChip = view.findViewById(R.id.chipShortcutLeft);

        final List<ButtonAction> shortActions = new ArrayList<>();
        for (ButtonAction action : BottomBarButtonCatalog.quickActions(activity, scope)) {
            if (unavailableShortPress != null && unavailableShortPress.contains(action.rawValue())) continue;
            shortActions.add(action);
        }

        final List<ButtonAction> longActions = new ArrayList<>();
        if (isEdit) {
            if (scope == BarScope.NORMAL) {
                populateNormalLongActions(activity, BottomBarShortcutCatalog.peekCachedActions(), longActions);
            } else {
                longActions.addAll(BottomBarButtonCatalog.quickActions(activity, BarScope.SELECTION));
            }
        }

        String shortSelectedRaw = isEdit ? currentItem.rawValue() : "";
        String longSelectedRaw = resolveCurrentLongPressRaw(activity, scope, currentItem);

        final boolean[] editingLongPress = {false};
        final BottomBarKind[] activeFilter = {null};
        final String[] activeQuery = {""};
        final boolean[] loadingActions = {scope == BarScope.NORMAL && BottomBarShortcutCatalog.peekCachedActions() == null};
        final List<Row> rows = new ArrayList<>();
        AlertDialog[] dialogRef = new AlertDialog[1];

        PickerAdapter adapter = new PickerAdapter(activity, rows, action -> {
            if (editingLongPress[0]) {
                applyLongPressSelection(activity, scope, currentItem, action);
                if (onLongPressChanged != null) onLongPressChanged.run();
            } else {
                if (onShortPick != null) onShortPick.accept(new BottomBarItem(action.kind(), action.id()));
            }
            if (dialogRef[0] != null) dialogRef[0].dismiss();
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        int maxListHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.45f);
        ViewGroup.LayoutParams listLp = recyclerView.getLayoutParams();
        if (listLp != null) {
            listLp.height = Math.max((int) (210 * activity.getResources().getDisplayMetrics().density), maxListHeight);
            recyclerView.setLayoutParams(listLp);
        }
        recyclerView.setAdapter(adapter);

        Runnable syncChipVisibility = () -> {
            if (scope == BarScope.NORMAL) {
                setVisible(navChip, !editingLongPress[0]);
                setVisible(fileChip, false);
                setVisible(selectionChip, false);
                setVisible(rightChip, true);
                setVisible(leftChip, true);
            } else {
                setVisible(navChip, false);
                setVisible(fileChip, true);
                setVisible(selectionChip, true);
                setVisible(rightChip, false);
                setVisible(leftChip, false);
            }
            if (defaultRow != null) {
                defaultRow.setVisibility(editingLongPress[0] ? View.VISIBLE : View.GONE);
            }
            if (defaultCheck != null) {
                defaultCheck.setVisibility(editingLongPress[0] && longSelectedRaw.isEmpty()
                        ? View.VISIBLE : View.GONE);
            }
        };

        Runnable rebuild = () -> {
            syncChipVisibility.run();
            List<ButtonAction> source = editingLongPress[0] ? longActions : shortActions;
            Set<String> blocked = editingLongPress[0] ? null : unavailableShortPress;
            String selected = editingLongPress[0] ? longSelectedRaw : shortSelectedRaw;
            rebuildRows(activity, scope, editingLongPress[0], source, activeFilter[0],
                    activeQuery[0], rows, blocked);
            adapter.setSelectedRaw(selected);
            adapter.notifyDataSetChanged();
            boolean empty = rows.isEmpty();
            recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (empty) {
                emptyView.setText(loadingActions[0] ? R.string.loading : R.string.shortcut_no_matches);
                emptyView.setVisibility(View.VISIBLE);
            } else {
                emptyView.setVisibility(View.GONE);
            }
        };

        if (isEdit && modeTabs != null) {
            modeTabs.setVisibility(View.VISIBLE);
            modeTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                @Override
                public void onTabSelected(TabLayout.Tab tab) {
                    editingLongPress[0] = tab.getPosition() == 1;
                    activeFilter[0] = null;
                    if (allChip != null && !allChip.isChecked()) {
                        allChip.setChecked(true);
                    }
                    rebuild.run();
                }

                @Override public void onTabUnselected(TabLayout.Tab tab) {}
                @Override public void onTabReselected(TabLayout.Tab tab) {}
            });
        } else if (modeTabs != null) {
            modeTabs.setVisibility(View.GONE);
        }

        if (defaultRow != null) {
            defaultRow.setOnClickListener(v -> {
                clearLongPressSelection(activity, scope, currentItem);
                if (onLongPressChanged != null) onLongPressChanged.run();
                if (dialogRef[0] != null) dialogRef[0].dismiss();
            });
        }

        rebuild.run();

        if (scope == BarScope.NORMAL) {
            final android.content.Context appCtx = activity.getApplicationContext();
            AppExecutors.io().execute(() -> {
                List<ButtonAction> freshShort = BottomBarButtonCatalog.allActions(appCtx, BarScope.NORMAL);
                List<BottomBarShortcutCatalog.ActionItem> freshDrawer =
                        BottomBarShortcutCatalog.getActionsCached(appCtx);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog dlg = dialogRef[0];
                    if (dlg != null && !dlg.isShowing()) return;
                    loadingActions[0] = false;
                    shortActions.clear();
                    for (ButtonAction action : freshShort) {
                        if (unavailableShortPress != null && unavailableShortPress.contains(action.rawValue())) continue;
                        shortActions.add(action);
                    }
                    if (isEdit) {
                        longActions.clear();
                        populateNormalLongActions(appCtx, freshDrawer, longActions);
                    }
                    rebuild.run();
                });
            });
        } else {
            loadingActions[0] = false;
        }

        chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checked = group.getCheckedChipId();
            if (checked == R.id.chipShortcutNav) activeFilter[0] = BottomBarKind.NAV;
            else if (checked == R.id.chipShortcutFile) activeFilter[0] = BottomBarKind.FILE;
            else if (checked == R.id.chipShortcutSelection) activeFilter[0] = BottomBarKind.SEL;
            else if (checked == R.id.chipShortcutRight) activeFilter[0] = BottomBarKind.RIGHT;
            else if (checked == R.id.chipShortcutLeft) activeFilter[0] = BottomBarKind.LEFT;
            else activeFilter[0] = null;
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

        builder
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null);
        if (isEdit) {
            builder.setTitle(activity.getString(R.string.bottom_bar_customize_title,
                            BottomBarButtonCatalog.titleForItem(activity, currentItem)))
                    .setIcon(BottomBarButtonCatalog.iconForItem(activity, currentItem));
        } else {
            builder.setTitle(R.string.bottom_bar_picker_title)
                    .setIcon(R.drawable.add_24px);
        }

        AlertDialog dialog = builder.create();
        dialogRef[0] = dialog;
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private static void setVisible(View v, boolean visible) {
        if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private static String resolveCurrentLongPressRaw(Activity activity, BarScope scope, @Nullable BottomBarItem item) {
        if (item == null) return "";
        if (scope == BarScope.SELECTION) {
            BottomBarItem target = ServiceLocator.get().bottomBarShortcuts().getSelectionTarget(item);
            return target != null ? target.rawValue() : "";
        }
        BottomBarShortcutTarget target = ServiceLocator.get().bottomBarShortcuts().getTarget(item);
        return target.isCustom() ? target.rawValue() : "";
    }

    private static void applyLongPressSelection(Activity activity, BarScope scope, BottomBarItem slotItem, ButtonAction picked) {
        if (slotItem == null || picked == null) return;
        if (scope == BarScope.SELECTION) {
            ServiceLocator.get().bottomBarShortcuts().setSelectionTarget(slotItem, new BottomBarItem(picked.kind(), picked.id()));
            return;
        }
        BottomBarShortcutCategory category = picked.kind() == BottomBarKind.RIGHT ? BottomBarShortcutCategory.RIGHT_MENU : BottomBarShortcutCategory.LEFT_MENU;
        ServiceLocator.get().bottomBarShortcuts().setTarget(slotItem, category, picked.id());
    }

    private static void clearLongPressSelection(Activity activity, BarScope scope, BottomBarItem slotItem) {
        if (slotItem == null) return;
        if (scope == BarScope.SELECTION) {
            ServiceLocator.get().bottomBarShortcuts().clearSelectionTarget(slotItem);
        } else {
            ServiceLocator.get().bottomBarShortcuts().clearTarget(slotItem);
        }
    }

    private static void populateNormalLongActions(android.content.Context context,
                                                List<BottomBarShortcutCatalog.ActionItem> drawerActions,
                                                List<ButtonAction> out) {
        if (drawerActions == null) return;
        for (BottomBarShortcutCatalog.ActionItem item : drawerActions) {
            BottomBarKind kind = item.category() == BottomBarShortcutCategory.RIGHT_MENU ? BottomBarKind.RIGHT : BottomBarKind.LEFT;
            out.add(new ButtonAction(kind, item.payload(), item.encodedValue(),
                    item.title(), item.subtitle(), item.iconRes()));
        }
    }

    private static void rebuildRows(Activity activity, BarScope scope, boolean longPress,
                                    List<ButtonAction> actions, BottomBarKind filter, String query,
                                    List<Row> out, Set<String> unavailable) {
        out.clear();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        BottomBarKind[] order;
        if (scope == BarScope.SELECTION) {
            order = new BottomBarKind[]{BottomBarKind.SEL, BottomBarKind.FILE};
        } else if (longPress) {
            order = new BottomBarKind[]{BottomBarKind.RIGHT, BottomBarKind.LEFT};
        } else {
            order = new BottomBarKind[]{BottomBarKind.NAV, BottomBarKind.RIGHT, BottomBarKind.LEFT};
        }

        Set<String> seen = new HashSet<>();
        for (BottomBarKind kind : order) {
            if (filter != null && filter != kind) continue;
            List<ButtonAction> bucket = new ArrayList<>();
            for (ButtonAction action : actions) {
                if (action.kind() != kind) continue;
                if (unavailable != null && unavailable.contains(action.rawValue())) continue;
                if (!matches(action, q)) continue;
                if (!seen.add(action.rawValue())) continue;
                bucket.add(action);
            }
            if (bucket.isEmpty()) continue;
            if (filter == null) {
                int headerRes = switch (kind) {
                    case NAV -> R.string.bottom_bar_cat_nav;
                    case FILE -> R.string.bottom_bar_cat_file;
                    case SEL -> R.string.bottom_bar_cat_selection;
                    case RIGHT -> R.string.bottom_bar_cat_right;
                    case LEFT -> R.string.bottom_bar_cat_left;
                };
                out.add(Row.header(activity.getString(headerRes) + " (" + bucket.size() + ")"));
            }
            for (ButtonAction action : bucket) out.add(Row.action(action));
        }
    }

    private static boolean matches(ButtonAction action, String query) {
        if (query.isEmpty()) return true;
        String title = action.title() == null ? "" : action.title().toLowerCase(Locale.ROOT);
        String subtitle = action.subtitle() == null ? "" : action.subtitle().toLowerCase(Locale.ROOT);
        return title.contains(query) || subtitle.contains(query);
    }

    private record Row(String headerTitle, ButtonAction action) {
        static Row header(String title) { return new Row(title, null); }
        static Row action(ButtonAction action) { return new Row(null, action); }
        boolean isHeader() { return headerTitle != null; }
    }

    private interface OnPickListener {
        void onActionSelected(ButtonAction action);
    }

    private static final class PickerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_HEADER = 0;
        private static final int TYPE_ITEM = 1;

        private final Activity activity;
        private final List<Row> rows;
        private final OnPickListener listener;
        private String selectedRaw = "";

        PickerAdapter(Activity activity, List<Row> rows, OnPickListener listener) {
            this.activity = activity;
            this.rows = rows;
            this.listener = listener;
        }

        void setSelectedRaw(String selectedRaw) {
            this.selectedRaw = selectedRaw == null ? "" : selectedRaw;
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
                activity.getTheme().resolveAttribute(
                        com.google.android.material.R.attr.colorPrimary, color, true);
                tv.setTextColor(color.data);
                return new HeaderHolder(tv);
            }
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_shortcut_picker_row, parent, false);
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
            ButtonAction action = row.action();
            boolean isSelected = !selectedRaw.isEmpty() && selectedRaw.equals(action.rawValue());
            ih.title.setText(action.title());
            ih.subtitle.setText(action.subtitle());
            ih.icon.setImageResource(action.iconRes());
            ih.selectedIcon.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            ih.title.setTypeface(null, isSelected ? Typeface.BOLD : Typeface.NORMAL);
            ih.itemView.setOnClickListener(v -> listener.onActionSelected(action));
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
