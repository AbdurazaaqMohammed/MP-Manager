package io.github.abdurazaaqmohammed.ui.common.widget;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;

/** Shared menu-option row holder plus marquee attach, detach and recycle helpers. */
public final class MenuOptionHolderSupport {

    private MenuOptionHolderSupport() {
    }

    public static final class Holder extends RecyclerView.ViewHolder {
        public final ImageView icon;
        public final TextView text;
        public final ImageButton hideButton;
        public final ImageView dragHandle;

        public Holder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.optionIcon);
            text = itemView.findViewById(R.id.optionText);
            hideButton = itemView.findViewById(R.id.optionHideButton);
            dragHandle = itemView.findViewById(R.id.optionDragHandle);
            MarqueeTextHelper.configure(text);
        }
    }

    /**
     * Shared reorder adapter for the family menu customizers. Subclasses supply the
     * row accessors (id/label/icon), the grid-layout flag, and hidden-id persistence.
     * Behavior is identical to the three former inline OrderAdapter bodies: same
     * layouts, marquee toggling, alpha/hide-icon rendering, and click-to-toggle-hidden.
     */
    public abstract static class OrderAdapterBase<T> extends RecyclerView.Adapter<Holder> {
        protected final Activity context;
        protected final List<T> items;
        protected final Set<String> hidden;
        private ItemTouchHelper touchHelper;
        private boolean marqueeActive = true;
        private final Set<Holder> attachedHolders = new HashSet<>();

        protected OrderAdapterBase(Activity context, List<T> items, Set<String> hidden) {
            this.context = context;
            this.items = items;
            this.hidden = hidden;
        }

        protected abstract boolean gridLayout();

        protected abstract String idOf(int position);

        protected abstract String labelOf(int position);

        protected abstract int iconOf(String id);

        protected abstract void persistHidden(Set<String> hidden);

        public void setTouchHelper(ItemTouchHelper touchHelper) {
            this.touchHelper = touchHelper;
        }

        public void setMarqueeActive(boolean active) {
            if (marqueeActive == active) return;
            marqueeActive = active;
            for (Holder h : attachedHolders) {
                MarqueeTextHelper.setActive(h.text, active);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View row = LayoutInflater.from(context).inflate(gridLayout()
                    ? R.layout.item_file_menu_customize_grid
                    : R.layout.item_dropdown_option, parent, false);
            return new Holder(row);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            String id = idOf(position);
            String label = labelOf(position);
            MarqueeTextHelper.setTextPreservingMarquee(holder.text, label, marqueeActive);
            boolean isHidden = hidden.contains(id);

            int iconRes = iconOf(id);
            holder.icon.setImageResource(isHidden ? R.drawable.visibility_off_24px : iconRes);
            holder.icon.setAlpha(isHidden ? 0.45f : 1f);
            holder.text.setAlpha(isHidden ? 0.45f : 1f);
            holder.itemView.setAlpha(isHidden ? 0.6f : 1f);

            holder.hideButton.setVisibility(View.GONE);
            holder.hideButton.setOnClickListener(null);
            holder.dragHandle.setVisibility(View.GONE);
            holder.dragHandle.setOnTouchListener(null);
            holder.itemView.setContentDescription(context.getString(
                    isHidden ? R.string.restore_sidebar_item : R.string.hide) + ": " + label);
            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos < 0) return;
                String curId = idOf(pos);
                if (hidden.contains(curId)) hidden.remove(curId);
                else hidden.add(curId);
                persistHidden(hidden);
                notifyItemChanged(pos);
            });
        }

        @Override
        public void onViewAttachedToWindow(@NonNull Holder holder) {
            attach(attachedHolders, holder, marqueeActive);
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull Holder holder) {
            detach(attachedHolders, holder);
        }

        @Override
        public void onViewRecycled(@NonNull Holder holder) {
            recycle(attachedHolders, holder);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    public static void attach(Set<Holder> attached, Holder holder, boolean marqueeActive) {
        attached.add(holder);
        MarqueeTextHelper.setActive(holder.text, marqueeActive);
    }

    public static void detach(Set<Holder> attached, Holder holder) {
        attached.remove(holder);
        MarqueeTextHelper.setActive(holder.text, false);
    }

    public static void recycle(Set<Holder> attached, Holder holder) {
        attached.remove(holder);
        MarqueeTextHelper.setActive(holder.text, false);
    }
}
