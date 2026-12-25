package io.github.abdurazaaqmohammed.re.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight rows for the reverse-engineering screens. One view type, built
 * programmatically so the module follows the existing Material styling without
 * adding layout resources for every list.
 */
public final class NativeReRowAdapter extends RecyclerView.Adapter<NativeReRowAdapter.Holder> {

    public static final class Row {
        public final String title;
        public final String subtitle;
        public final String tag;
        public final int tagColor;
        public final boolean mono;
        public final Runnable onClick;
        public final String copyText;

        public Row(String title, String subtitle, String tag, int tagColor,
                   boolean mono, Runnable onClick, String copyText) {
            this.title = title == null ? "" : title;
            this.subtitle = subtitle;
            this.tag = tag;
            this.tagColor = tagColor;
            this.mono = mono;
            this.onClick = onClick;
            this.copyText = copyText;
        }
    }

    private final Context context;
    private final int titleColor;
    private final int subtitleColor;
    private final float density;
    private final List<Row> all = new ArrayList<>();
    private final List<Row> shown = new ArrayList<>();
    private String query = "";

    public NativeReRowAdapter(Context context, int titleColor, int subtitleColor) {
        this.context = context;
        this.titleColor = titleColor;
        this.subtitleColor = subtitleColor;
        this.density = context.getResources().getDisplayMetrics().density;
    }

    public void setRows(List<Row> rows) {
        all.clear();
        if (rows != null) all.addAll(rows);
        applyFilter();
    }

    public void filter(String text) {
        query = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }

    private void applyFilter() {
        shown.clear();
        if (query.isEmpty()) {
            shown.addAll(all);
        } else {
            for (Row row : all) {
                if (row.title.toLowerCase(Locale.ROOT).contains(query)
                        || (row.subtitle != null && row.subtitle.toLowerCase(Locale.ROOT).contains(query))
                        || (row.tag != null && row.tag.toLowerCase(Locale.ROOT).contains(query))) {
                    shown.add(row);
                }
            }
        }
        notifyDataSetChanged();
    }

    public int totalCount() {
        return all.size();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setMinimumHeight(dp(48));
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(dp(14), dp(9), dp(14), dp(9));
        root.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TypedValue selectable = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
        if (selectable.resourceId != 0) root.setBackgroundResource(selectable.resourceId);

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(context);
        title.setId(android.R.id.text1);
        title.setTextColor(titleColor);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        top.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tag = new TextView(context);
        tag.setId(android.R.id.text2);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tag.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF));
        tag.setPadding(dp(7), dp(2), dp(7), dp(2));
        tag.setVisibility(View.GONE);
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagLp.setMarginStart(dp(8));
        top.addView(tag, tagLp);

        TextView subtitle = new TextView(context);
        subtitle.setId(android.R.id.summary);
        subtitle.setTextColor(subtitleColor);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        AppFont.applyTo(subtitle);
        subtitle.setPadding(0, dp(3), 0, 0);
        root.addView(subtitle);

        return new Holder(root, title, tag, subtitle);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = shown.get(position);
        holder.title.setText(row.title);
        holder.title.setTypeface(row.mono ? Typeface.MONOSPACE : Typeface.DEFAULT);
        // Recycled holders switch mono per row, so the app font must follow
        // the mono branch on every bind; mono (data) rows keep MONOSPACE.
        if (!row.mono) AppFont.applyTo(holder.title);
        if (TextUtils.isEmpty(row.subtitle)) {
            holder.subtitle.setVisibility(View.GONE);
        } else {
            holder.subtitle.setVisibility(View.VISIBLE);
            holder.subtitle.setText(row.subtitle);
        }
        if (TextUtils.isEmpty(row.tag)) {
            holder.tag.setVisibility(View.GONE);
        } else {
            holder.tag.setVisibility(View.VISIBLE);
            holder.tag.setText(row.tag);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(row.tagColor);
            bg.setCornerRadius(dp(5));
            holder.tag.setBackground(bg);
        }
        holder.itemView.setOnClickListener(v -> {
            if (row.onClick != null) {
                row.onClick.run();
            } else if (!TextUtils.isEmpty(row.copyText)) {
                copy(row.copyText);
            }
        });
    }

    private void copy(String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("MP Manager", text));
            feedback(R.string.copied);
        }
    }

    // Hosts pass their activity as the adapter context; route through
    // MpFeedback anchored at its bottom bar when present, keeping the
    // Toast fallback for non-activity contexts.
    private void feedback(@androidx.annotation.StringRes int messageRes) {
        Activity activity = asActivity(context);
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            MpFeedback.show(activity, activity.getString(messageRes),
                    activity.findViewById(R.id.bottomBar));
        } else {
            android.widget.Toast.makeText(context, messageRes, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private static Activity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    @Override
    public int getItemCount() {
        return shown.size();
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView tag;
        final TextView subtitle;

        Holder(LinearLayout root, TextView title, TextView tag, TextView subtitle) {
            super(root);
            this.title = title;
            this.tag = tag;
            this.subtitle = subtitle;
        }
    }
}
