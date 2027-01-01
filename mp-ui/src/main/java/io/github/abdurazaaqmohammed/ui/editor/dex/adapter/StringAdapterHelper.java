package io.github.abdurazaaqmohammed.ui.editor.dex.adapter;

/**
 * Static row helpers for {@link StringAdapter}.
 * Each moved body is identical to the original block.
 */
public final class StringAdapterHelper {

    private StringAdapterHelper() {
    }

    /** Binds a section-header row and clears its interaction. */
    public static void bindHeader(StringAdapter.ViewHolder holder, StringAdapter.SectionHeader header) {
        holder.original.setText(header.title);
        holder.itemView.setOnClickListener(null);
        holder.itemView.setOnLongClickListener(null);
        holder.itemView.setClickable(false);
        holder.itemView.setFocusable(false);
    }
}