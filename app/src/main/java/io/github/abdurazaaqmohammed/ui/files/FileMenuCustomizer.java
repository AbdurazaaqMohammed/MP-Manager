package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;

import android.app.Activity;
import android.app.Dialog;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;

public final class FileMenuCustomizer {

    private FileMenuCustomizer() {
    }

    public static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    public static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    /** Single-column reorder list shared by the menu customizers. */
    public static RecyclerView newSingleColumnList(Activity context) {
        RecyclerView list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        int pad = (int) (4 * context.getResources().getDisplayMetrics().density + 0.5f);
        list.setPadding(0, pad, 0, pad);
        list.setClipToPadding(false);
        return list;
    }

    /** Vertical swap drag helper for list-based menu reordering. */
    public static <T> ItemTouchHelper createVerticalSwapDragHelper(final List<T> items,
                                                                   final RecyclerView.Adapter<?> adapter) {
        return new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView,
                                        @NonNull RecyclerView.ViewHolder viewHolder) {
                return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition();
                int b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0) return false;
                Collections.swap(items, a, b);
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {}

            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }
        });
    }

    /** 95% x 80% window sizing shared by the menu customizer dialogs. */
    public static void applyDialogWindowSize(Activity context, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            window.setLayout((int) (dm.widthPixels * 0.95f), (int) (dm.heightPixels * 0.8f));
        }
    }

    public static void show(Activity context) {
        show(context, null);
    }

    public static void show(Activity context, Runnable onDismiss) {
        DialogUtil dialogUtil = new DialogUtil(context);
        List<String> order = new ArrayList<>(FileMenuOrder.load(context));
        List<FileMenuOrder.MenuItem> items = new ArrayList<>();
        for (String id : order) {
            items.add(new FileMenuOrder.MenuItem(id, FileMenuOrder.labelFor(context, id, "->")));
        }
        Set<String> hidden = new HashSet<>(FileMenuOrder.getHiddenIds(context));

        RecyclerView list = newSingleColumnList(context);
        // Mirror the real menu: 2-column grid when the "2 column file menu"
        // switch is on, so reordering matches what the user actually sees.
        boolean grid = FileMenuOrder.isTwoColumn(context);
        if (grid) {
            int pad = (int) (4 * context.getResources().getDisplayMetrics().density + 0.5f);
            list.setLayoutManager(new GridLayoutManager(context, 2));
            int edge = (int) (6 * context.getResources().getDisplayMetrics().density + 0.5f);
            list.setPadding(edge, pad, edge, pad);
        }

        OrderAdapter adapter = new OrderAdapter(context, items, hidden, grid);
        list.setAdapter(adapter);

        ItemTouchHelper helper = new ItemTouchHelper(new ItemTouchHelper.Callback() {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView,
                                        @NonNull RecyclerView.ViewHolder viewHolder) {
                int dirs = adapter.grid ? (ItemTouchHelper.UP | ItemTouchHelper.DOWN
                        | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT)
                        : (ItemTouchHelper.UP | ItemTouchHelper.DOWN);
                return makeMovementFlags(dirs, 0);
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition();
                int b = to.getBindingAdapterPosition();
                if (a == b || a < 0 || b < 0 || a >= items.size() || b >= items.size()) return false;
                // remove+add (not swap): notifyItemMoved shifts intervening
                // items, so for multi-position jumps (diagonal/fast grid
                // drags) swap would scramble the saved order vs. what the
                // user sees. Identical to swap for adjacent moves. The
                // persisted comma-joined order format is unchanged.
                items.add(b, items.remove(a));
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public int interpolateOutOfBoundsScroll(@NonNull RecyclerView recyclerView, int viewSize, int viewSizeOutOfBounds, int totalSize, long msSinceStartScroll) {
                return io.github.abdurazaaqmohammed.ui.common.util.ProgressiveEdgeScroller.interpolateOutOfBoundsScroll(viewSize, viewSizeOutOfBounds, totalSize, msSinceStartScroll);
            }
        });
        helper.attachToRecyclerView(list);
        adapter.setTouchHelper(helper);

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.customize_file_menu))
                .setMessage(context.getString(R.string.customize_file_menu_hint))
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.reset, (d, w) -> {
                    FileMenuOrder.save(context, new ArrayList<>(Arrays.asList(FileMenuOrder.DEFAULT_ORDER)));
                    Set<String> defaults = FileMenuOrder.defaultHiddenIds();
                    FileMenuOrder.setHiddenIds(context, defaults);
                    hidden.clear();
                    hidden.addAll(defaults);
                    items.clear();
                    for (String id : FileMenuOrder.load(context)) {
                        items.add(new FileMenuOrder.MenuItem(id, FileMenuOrder.labelFor(context, id, "->")));
                    }
                    adapter.notifyDataSetChanged();
                    feedback(context, R.string.menu_order_reset);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            adapter.setMarqueeActive(false);
            List<String> ids = new ArrayList<>();
            for (FileMenuOrder.MenuItem item : items) ids.add(item.id());
            FileMenuOrder.save(context, ids);
            FileMenuOrder.setHiddenIds(context, hidden);
            if (onDismiss != null) onDismiss.run();
        });
        dialog.show();
        dialogUtil.styleAlertDialog(dialog);
        applyDialogWindowSize(context, dialog);
        MenuEditTipDialog.show(context, MenuEditTipDialog.SURFACE_FILE_MENU);
    }

    private static class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.Holder> {
        private final Activity context;
        private final List<FileMenuOrder.MenuItem> items;
        private final Set<String> hidden;
        /** Mirrors the real menu's 2-column grid (tile layout + all-direction drag). */
        final boolean grid;
        private ItemTouchHelper touchHelper;
        private boolean marqueeActive = true;
        private final Set<Holder> attachedHolders = new HashSet<>();

        OrderAdapter(Activity context, List<FileMenuOrder.MenuItem> items, Set<String> hidden, boolean grid) {
            this.context = context;
            this.items = items;
            this.hidden = hidden;
            this.grid = grid;
        }

        void setTouchHelper(ItemTouchHelper touchHelper) {
            this.touchHelper = touchHelper;
        }

        void setMarqueeActive(boolean active) {
            if (marqueeActive == active) return;
            marqueeActive = active;
            for (Holder h : attachedHolders) {
                MarqueeTextHelper.setActive(h.text, active);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View row = LayoutInflater.from(context).inflate(grid
                    ? R.layout.item_file_menu_customize_grid
                    : R.layout.item_dropdown_option, parent, false);
            return new Holder(row);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            FileMenuOrder.MenuItem item = items.get(position);
            MarqueeTextHelper.setTextPreservingMarquee(holder.text, item.label(), marqueeActive);
            boolean isHidden = hidden.contains(item.id());

            int iconRes = FileMenuOrder.iconFor(context, item.id(), false, false);
            holder.icon.setImageResource(isHidden ? R.drawable.visibility_off_24px : iconRes);
            holder.icon.setAlpha(isHidden ? 0.45f : 1f);
            holder.text.setAlpha(isHidden ? 0.45f : 1f);
            holder.itemView.setAlpha(isHidden ? 0.6f : 1f);

            holder.hideButton.setVisibility(View.GONE);
            holder.hideButton.setOnClickListener(null);
            holder.dragHandle.setVisibility(View.GONE);
            holder.dragHandle.setOnTouchListener(null);
            holder.itemView.setContentDescription(context.getString(
                    isHidden ? R.string.restore_sidebar_item : R.string.hide) + ": " + item.label());
            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos < 0) return;
                FileMenuOrder.MenuItem cur = items.get(pos);
                if (hidden.contains(cur.id())) hidden.remove(cur.id());
                else hidden.add(cur.id());
                FileMenuOrder.setHiddenIds(context, hidden);
                notifyItemChanged(pos);
            });
        }

        @Override
        public void onViewAttachedToWindow(@NonNull Holder holder) {
            attachedHolders.add(holder);
            MarqueeTextHelper.setActive(holder.text, marqueeActive);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull Holder holder) {
            attachedHolders.remove(holder);
            MarqueeTextHelper.setActive(holder.text, false);
        }

        @Override
        public void onViewRecycled(@NonNull Holder holder) {
            attachedHolders.remove(holder);
            MarqueeTextHelper.setActive(holder.text, false);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView text;
            final ImageButton hideButton;
            final ImageView dragHandle;

            Holder(@NonNull View itemView) {
                super(itemView);
                icon = itemView.findViewById(R.id.optionIcon);
                text = itemView.findViewById(R.id.optionText);
                hideButton = itemView.findViewById(R.id.optionHideButton);
                dragHandle = itemView.findViewById(R.id.optionDragHandle);
                MarqueeTextHelper.configure(text);
            }
        }
    }
}
