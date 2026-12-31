package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;

/** List adapter that renders console log entries and expands stack details on demand. */
class ConsoleAdapter extends RecyclerView.Adapter<ConsoleAdapter.VH> {
    static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final List<ConsoleLogEntry> items = new ArrayList<>();
    private final Set<Long> expandedIds = new HashSet<>();
    private final Consumer<ConsoleLogEntry> onEntryLongPress;

    ConsoleAdapter(Consumer<ConsoleLogEntry> onEntryLongPress) {
        this.onEntryLongPress = onEntryLongPress;
    }

    void submit(List<ConsoleLogEntry> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_console_log, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        ConsoleLogEntry e = items.get(position);
        h.badge.setText(e.level.name());
        int badgeColor = switch (e.level) {
            case ERROR -> 0xFFB3261E;
            case WARN -> 0xFFE6A100;
            case NETWORK -> 0xFF8E24AA;
            case LOG -> 0xFF2E7D32;
        };
        h.badge.setTextColor(badgeColor);
        h.timestamp.setText(TIME_FMT.format(new Date(e.timestampMs)));

        String src = e.sourceUrl;
        if (!src.isEmpty() && e.lineNumber > 0) src += ":" + e.lineNumber;
        h.source.setText(src);
        h.message.setText(e.message);

        boolean expanded = expandedIds.contains(e.id);
        boolean hasExtra = !e.stackTrace.isEmpty() || e.httpStatus != 0 || !e.requestType.isEmpty();
        if (expanded && hasExtra) {
            StringBuilder extra = new StringBuilder();
            if (!e.requestType.isEmpty()) extra.append("Type: ").append(e.requestType).append("  ");
            if (e.httpStatus != 0) extra.append("Code: ").append(e.httpStatus);
            if (!e.stackTrace.isEmpty()) {
                if (extra.length() > 0) extra.append("\n");
                extra.append(e.stackTrace);
            }
            h.stackPreview.setText(extra.toString());
            h.stackPreview.setVisibility(View.VISIBLE);
        } else {
            h.stackPreview.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> {
            if (expandedIds.contains(e.id)) expandedIds.remove(e.id);
            else expandedIds.add(e.id);
            notifyItemChanged(h.getBindingAdapterPosition());
        });
        h.itemView.setOnLongClickListener(v -> {
            onEntryLongPress.accept(e);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView badge, timestamp, source, message, stackPreview;

        VH(View v) {
            super(v);
            badge = v.findViewById(R.id.console_level_badge);
            timestamp = v.findViewById(R.id.console_timestamp);
            source = v.findViewById(R.id.console_source);
            message = v.findViewById(R.id.console_message);
            stackPreview = v.findViewById(R.id.console_stack_preview);
        }
    }
}