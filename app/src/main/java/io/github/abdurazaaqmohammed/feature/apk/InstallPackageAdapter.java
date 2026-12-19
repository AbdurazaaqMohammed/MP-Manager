package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Lists scanned install packages with their format, size and path. */
public final class InstallPackageAdapter extends RecyclerView.Adapter<InstallPackageAdapter.ViewHolder>
        implements Filterable {

    private final Context context;
    private final List<InstallPackage> all = new ArrayList<>();
    private final List<InstallPackage> filtered = new ArrayList<>();
    private final PackageFilter filter = new PackageFilter();

    public InstallPackageAdapter(Context context) {
        this.context = context;
    }

    /** Replaces the backing data and refreshes the visible rows. */
    public void setItems(List<InstallPackage> items) {
        all.clear();
        if (items != null) all.addAll(items);
        filter.filter("");
    }

    @Override
    public int getItemCount() {
        return filtered.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(createRow(parent.getContext()));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(filtered.get(position));
    }

    @Override
    public Filter getFilter() {
        return filter;
    }

    private View createRow(Context ctx) {
        int gutter = UiButtons.dp(ctx, 12);
        int onSurface = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
        int onSurfaceVariant = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF757575);
        int primaryContainer = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorPrimaryContainer, 0xFFD0BCFF);
        int onPrimaryContainer = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFF381E72);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiButtons.dp(ctx, 56));
        row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPaddingRelative(gutter, UiButtons.dp(ctx, 8), gutter, UiButtons.dp(ctx, 8));
        TypedValue bg = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true)) {
            row.setBackgroundResource(bg.resourceId);
        }

        ImageView icon = new ImageView(ctx);
        icon.setImageResource(R.drawable.apk_document_24px);
        icon.setColorFilter(primaryContainer);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int iconSize = UiButtons.dp(ctx, 40);
        row.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        LinearLayout text = new LinearLayout(ctx);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.START);
        int textGap = UiButtons.dp(ctx, 12);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.setMarginStart(textGap);
        row.addView(text, textParams);

        TextView name = new TextView(ctx);
        name.setTextSize(15f);
        name.setTextColor(onSurface);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AppFont.applyTo(name);
        text.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView path = new TextView(ctx);
        path.setTextSize(12f);
        path.setTextColor(onSurfaceVariant);
        path.setMaxLines(1);
        path.setEllipsize(TextUtils.TruncateAt.END);
        path.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        path.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AppFont.applyTo(path);
        LinearLayout.LayoutParams pathParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pathParams.topMargin = UiButtons.dp(ctx, 2);
        text.addView(path, pathParams);

        TextView formatBadge = new TextView(ctx);
        formatBadge.setTextSize(11f);
        formatBadge.setTextColor(onPrimaryContainer);
        formatBadge.setBackgroundColor(primaryContainer);
        formatBadge.setGravity(Gravity.CENTER);
        formatBadge.setPadding(UiButtons.dp(ctx, 6), UiButtons.dp(ctx, 3),
                UiButtons.dp(ctx, 6), UiButtons.dp(ctx, 3));
        formatBadge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AppFont.applyTo(formatBadge);
        row.addView(formatBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.setTag(new RowViews(name, path, formatBadge));
        return row;
    }

    static final class RowViews {
        final TextView name;
        final TextView path;
        final TextView format;

        RowViews(TextView name, TextView path, TextView format) {
            this.name = name;
            this.path = path;
            this.format = format;
        }
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        ViewHolder(View itemView) {
            super(itemView);
        }

        void bind(InstallPackage pkg) {
            RowViews views = (RowViews) itemView.getTag();
            String size = Formatter.formatFileSize(itemView.getContext(), pkg.size);
            views.name.setText(pkg.name);
            views.path.setText(size + "  •  " + pkg.path);
            views.format.setText(pkg.formatLabel());
            itemView.setContentDescription(pkg.name + ", " + pkg.formatLabel() + ", " + size);
        }
    }

    private final class PackageFilter extends Filter {
        @Override
        protected FilterResults performFiltering(CharSequence constraint) {
            FilterResults results = new FilterResults();
            List<InstallPackage> out = new ArrayList<>();
            if (TextUtils.isEmpty(constraint)) {
                out.addAll(all);
            } else {
                String pattern = constraint.toString().toLowerCase(Locale.getDefault()).trim();
                for (InstallPackage pkg : all) {
                    if (pkg.name.toLowerCase(Locale.getDefault()).contains(pattern)
                            || pkg.path.toLowerCase(Locale.getDefault()).contains(pattern)) {
                        out.add(pkg);
                    }
                }
            }
            results.values = out;
            results.count = out.size();
            return results;
        }

        @Override
        @SuppressWarnings("unchecked")
        protected void publishResults(CharSequence constraint, FilterResults results) {
            filtered.clear();
            if (results.values != null) filtered.addAll((List<InstallPackage>) results.values);
            notifyDataSetChanged();
        }
    }
}
