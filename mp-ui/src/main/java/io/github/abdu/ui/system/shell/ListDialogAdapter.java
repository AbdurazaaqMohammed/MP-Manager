package io.github.abdu.ui.system.shell;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import io.github.abdurazaaqmohammed.MPManager.R;

class ListDialogAdapter extends RecyclerView.Adapter<ListDialogAdapter.VH> {
    private final List<String> items;
    private final Listener listener;

    interface Listener {
        void onSelect(String item);
        void onDelete(String item);
    }

    ListDialogAdapter(List<String> items, Listener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_command, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        String item = items.get(position);
        holder.title.setText(item);
        holder.summary.setText("Click to select, long-press to remove");
        holder.itemView.setOnClickListener(v -> listener.onSelect(item));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onDelete(item);
            return true;
        });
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
