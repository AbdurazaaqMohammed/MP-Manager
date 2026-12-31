package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

public class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.ViewHolder> {

    public interface Callbacks {
        String labelOf(File file);

        int theme();

        boolean isBatchMode();

        boolean isBatchSelected(int position);

        boolean isOrganizeMode();

        void onBookmarkClicked(int position);

        void onBookmarkLongClicked(int position, View anchor);

        void onEditClicked(int position);

        void onDeleteClicked(int position);

        void onDragHandleTouched(RecyclerView.ViewHolder holder);
    }

    private final android.content.Context context;
    public final ArrayList<File> values;
    private final Callbacks callbacks;
    private boolean marqueeActive;

    public BookmarksAdapter(android.content.Context context, ArrayList<File> values, Callbacks callbacks) {
        this.context = context;
        this.values = values;
        this.callbacks = callbacks;
    }

    public void setMarqueeActive(boolean active, @Nullable RecyclerView list) {
        if (this.marqueeActive == active && list == null) return;
        this.marqueeActive = active;
        if (list != null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                RecyclerView.ViewHolder vh = list.getChildViewHolder(list.getChildAt(i));
                if (vh instanceof ViewHolder bh) {
                    MarqueeTextHelper.setActive(bh.name, active);
                }
            }
        }
    }

    public boolean dragMove(int fromPos, int toPos) {
        if (fromPos < 0 || toPos < 0 || fromPos >= values.size() || toPos >= values.size() || fromPos == toPos) {
            return false;
        }
        int step = fromPos < toPos ? 1 : -1;
        for (int i = fromPos; i != toPos; i += step) {
            Collections.swap(values, i, i + step);
            notifyItemMoved(i, i + step);
        }
        return true;
    }

    @Override
    public int getItemCount() {
        return values.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_bookmark, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onViewAttachedToWindow(@NonNull ViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        if (marqueeActive) {
            holder.itemView.post(() -> {
                if (marqueeActive && holder.itemView.isAttachedToWindow()) {
                    MarqueeTextHelper.setActive(holder.name, true);
                }
            });
        } else {
            MarqueeTextHelper.setActive(holder.name, false);
        }
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull ViewHolder holder) {
        MarqueeTextHelper.setActive(holder.name, false);
        super.onViewDetachedFromWindow(holder);
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        MarqueeTextHelper.setActive(holder.name, false);
        super.onViewRecycled(holder);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        File file = values.get(position);
        holder.itemView.setElevation(0f);
        holder.itemView.setTranslationY(0f);

        String label = callbacks != null ? callbacks.labelOf(file) : null;
        bindBookmarkItem(context, callbacks.theme(), file, label, holder.icon, holder.name, holder.path);
        MarqueeTextHelper.setActive(holder.name, marqueeActive);

        boolean batch = callbacks != null && callbacks.isBatchMode();
        boolean organize = callbacks != null && callbacks.isOrganizeMode();
        int bgColor = MaterialColors.getColor(holder.itemView,
                batch && callbacks.isBatchSelected(position)
                        ? com.google.android.material.R.attr.colorPrimaryContainer
                        : com.google.android.material.R.attr.colorSurfaceContainerHigh,
                Color.TRANSPARENT);
        if (holder.itemView instanceof MaterialCardView card) {
            card.setCardBackgroundColor(bgColor);
        } else {
            holder.itemView.setBackgroundColor(batch && callbacks.isBatchSelected(position)
                    ? bgColor
                    : Color.TRANSPARENT);
        }

        if (organize) {
            holder.editButton.setVisibility(View.VISIBLE);
            holder.deleteButton.setVisibility(View.VISIBLE);
            holder.dragHandle.setVisibility(View.VISIBLE);
            holder.editButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && callbacks != null) callbacks.onEditClicked(pos);
            });
            holder.deleteButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && callbacks != null) callbacks.onDeleteClicked(pos);
            });
            holder.dragHandle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN && callbacks != null) {
                    callbacks.onDragHandleTouched(holder);
                }
                return true;
            });
            holder.itemView.setOnClickListener(null);
            holder.itemView.setOnLongClickListener(null);
        } else {
            holder.editButton.setVisibility(View.GONE);
            holder.deleteButton.setVisibility(View.GONE);
            holder.dragHandle.setVisibility(View.GONE);
            holder.editButton.setOnClickListener(null);
            holder.deleteButton.setOnClickListener(null);
            holder.dragHandle.setOnTouchListener(null);
            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && callbacks != null) callbacks.onBookmarkClicked(pos);
            });
            holder.itemView.setOnLongClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && callbacks != null) {
                    callbacks.onBookmarkLongClicked(pos, v);
                    return true;
                }
                return false;
            });
        }
    }

    public static void bindBookmarkItem(
            android.content.Context activity,
            int theme,
            File rawFile,
            String customLabel,
            ImageView iconView,
            TextView nameView,
            TextView pathView) {
        File file = SafFs.wrap(rawFile);
        String displayPath = SafFile.displayPathOf(file);
        String name = (customLabel != null && !customLabel.isEmpty()) ? customLabel : file.getName();
        if (name == null || name.isEmpty()) {
            name = displayPath;
        }
        if (!android.text.TextUtils.equals(nameView.getText(), name)) {
            if (nameView.isSelected()) nameView.setSelected(false);
            nameView.setText(name);
        }
        if (pathView != null) {
            if (displayPath == null || displayPath.isEmpty()) {
                pathView.setVisibility(View.GONE);
            } else {
                pathView.setText(displayPath);
                pathView.setVisibility(View.VISIBLE);
            }
        }
        iconView.setColorFilter(null);
        iconView.setImageDrawable(
                FileIconSpec.drawableForPath(activity, file.getPath(), !file.isFile(), theme));
    }

    public static final class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView name;
        final TextView path;
        final ImageButton editButton;
        final ImageButton deleteButton;
        final ImageView dragHandle;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.bookmarkIcon);
            name = itemView.findViewById(R.id.bookmarkName);
            MarqueeTextHelper.configure(name);
            path = itemView.findViewById(R.id.bookmarkPath);
            editButton = itemView.findViewById(R.id.bookmarkEditButton);
            deleteButton = itemView.findViewById(R.id.bookmarkDeleteButton);
            dragHandle = itemView.findViewById(R.id.bookmarkDragHandle);
        }
    }
}
