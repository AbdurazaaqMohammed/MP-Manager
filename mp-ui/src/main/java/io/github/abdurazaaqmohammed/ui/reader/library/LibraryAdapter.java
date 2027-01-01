package io.github.abdurazaaqmohammed.ui.reader.library;

import android.content.Context;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Row adapter for library header and book rows. */
final class LibraryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_BOOK = 1;

    interface Listener {
        int surfaceColor();

        void onOpenBook(LibraryEntry entry);

        void onEntryMenu(View anchor, LibraryEntry entry);
    }

    private final Context context;
    private final Listener listener;
    private final List<LibraryRow> rows = new ArrayList<>();
    private LibraryGroupBy groupBy = LibraryGroupBy.NONE;

    LibraryAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    void setRows(List<LibraryRow> newRows, LibraryGroupBy groupBy) {
        this.groupBy = groupBy;
        rows.clear();
        rows.addAll(newRows);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).isHeader() ? TYPE_HEADER : TYPE_BOOK;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == TYPE_HEADER) {
            TextView header = new TextView(parent.getContext());
            header.setTextSize(13f);
            header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            header.setMinHeight(UiButtons.dp(parent.getContext(), 40));
            header.setPaddingRelative(UiButtons.dp(parent.getContext(), 16), 0, 0, 0);
            header.setTextColor(ThemeRegistry.packColor(header.getContext(), "colorPrimary",
                    MaterialColors.getColor(header.getContext(),
                            com.google.android.material.R.attr.colorPrimary,
                            listener.surfaceColor())));
            AppFont.applyTo(header);
            header.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(header) { };
        }
        LinearLayout column = new LinearLayout(parent.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        column.setMinimumHeight(UiButtons.dp(parent.getContext(), 64));
        column.setPaddingRelative(
                UiButtons.dp(parent.getContext(), 16), UiButtons.dp(parent.getContext(), 10),
                UiButtons.dp(parent.getContext(), 16), UiButtons.dp(parent.getContext(), 10));
        column.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(parent.getContext());
        title.setTextSize(16f);
        title.setTextColor(ThemeRegistry.packColor(title.getContext(), "colorOnSurface",
                MaterialColors.getColor(title.getContext(),
                        com.google.android.material.R.attr.colorOnSurface, listener.surfaceColor())));
        AppFont.applyTo(title);
        int variantColor = ThemeRegistry.packColor(parent.getContext(), "colorOnSurfaceVariant",
                MaterialColors.getColor(parent.getContext(),
                        com.google.android.material.R.attr.colorOnSurfaceVariant,
                        listener.surfaceColor()));
        TextView subtitle = new TextView(parent.getContext());
        subtitle.setTextSize(12f);
        subtitle.setTextColor(variantColor);
        AppFont.applyTo(subtitle);
        TextView status = new TextView(parent.getContext());
        status.setTextSize(12f);
        status.setTextColor(variantColor);
        AppFont.applyTo(status);
        column.addView(title);
        column.addView(subtitle);
        column.addView(status);
        return new BookHolder(column, title, subtitle, status);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        LibraryRow row = rows.get(position);
        if (row.isHeader()) {
            ((TextView) holder.itemView).setText(headerText(row.header));
            return;
        }
        BookHolder book = (BookHolder) holder;
        LibraryEntry entry = row.entry;
        book.title.setText(entry.info.title);
        book.subtitle.setText(subtitleText(entry));
        String status = statusText(entry);
        book.status.setText(status);
        book.status.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        book.itemView.setOnClickListener(v -> listener.onOpenBook(entry));
        book.itemView.setOnLongClickListener(v -> {
            listener.onEntryMenu(v, entry);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    private String headerText(String key) {
        if (key == null || key.isEmpty()) {
            return groupBy == LibraryGroupBy.SERIES
                    ? context.getString(R.string.library_no_series)
                    : context.getString(R.string.library_unknown_author);
        }
        return key;
    }

    private String subtitleText(LibraryEntry entry) {
        List<String> parts = new ArrayList<>();
        String author = entry.info.author == null ? "" : entry.info.author.trim();
        parts.add(author.isEmpty() ? context.getString(R.string.library_unknown_author) : author);
        if (entry.info.series != null && !entry.info.series.trim().isEmpty()) {
            parts.add(context.getString(R.string.library_series_part,
                    entry.info.series.trim(), formatIndex(entry.info.seriesIndex)));
        }
        if (!entry.duplicateBookIds.isEmpty()) {
            parts.add(context.getString(R.string.library_copies_count,
                    entry.duplicateBookIds.size() + 1));
        }
        if (entry.info.format != null) parts.add(entry.info.format);
        parts.add(Formatter.formatFileSize(context, entry.info.size));
        return String.join(" · ", parts);
    }

    private static String formatIndex(float index) {
        if (index == Math.floor(index) && !Float.isInfinite(index)) {
            return Integer.toString((int) index);
        }
        return Float.toString(index);
    }

    private String statusText(LibraryEntry entry) {
        List<String> parts = new ArrayList<>();
        if (entry.lastOpenedAt <= 0) {
            parts.add(context.getString(R.string.library_not_started));
        } else if (entry.info.unitCount > 0) {
            int percent = (int) Math.round(
                    (entry.readUnit + entry.readFraction) * 100.0 / entry.info.unitCount);
            percent = Math.max(0, Math.min(100, percent));
            parts.add(context.getString(R.string.reader_progress_percent, percent));
        } else {
            parts.add(DateFormat.getDateFormat(context)
                    .format(new Date(entry.lastOpenedAt)));
        }
        if (entry.favorite) parts.add(context.getString(R.string.library_shelf_favorites));
        if (entry.shelf == ReaderLibraryRepository.SHELF_TO_READ) {
            parts.add(context.getString(R.string.library_shelf_to_read));
        } else if (entry.shelf == ReaderLibraryRepository.SHELF_READ) {
            parts.add(context.getString(R.string.library_shelf_read));
        }
        return String.join(" · ", parts);
    }

    private static final class BookHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final TextView status;

        BookHolder(View itemView, TextView title, TextView subtitle, TextView status) {
            super(itemView);
            this.title = title;
            this.subtitle = subtitle;
            this.status = status;
        }
    }
}
