package io.github.ratul.topactivity.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.ratul.topactivity.analysis.UiFinding;
import io.github.ratul.topactivity.analysis.UiSnapshot;

/**
 * RecyclerView adapter for analysis findings.
 */
public final class UiIssueAdapter extends RecyclerView.Adapter<UiIssueAdapter.Holder> {

    public interface Listener {
        void onFindingSelected(UiFinding finding);
    }

    private final Context context;
    private final Listener listener;
    private final List<UiFinding> findings = new ArrayList<>();
    private UiSnapshot snapshot;

    public UiIssueAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submit(UiSnapshot snapshot, List<UiFinding> newFindings) {
        this.snapshot = snapshot;
        findings.clear();
        if (newFindings != null) findings.addAll(newFindings);
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        UiFinding finding = findings.get(position);
        return finding.nodeIndex * 100L + finding.type.ordinal();
    }

    @Override
    public int getItemCount() {
        return findings.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ui_analysis_issue, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        UiFinding finding = findings.get(position);
        holder.title.setText(UiFindingText.message(context, finding));
        String severity = UiFindingText.severityLabel(context, finding.severity);
        String nodeMeta = UiFindingText.nodeMeta(context, snapshot, finding);
        holder.detail.setText(context.getString(R.string.ui_analysis_tree_subtitle_format,
                severity, nodeMeta));
        boolean isInfo = finding.severity == UiFinding.Severity.INFO;
        holder.icon.setImageResource(isInfo
                ? R.drawable.baseline_info_24 : R.drawable.ic_circle_exclamation_24);
        int colorAttr = isInfo
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorError;
        int color = MaterialColors.getColor(context, colorAttr, 0);
        holder.icon.setImageTintList(ColorStateList.valueOf(color));
        holder.itemView.setOnClickListener(v -> listener.onFindingSelected(finding));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView detail;

        Holder(View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.ui_issue_icon);
            title = itemView.findViewById(R.id.ui_issue_title);
            detail = itemView.findViewById(R.id.ui_issue_detail);
            AppFont.applyTo(title);
            AppFont.applyTo(detail);
        }
    }
}
