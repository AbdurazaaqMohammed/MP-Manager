package io.github.abdu.ui.system.shell;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.MPManager.R;

class BreadcrumbAdapter extends RecyclerView.Adapter<BreadcrumbAdapter.VH> {
    private final List<String> segments = new ArrayList<>();
    private final BreadcrumbClick listener;

    interface BreadcrumbClick {
        void onClick(int index);
    }

    BreadcrumbAdapter(BreadcrumbClick listener) {
        this.listener = listener;
    }

    void setSegments(List<String> list) {
        segments.clear();
        segments.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_breadcrumb, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        holder.btn.setText(segments.get(position));
        holder.btn.setOnClickListener(v -> listener.onClick(position));
    }

    @Override
    public int getItemCount() {
        return segments.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final MaterialButton btn;
        VH(View v) {
            super(v);
            btn = v.findViewById(R.id.breadcrumb_item);
        }
    }
}
