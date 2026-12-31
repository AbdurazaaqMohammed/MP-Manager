package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.ui.common.widget.MenuOptionHolderSupport;
import io.github.abdurazaaqmohammed.ui.common.util.MenuEditTipDialog;
import io.github.abdurazaaqmohammed.ui.files.FileMenuCustomizer;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ApkMoreMenuCustomizer {

    private ApkMoreMenuCustomizer() {}

    public static void show(Activity context, Runnable onDismiss) {
        DialogUtil dialogUtil = new DialogUtil(context);
        ApkMoreMenuStore menuStore = UiPortsApkTools.apkToolsMoreMenu();
        List<ApkMoreMenuItem> items = new ArrayList<>(menuStore.loadItems());
        Set<String> hidden = new HashSet<>(menuStore.getHiddenIds());

        RecyclerView list = FileMenuCustomizer.newSingleColumnList(context);

        OrderAdapter adapter = new OrderAdapter(context, items, hidden);
        list.setAdapter(adapter);

        ItemTouchHelper helper = FileMenuCustomizer.createVerticalSwapDragHelper(items, adapter);
        helper.attachToRecyclerView(list);
        adapter.setTouchHelper(helper);

        var dialog = BaseDialog.pinnedButtonBarBuilder(context)
                .setTitle(context.getString(R.string.customize_apk_more))
                .setMessage(context.getString(R.string.customize_apk_more_hint))
                .setView(list)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.reset, (d, w) -> {
                    menuStore.resetToDefault();
                    hidden.clear();
                    hidden.addAll(menuStore.getHiddenIds());
                    items.clear();
                    items.addAll(menuStore.loadItems());
                    adapter.notifyDataSetChanged();
                    FileMenuCustomizer.feedback(context, R.string.menu_order_reset);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            adapter.setMarqueeActive(false);
            List<String> ids = new ArrayList<>();
            for (ApkMoreMenuItem item : items) ids.add(item.id());
            menuStore.saveOrder(ids);
            menuStore.setHiddenIds(hidden);
            if (onDismiss != null) onDismiss.run();
        });
        dialog.show();
        dialogUtil.styleAlertDialog(dialog);
        FileMenuCustomizer.applyDialogWindowSize(context, dialog);
        MenuEditTipDialog.show(context, MenuEditTipDialog.SURFACE_APK_MORE);
    }

    private static class OrderAdapter extends RecyclerView.Adapter<MenuOptionHolderSupport.Holder> {
        private final Activity context;
        private final List<ApkMoreMenuItem> items;
        private final Set<String> hidden;
        private ItemTouchHelper touchHelper;
        private boolean marqueeActive = true;
        private final Set<MenuOptionHolderSupport.Holder> attachedHolders = new HashSet<>();

        OrderAdapter(Activity context, List<ApkMoreMenuItem> items, Set<String> hidden) {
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
            ApkMoreMenuItem item = items.get(position);
            MarqueeTextHelper.setTextPreservingMarquee(holder.text, item.label(), marqueeActive);
            boolean isHidden = hidden.contains(item.id());

            int iconRes = item.iconRes();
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
                ApkMoreMenuItem cur = items.get(pos);
                if (hidden.contains(cur.id())) hidden.remove(cur.id());
                else hidden.add(cur.id());
                UiPortsApkTools.apkToolsMoreMenu().setHiddenIds(hidden);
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
