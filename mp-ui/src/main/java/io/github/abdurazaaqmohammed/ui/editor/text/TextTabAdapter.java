package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

/** Tabs drawer adapter extracted from {@link TextEditorActivity}. */
final class TextTabAdapter extends RecyclerView.Adapter<TextTabAdapter.TabVH> {

    private final TextEditorActivity host;

    TextTabAdapter(TextEditorActivity host) {
        this.host = host;
    }

    static class TabVH extends RecyclerView.ViewHolder {
        final TextView title;
        final View close;

        TabVH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tab_title);
            close = itemView.findViewById(R.id.tab_close);
        }
    }

    @NonNull
    @Override
    public TabVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new TabVH(host.getLayoutInflater().inflate(R.layout.editor_tab_item, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull TabVH holder, int position) {
        TextEditorActivity.EditorTab tab = host.tabs.get(position);
        holder.title.setText(getTabLabel(tab));
        holder.title.setTextColor(position == host.currentIndex
                ? MaterialColors.getColor(holder.title, android.R.attr.colorPrimary, Color.BLUE)
                : MaterialColors.getColor(holder.title, com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        holder.close.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos >= 0) TextTabFlowOps.closeTab(host, pos);
        });
        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos >= 0) {
                TextTabFlowOps.selectTab(host, pos);
                host.drawerLayout.closeDrawer(GravityCompat.START);
            }
        });
    }

    @Override
    public int getItemCount() {
        return host.tabs.size();
    }

    static String getTabLabel(TextEditorActivity.EditorTab tab) {
        return (tab.modified ? "\u25CF " : "") + tab.title;
    }
}
