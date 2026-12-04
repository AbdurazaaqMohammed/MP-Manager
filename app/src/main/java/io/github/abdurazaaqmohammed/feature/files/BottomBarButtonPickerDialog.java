package io.github.abdurazaaqmohammed.feature.files;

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

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Kind;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.ButtonAction;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Searchable picker for a primary bottom-bar button. Offers the five built-in
 * navigation actions, file long-press actions, Right Menu actions, and Left Menu items.
 */
public final class BottomBarButtonPickerDialog {

    private BottomBarButtonPickerDialog() {}

    /**
     * @param unavailable raw values already used by other slots (never offered)
     * @param onPick      called with the chosen action
     */
    public static void show(Activity activity, Set<String> unavailable, Consumer<Item> onPick) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_shortcut_picker, null);
        TextInputEditText searchInput = view.findViewById(R.id.shortcutSearchInput);
        ChipGroup chips = view.findViewById(R.id.shortcutCategoryChips);
        View defaultRow = view.findViewById(R.id.shortcutDefaultRow);
        RecyclerView recyclerView = view.findViewById(R.id.shortcutActionList);
        TextView emptyView = view.findViewById(R.id.shortcutEmptyView);
        defaultRow.setVisibility(View.GONE);

        Chip navChip = view.findViewById(R.id.chipShortcutNav);
        Chip fileChip = view.findViewById(R.id.chipShortcutFile);
        if (navChip != null) navChip.setVisibility(View.VISIBLE);
        if (fileChip != null) fileChip.setVisibility(View.VISIBLE);

        List<ButtonAction> actions = new ArrayList<>();
        for (ButtonAction action : BottomBarButtonCatalog.quickActions(activity)) {
            if (unavailable != null && unavailable.contains(action.rawValue())) continue;
            actions.add(action);
        }

        List<Row> rows = new ArrayList<>();
        AlertDialog[] dialogRef = new AlertDialog[1];
        PickerAdapter adapter = new PickerAdapter(activity, rows, action -> {
            if (onPick != null) onPick.accept(new Item(action.kind(), action.id()));
            if (dialogRef[0] != null) dialogRef[0].dismiss();
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        int maxListHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.5f);
        ViewGroup.LayoutParams listLp = recyclerView.getLayoutParams();
        if (listLp != null) {
            listLp.height = Math.max((int) (220 * activity.getResources().getDisplayMetrics().density), maxListHeight);
            recyclerView.setLayoutParams(listLp);
        }
        recyclerView.setAdapter(adapter);

        Kind[] activeFilter = {null};
        String[] activeQuery = {""};

        Runnable rebuild = () -> {
            rebuildRows(activity, actions, activeFilter[0], activeQuery[0], rows, unavailable);
            adapter.notifyDataSetChanged();
            boolean empty = rows.isEmpty();
            recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
            emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        };
        rebuild.run();

        final android.content.Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<ButtonAction> freshAll = BottomBarButtonCatalog.allActions(appCtx);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                AlertDialog dlg = dialogRef[0];
                if (dlg != null && !dlg.isShowing()) return;
                actions.clear();
                for (ButtonAction action : freshAll) {
                    if (unavailable != null && unavailable.contains(action.rawValue())) continue;
                    actions.add(action);
                }
                rebuild.run();
            });
        });

        chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checked = group.getCheckedChipId();
            if (checked == R.id.chipShortcutNav) activeFilter[0] = Kind.NAV;
            else if (checked == R.id.chipShortcutFile) activeFilter[0] = Kind.FILE;
            else if (checked == R.id.chipShortcutRight) activeFilter[0] = Kind.RIGHT;
            else if (checked == R.id.chipShortcutLeft) activeFilter[0] = Kind.LEFT;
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

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.bottom_bar_picker_title)
                .setIcon(R.drawable.add_24px)
                .setView(view)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialogRef[0] = dialog;
        dialog.show();
    }

    private static void rebuildRows(Activity activity, List<ButtonAction> actions,
                                    Kind filter, String query, List<Row> out,
                                    Set<String> unavailable) {
        out.clear();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Kind[] order = {Kind.NAV, Kind.FILE, Kind.RIGHT, Kind.LEFT};
        for (Kind kind : order) {
            if (filter != null && filter != kind) continue;
            List<ButtonAction> bucket = new ArrayList<>();
            for (ButtonAction action : actions) {
                if (action.kind() != kind) continue;
                if (unavailable != null && unavailable.contains(action.rawValue())) continue;
                if (!matches(action, q)) continue;
                bucket.add(action);
            }
            if (bucket.isEmpty()) continue;
            if (filter == null) {
                int headerRes = switch (kind) {
                    case NAV -> R.string.bottom_bar_cat_nav;
                    case FILE -> R.string.bottom_bar_cat_file;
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

        PickerAdapter(Activity activity, List<Row> rows, OnPickListener listener) {
            this.activity = activity;
            this.rows = rows;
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
            ih.title.setText(action.title());
            ih.subtitle.setText(action.subtitle());
            ih.icon.setImageResource(action.iconRes());
            ih.selectedIcon.setVisibility(View.GONE);
            ih.title.setTypeface(null, Typeface.NORMAL);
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
