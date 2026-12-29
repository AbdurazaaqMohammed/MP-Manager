package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;


/** The same row metrics for local, provider and network listings. */
public final class FileRowStyle {
    private final Context context;
    private float nameSize;
    private int maxLines;
    private int iconPx;
    private int rowPaddingV;
    private int rowMinHeight;

    public FileRowStyle(Context context) {
        this.context = context;
        reload();
    }

    /** Refreshes row scale, icon size, spacing, and line limit after settings changes. */
    public void reload() {
        UiPrefsPort prefs = ServiceLocator.get().uiPrefs();
        int scale = prefs.scale();
        nameSize = prefs.nameSize(scale);
        maxLines = prefs.maxLines();
        iconPx = prefs.iconDp(scale);
        rowPaddingV = prefs.rowPaddingVerticalPx(scale);
        rowMinHeight = prefs.rowMinHeightPx(scale);
    }

    public void apply(TextView name, ImageView icon) {
        apply(null, name, icon);
    }

    public void apply(@Nullable View row, TextView name, ImageView icon) {
        if (row != null) {
            if (row.getPaddingTop() != rowPaddingV || row.getPaddingBottom() != rowPaddingV) {
                row.setPaddingRelative(row.getPaddingStart(), rowPaddingV, row.getPaddingEnd(), rowPaddingV);
            }
            if (row.getMinimumHeight() != rowMinHeight) {
                row.setMinimumHeight(rowMinHeight);
            }
        }
        float px = nameSize * name.getResources().getDisplayMetrics().scaledDensity;
        if (Math.abs(name.getTextSize() - px) > 0.5f) name.setTextSize(nameSize);
        if (name.getMaxLines() != maxLines) name.setMaxLines(maxLines);
        if (name.getEllipsize() != TextUtils.TruncateAt.END) name.setEllipsize(TextUtils.TruncateAt.END);
        ViewGroup.LayoutParams params = icon.getLayoutParams();
        if (params != null && (params.width != iconPx || params.height != iconPx)) {
            params.width = params.height = iconPx;
            icon.setLayoutParams(params);
        }
    }
}
