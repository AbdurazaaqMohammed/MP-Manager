package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.util.LruCache;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Lists scanned install packages with their real icon, format, size and path. */
public final class InstallPackageAdapter extends RecyclerView.Adapter<InstallPackageAdapter.ViewHolder>
        implements Filterable {

    // Icon and metadata work runs through AppExecutors. Results are cached
    // by path, modification time, and size. The cache key changes after a
    // file replacement. One load per key runs at a time.
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int ICON_CACHE_MAX = 200;

    private final Context context;
    private final List<InstallPackage> all = new ArrayList<>();
    private final List<InstallPackage> filtered = new ArrayList<>();
    private final PackageFilter filter = new PackageFilter();
    private final LruCache<String, Drawable> iconCache = new LruCache<>(ICON_CACHE_MAX);
    private final LruCache<String, String> labelCache = new LruCache<>(ICON_CACHE_MAX);
    private final Set<String> iconLoads = new HashSet<>();
    private final Set<String> labelLoads = new HashSet<>();
    private OnPackageClickListener clickListener;

    public InstallPackageAdapter(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Called when a row is tapped, mirroring the file-list click behaviour. */
    public interface OnPackageClickListener {
        void onPackageClick(InstallPackage pkg);
    }

    public void setOnPackageClickListener(OnPackageClickListener listener) {
        this.clickListener = listener;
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
        row.setMinimumHeight(UiButtons.dp(ctx, 64));
        row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPaddingRelative(gutter, UiButtons.dp(ctx, 8), gutter, UiButtons.dp(ctx, 8));
        TypedValue bg = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true)) {
            row.setBackgroundResource(bg.resourceId);
        }
        row.setClickable(true);
        row.setFocusable(true);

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
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.setMarginStart(UiButtons.dp(ctx, 8));
        row.addView(formatBadge, badgeParams);

        ImageView chevron = new ImageView(ctx);
        chevron.setImageResource(R.drawable.chevron_right_24px);
        chevron.setColorFilter(onSurfaceVariant);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int chevronSize = UiButtons.dp(ctx, 18);
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(chevronSize, chevronSize);
        chevronParams.setMarginStart(UiButtons.dp(ctx, 4));
        row.addView(chevron, chevronParams);

        row.setTag(new RowViews(icon, name, path, formatBadge));
        return row;
    }

    static final class RowViews {
        final ImageView icon;
        final TextView name;
        final TextView path;
        final TextView format;

        RowViews(ImageView icon, TextView name, TextView path, TextView format) {
            this.icon = icon;
            this.name = name;
            this.path = path;
            this.format = format;
        }
    }

    final class ViewHolder extends RecyclerView.ViewHolder {
        ViewHolder(View itemView) {
            super(itemView);
        }

        void bind(InstallPackage pkg) {
            RowViews views = (RowViews) itemView.getTag();
            String size = Formatter.formatFileSize(itemView.getContext(), pkg.size);
            views.name.setText(pkg.name);
            views.format.setText(pkg.formatLabel());
            views.icon.setColorFilter(null);
            views.icon.setImageResource(R.drawable.apk_document_24px);
            itemView.setContentDescription(pkg.name + ", " + pkg.formatLabel() + ", " + size);

            // Tag the recycled views with the cache key so late async results
            // are dropped if the row has been reused for a different package.
            String key = cacheKey(pkg);
            views.icon.setTag(key);
            views.path.setTag(key);
            applySubtitle(views.path, pkg, size, labelCache.get(key));
            loadIconAsync(pkg, views.icon, key);
            loadLabelAsync(pkg, views.path, size, key);

            itemView.setOnClickListener(v -> {
                if (clickListener != null) clickListener.onPackageClick(pkg);
            });
        }
    }

    private static void applySubtitle(TextView path, InstallPackage pkg, String size, String label) {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(label)) sb.append(label).append("  •  ");
        sb.append(size).append("  •  ").append(pkg.path);
        path.setText(sb.toString());
    }

    private static String cacheKey(InstallPackage pkg) {
        return pkg.path + "|" + pkg.lastModified + "|" + pkg.size;
    }

    private void loadIconAsync(InstallPackage pkg, ImageView iconView, String key) {
        Drawable cached = iconCache.get(key);
        if (cached != null) {
            iconView.setImageDrawable(cached);
            return;
        }
        synchronized (iconLoads) {
            if (!iconLoads.add(key)) return;
        }
        AppExecutors.io().execute(() -> {
            Drawable icon = null;
            try {
                icon = ApkIconHelper.getApkIcon(context, pkg.path);
            } catch (Exception ignored) {
            }
            final Drawable result = icon;
            MAIN.post(() -> {
                synchronized (iconLoads) {
                    iconLoads.remove(key);
                }
                if (!key.equals(iconView.getTag()) || result == null) return;
                iconCache.put(key, result);
                iconView.setImageDrawable(result);
            });
        });
    }

    private void loadLabelAsync(InstallPackage pkg, TextView pathView, String size, String key) {
        String cached = labelCache.get(key);
        if (cached != null) {
            applySubtitle(pathView, pkg, size, cached);
            return;
        }
        // Only plain/embedded APKs expose a manifest; containers are left with
        // the file-name subtitle, matching the file browser's behaviour.
        if (!ApkIconHelper.isApkLikeFile(pkg.name) || pkg.format == InstallPackage.Format.AAB) return;
        synchronized (labelLoads) {
            if (!labelLoads.add(key)) return;
        }
        AppExecutors.io().execute(() -> {
            String label = null;
            try {
                PackageInfo pi = ApkInfoUtil.getPackageInfo(context, pkg.file);
                if (pi != null && pi.applicationInfo != null) {
                    CharSequence l = pi.applicationInfo.loadLabel(context.getPackageManager());
                    if (!TextUtils.isEmpty(l)) label = l.toString();
                }
            } catch (Exception ignored) {
            }
            final String result = label;
            MAIN.post(() -> {
                synchronized (labelLoads) {
                    labelLoads.remove(key);
                }
                if (!key.equals(pathView.getTag()) || TextUtils.isEmpty(result)) return;
                labelCache.put(key, result);
                applySubtitle(pathView, pkg, size, result);
            });
        });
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
