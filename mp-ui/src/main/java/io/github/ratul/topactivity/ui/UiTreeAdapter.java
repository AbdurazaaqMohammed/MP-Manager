package io.github.ratul.topactivity.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiText;
import io.github.ratul.topactivity.analysis.UiTreeFlattener;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * RecyclerView adapter for the UI node tree.
 */
public final class UiTreeAdapter extends RecyclerView.Adapter<UiTreeAdapter.Holder> {

    public interface Listener {
        void onNodeSelected(UiNode node);
        void onNodeToggled(UiNode node);
    }

    private final Context context;
    private final Listener listener;
    private final List<UiTreeFlattener.Row> rows = new ArrayList<>();
    private final GradientDrawable selectedBackground;
    private final int unselectedBackgroundRes;
    private final int basePaddingStart;
    private final int paddingEnd;
    private final int indentStep;
    private final int titleColor;
    private final int matchColor;
    private int selectedIndex = -1;

    public UiTreeAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        basePaddingStart = UiButtons.dp(context, 4);
        paddingEnd = UiButtons.dp(context, 8);
        indentStep = UiButtons.dp(context, 8);
        unselectedBackgroundRes = resolveSelectableBackground(context);
        titleColor = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, 0);
        matchColor = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimary, 0);
        selectedBackground = new GradientDrawable();
        selectedBackground.setCornerRadius(UiButtons.dp(context, 8));
        selectedBackground.setColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceContainerHighest,
                MaterialColors.getColor(context,
                        com.google.android.material.R.attr.colorSecondaryContainer, 0)));
        setHasStableIds(true);
    }

    private static int resolveSelectableBackground(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
            return value.resourceId;
        }
        return 0;
    }

    public void setRows(List<UiTreeFlattener.Row> newRows, int selectedNodeIndex) {
        rows.clear();
        if (newRows != null) rows.addAll(newRows);
        selectedIndex = selectedNodeIndex;
        notifyDataSetChanged();
    }

    public int rowPositionForNode(int nodeIndex) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).node.index == nodeIndex) return i;
        }
        return -1;
    }

    @Override
    public long getItemId(int position) {
        return rows.get(position).node.index;
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ui_analysis_node, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        UiTreeFlattener.Row row = rows.get(position);
        UiNode node = row.node;
        String shortClass = UiText.shortClassName(node.className);
        if (shortClass.isEmpty()) shortClass = context.getString(android.R.string.unknownName);
        holder.title.setText(shortClass);
        if (row.searchMatch && matchColor != 0) {
            holder.title.setTextColor(matchColor);
        } else if (titleColor != 0) {
            holder.title.setTextColor(titleColor);
        }
        holder.subtitle.setText(buildSubtitle(row));
        holder.subtitle.setVisibility(holder.subtitle.getText().length() == 0 ? View.GONE : View.VISIBLE);

        int indent = basePaddingStart + Math.min(node.depth, 9) * indentStep;
        holder.itemView.setPaddingRelative(indent, 0, paddingEnd, 0);
        holder.itemView.setSelected(node.index == selectedIndex);
        if (node.index == selectedIndex) {
            holder.itemView.setBackground(selectedBackground);
        } else if (unselectedBackgroundRes != 0) {
            holder.itemView.setBackgroundResource(unselectedBackgroundRes);
        } else {
            holder.itemView.setBackground(null);
        }

        if (row.toggleVisible) {
            holder.toggle.setVisibility(View.VISIBLE);
            holder.toggle.setIconResource(row.expanded
                    ? R.drawable.arrow_drop_down_24px : R.drawable.chevron_right_24px);
            int descRes = row.expanded ? R.string.ui_analysis_collapse_node
                    : R.string.ui_analysis_expand_node;
            holder.toggle.setContentDescription(context.getString(descRes, shortClass));
            holder.toggle.setOnClickListener(v -> listener.onNodeToggled(node));
        } else {
            holder.toggle.setVisibility(View.INVISIBLE);
            holder.toggle.setContentDescription(null);
            holder.toggle.setOnClickListener(null);
        }
        holder.itemView.setOnClickListener(v -> listener.onNodeSelected(node));
    }

    private String buildSubtitle(UiTreeFlattener.Row row) {
        UiNode node = row.node;
        String value = "";
        if (!UiText.isBlank(node.text)) {
            value = "\"" + UiText.preview(node.text, 90) + "\"";
        } else if (!UiText.isBlank(node.contentDescription)) {
            value = "\"" + UiText.preview(node.contentDescription, 90) + "\"";
        } else if (!UiText.isBlank(node.hintText)) {
            value = "\"" + UiText.preview(node.hintText, 90) + "\"";
        }
        String shortId = UiText.shortResourceId(node.resourceId);
        if (!value.isEmpty() && !shortId.isEmpty()) {
            return context.getString(R.string.ui_analysis_tree_subtitle_format, value, shortId);
        }
        if (!value.isEmpty()) return value;
        return shortId;
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final MaterialButton toggle;
        final TextView title;
        final TextView subtitle;

        Holder(View itemView) {
            super(itemView);
            Context context = itemView.getContext();
            toggle = UiButtons.createIcon(context, R.drawable.chevron_right_24px,
                    R.string.ui_analysis_toggle_children);
            toggle.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            int iconTint = MaterialColors.getColor(context,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
            if (iconTint != 0) toggle.setIconTint(ColorStateList.valueOf(iconTint));
            toggle.setMinWidth(0);
            toggle.setMinimumWidth(0);
            toggle.setMinHeight(0);
            toggle.setMinimumHeight(0);
            toggle.setIconSize(UiButtons.dp(context, 20));
            toggle.setPadding(UiButtons.dp(context, 4), UiButtons.dp(context, 4),
                    UiButtons.dp(context, 4), UiButtons.dp(context, 4));
            ((LinearLayout) itemView).addView(toggle, 0,
                    new LinearLayout.LayoutParams(
                            UiButtons.dp(context, 36), UiButtons.dp(context, 40)));
            title = itemView.findViewById(R.id.ui_node_title);
            subtitle = itemView.findViewById(R.id.ui_node_subtitle);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            AppFont.applyTo(title);
            AppFont.applyTo(subtitle);
        }
    }
}
