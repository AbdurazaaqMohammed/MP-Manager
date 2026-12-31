package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.RightMenuOrder;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.widget.MenuOptionHolderSupport;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class RightMenuCustomizer {

    private RightMenuCustomizer() {}

    public static void show(Activity context, Runnable onDismiss) {
        DialogUtil dialogUtil = new DialogUtil(context);
        List<String> order = new ArrayList<>(RightMenuOrder.load(context));
        List<RightMenuOrder.MenuItem> items = new ArrayList<>();
        for (String id : order) {
            items.add(new RightMenuOrder.MenuItem(id, RightMenuOrder.labelFor(context, id)));
        }
        Set<String> hidden = new HashSet<>(RightMenuOrder.getHiddenIds(context));

        RecyclerView list = FileMenuCustomizer.newSingleColumnList(context);

        OrderAdapter adapter = new OrderAdapter(context, items, hidden);
        list.setAdapter(adapter);

        ItemTouchHelper helper = FileMenuCustomizer.createVerticalSwapDragHelper(items, adapter);
        helper.attachToRecyclerView(list);
        adapter.setTouchHelper(helper);

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(context.getString(R.string.customize_right_menu))
                .setMessage(context.getString(R.string.customize_right_menu_hint))
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.reset, (d, w) -> {
                    RightMenuOrder.save(context, new ArrayList<>(Arrays.asList(RightMenuOrder.DEFAULT_ORDER)));
                    RightMenuOrder.setHiddenIds(context, new HashSet<>());
                    hidden.clear();
                    items.clear();
                    for (String id : RightMenuOrder.load(context)) {
                        items.add(new RightMenuOrder.MenuItem(id, RightMenuOrder.labelFor(context, id)));
                    }
                    adapter.notifyDataSetChanged();
                    FileMenuCustomizer.feedback(context, R.string.menu_order_reset);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            adapter.setMarqueeActive(false);
            List<String> ids = new ArrayList<>();
            for (RightMenuOrder.MenuItem item : items) ids.add(item.id());
            RightMenuOrder.save(context, ids);
            RightMenuOrder.setHiddenIds(context, hidden);
            if (onDismiss != null) onDismiss.run();
        });
        dialog.show();
        dialogUtil.styleAlertDialog(dialog);
        FileMenuCustomizer.applyDialogWindowSize(context, dialog);
        MenuEditTipDialog.show(context, MenuEditTipDialog.SURFACE_RIGHT_MENU);
    }

    private static class OrderAdapter extends RecyclerView.Adapter<MenuOptionHolderSupport.Holder> {
        private final Activity context;
        private final List<RightMenuOrder.MenuItem> items;
        private final Set<String> hidden;
        private ItemTouchHelper touchHelper;
        private boolean marqueeActive = true;
        private final Set<MenuOptionHolderSupport.Holder> attachedHolders = new HashSet<>();

        OrderAdapter(Activity context, List<RightMenuOrder.MenuItem> items, Set<String> hidden) {
            this.context = context;
            this.items = items;
            this.hidden = hidden;
        }

        void setTouchHelper(ItemTouchHelper touchHelper) {
            this.touchHelper = touchHelper;
        }

        void setMarqueeActive(boolean active) {
            if (marqueeActive == active) return;
            marqueeActive = active;
            for (MenuOptionHolderSupport.Holder h : attachedHolders) {
                MarqueeTextHelper.setActive(h.text, active);
            }
        }

        @NonNull
        @Override
        public MenuOptionHolderSupport.Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View row = LayoutInflater.from(context).inflate(R.layout.item_dropdown_option, parent, false);
            return new MenuOptionHolderSupport.Holder(row);
        }

        @Override
        public void onBindViewHolder(@NonNull MenuOptionHolderSupport.Holder holder, int position) {
            RightMenuOrder.MenuItem item = items.get(position);
            MarqueeTextHelper.setTextPreservingMarquee(holder.text, item.label(), marqueeActive);
            boolean isHidden = hidden.contains(item.id());

            int iconRes = RightMenuOrder.iconFor(item.id());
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
                RightMenuOrder.MenuItem cur = items.get(pos);
                if (hidden.contains(cur.id())) hidden.remove(cur.id());
                else hidden.add(cur.id());
                RightMenuOrder.setHiddenIds(context, hidden);
                notifyItemChanged(pos);
            });
        }

        @Override
        public void onViewAttachedToWindow(@NonNull MenuOptionHolderSupport.Holder holder) {
            MenuOptionHolderSupport.attach(attachedHolders, holder, marqueeActive);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull MenuOptionHolderSupport.Holder holder) {
            MenuOptionHolderSupport.detach(attachedHolders, holder);
        }

        @Override
        public void onViewRecycled(@NonNull MenuOptionHolderSupport.Holder holder) {
            MenuOptionHolderSupport.recycle(attachedHolders, holder);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

    }
}
