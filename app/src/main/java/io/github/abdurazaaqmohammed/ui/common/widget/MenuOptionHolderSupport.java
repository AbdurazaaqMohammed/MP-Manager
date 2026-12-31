package io.github.abdurazaaqmohammed.ui.common.widget;

import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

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
