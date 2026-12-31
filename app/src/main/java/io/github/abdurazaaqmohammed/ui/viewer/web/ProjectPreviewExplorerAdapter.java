package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.icons.AnimatedBadgeViewHelper;

/** List adapter for the project file explorer drawer. */
public class ProjectPreviewExplorerAdapter extends RecyclerView.Adapter<ProjectPreviewExplorerAdapter.VH> {
    private final List<String> files = new ArrayList<>();
    private String activePath = "";
    private final Consumer<CharSequence> feedback;
    private final DrawerLayout drawer;
    private final WebViewEngine engine;
    private final WebPreviewPort webPreviewPort = ServiceLocator.get().webPreviewPort();

    public ProjectPreviewExplorerAdapter(Consumer<CharSequence> feedback, DrawerLayout drawer, WebViewEngine engine) {
        this.feedback = feedback;
        this.drawer = drawer;
        this.engine = engine;
    }

    void submit(List<String> list) {
        files.clear();
        files.addAll(list);
        notifyDataSetChanged();
    }

    void setActivePath(String path) {
        activePath = path == null ? "" : path;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_project_explorer, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        String rel = files.get(position);
        boolean isHtml = webPreviewPort.isHtmlFileName(rel);
        h.path.setText(rel);

        int primary = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32);
        int normal = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
        int muted = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666);

        boolean isActive = rel.equals(activePath);
        h.path.setTextColor(isActive ? primary : (isHtml ? normal : muted));
        if (isHtml) {
            h.icon.setVisibility(View.GONE);
            AnimatedBadgeViewHelper.bindGlobeOnlyIcon(h.composeIcon, 20, null);
        } else {
            AnimatedBadgeViewHelper.clearIcon(h.composeIcon);
            h.icon.setVisibility(View.VISIBLE);
            h.icon.setImageResource(R.drawable.baseline_insert_drive_file_24);
            h.icon.setColorFilter(isActive ? primary : muted);
        }

        h.itemView.setOnClickListener(v -> {
            if (isHtml) {
                engine.loadEntry(rel);
                drawer.closeDrawer(GravityCompat.START);
            } else {
                feedback.accept(
                        rel + " (" + webPreviewPort.guessMimeType(rel) + ")");
            }
        });
    }

    @Override
    public int getItemCount() {
        return files.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final ImageView composeIcon;
        final TextView path;

        VH(View v) {
            super(v);
            icon = v.findViewById(R.id.explorer_file_icon);
            composeIcon = v.findViewById(R.id.explorer_file_compose_icon);
            path = v.findViewById(R.id.explorer_file_path);
        }
    }
}