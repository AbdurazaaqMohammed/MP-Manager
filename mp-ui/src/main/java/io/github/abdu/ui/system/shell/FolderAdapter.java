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
import io.github.abdurazaaqmohammed.MPManager.R;

class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.VH> {
    private final List<File> items = new ArrayList<>();
    private final CommandShellActivity.ItemClick<File> listener;

    FolderAdapter(CommandShellActivity.ItemClick<File> listener) {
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
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_folder, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        File f = items.get(position);
        holder.name.setText(f.getName());
        holder.itemView.setOnClickListener(v -> listener.onClick(f));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView name;
        VH(View v) {
            super(v);
            name = v.findViewById(R.id.name);
        }
    }
}
