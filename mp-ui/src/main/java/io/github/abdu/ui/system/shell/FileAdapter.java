package io.github.abdu.ui.system.shell;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import io.github.abdurazaaqmohammed.MPManager.R;

class FileAdapter extends RecyclerView.Adapter<FileAdapter.VH> {
    private final List<File> items = new ArrayList<>();
    private final CommandShellActivity.ItemClick<File> listener;

    FileAdapter(CommandShellActivity.ItemClick<File> listener) {
        this.listener = listener;
    }

    void setItems(List<File> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_file, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        File f = items.get(position);
        holder.name.setText(f.getName());
        holder.size.setText(formatSize(f.length()));
        holder.itemView.setOnClickListener(v -> listener.onClick(f));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private String formatSize(long size) {
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format(Locale.US, "%.1f KB", size / 1024.0);
        return String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024.0));
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView name, size;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.name);
            size = v.findViewById(R.id.size);
        }
    }
}
