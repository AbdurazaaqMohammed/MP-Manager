package io.github.abdu.ui.system.shell;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.MPManager.R;

class CommandSuggestionAdapter extends RecyclerView.Adapter<CommandSuggestionAdapter.VH> {
    private final List<CommandEntry> items = new ArrayList<>();
    private final SuggestionClick listener;

    interface SuggestionClick {
        void onClick(String command);
    }

    CommandSuggestionAdapter(SuggestionClick listener) {
        this.listener = listener;
    }

    void setItems(List<CommandEntry> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_command, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        CommandEntry entry = items.get(position);
        holder.title.setText(entry.title);
        holder.summary.setText(entry.summary);
        holder.itemView.setOnClickListener(v -> listener.onClick(entry.title));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView title, summary;
        VH(View v) {
            super(v);
            title = v.findViewById(R.id.title);
            summary = v.findViewById(R.id.summary);
        }
    }
}
