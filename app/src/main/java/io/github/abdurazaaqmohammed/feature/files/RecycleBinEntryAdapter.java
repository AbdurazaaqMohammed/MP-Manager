package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;

/**
 * Shared Material 3 card adapter for Recycle Bin entries in both the full-screen page and floating dialog.
 */
public final class RecycleBinEntryAdapter extends RecyclerView.Adapter<RecycleBinEntryAdapter.Holder> {

    public interface Callback {
        void onEntryClick(RecycleBin.Entry entry, String key);

        void onEntryLongClick(RecycleBin.Entry entry, String key);
    }

    private final Context context;
    private final List<RecycleBin.Entry> entries;
    private final Set<String> selectedPaths;
    private final SimpleDateFormat dateFormat;
    @AttrRes
    private final int unselectedCardBgAttr;
    private final Callback callback;

    public RecycleBinEntryAdapter(
            Context context,
            List<RecycleBin.Entry> entries,
            Set<String> selectedPaths,
            SimpleDateFormat dateFormat,
            @AttrRes int unselectedCardBgAttr,
            Callback callback) {
        this.context = context;
        this.entries = entries;
        this.selectedPaths = selectedPaths;
        this.dateFormat = dateFormat;
        this.unselectedCardBgAttr = unselectedCardBgAttr;
        this.callback = callback;
    }

    public static String entryKey(RecycleBin.Entry entry) {
        return entry.file != null ? entry.file.getAbsolutePath() : entry.displayName();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(UiButtons.dp(context, 16));
        card.setCardElevation(0f);
        card.setClickable(true);
        card.setFocusable(true);
        RecyclerView.LayoutParams cardLp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = UiButtons.dp(context, 8);
        card.setLayoutParams(cardLp);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiButtons.dp(context, 14);
        int padV = UiButtons.dp(context, 12);
        row.setPaddingRelative(padH, padV, padH, padV);

        MaterialCheckBox checkBox = new MaterialCheckBox(context);
        checkBox.setClickable(false);
        checkBox.setFocusable(false);
        checkBox.setDuplicateParentStateEnabled(false);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbLp.setMarginEnd(UiButtons.dp(context, 8));
        row.addView(checkBox, cbLp);

        int iconSize = UiButtons.dp(context, 36);
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(UiButtons.dp(context, 12));
        row.addView(icon, iconLp);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);

        FileNameTextView title = new FileNameTextView(context);
        TextViewCompat.setTextAppearance(
                title, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        AppFont.applyTo(title);
        textCol.addView(title);

        TextView origin = new TextView(context);
        TextViewCompat.setTextAppearance(origin, R.style.TextAppearance_MPManager_BodySmall);
        origin.setSingleLine(true);
        origin.setEllipsize(TextUtils.TruncateAt.START);
        origin.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams originLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        originLp.topMargin = UiButtons.dp(context, 2);
        AppFont.applyTo(origin);
        textCol.addView(origin, originLp);

        TextView meta = new TextView(context);
        TextViewCompat.setTextAppearance(meta, R.style.TextAppearance_MPManager_BodySmall);
        meta.setSingleLine(true);
        meta.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = UiButtons.dp(context, 2);
        AppFont.applyTo(meta);
        textCol.addView(meta, metaLp);

        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new Holder(card, checkBox, icon, title, origin, meta);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        RecycleBin.Entry entry = entries.get(position);
        String key = entryKey(entry);
        boolean selectionMode = !selectedPaths.isEmpty();
        boolean selected = selectedPaths.contains(key);

        int onSurface = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int cardBg = MaterialColors.getColor(context,
                selected ? com.google.android.material.R.attr.colorSecondaryContainer : unselectedCardBgAttr,
                Color.TRANSPARENT);
        int primary = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, onSurface);
        int onSurfaceVariant = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface);
        int errorColor = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorError, onSurface);

        holder.card.setCardBackgroundColor(cardBg);
        holder.card.setStrokeWidth(selected ? UiButtons.dp(context, 2) : 0);
        holder.card.setStrokeColor(primary);

        holder.checkBox.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        holder.checkBox.setChecked(selected);

        holder.icon.setImageDrawable(FileIconSpec.drawableForPath(
                context, entry.displayName(), entry.file != null && entry.file.isDirectory(), 0));

        FileNameTextView.setFileName(
                holder.title,
                entry.displayName(),
                entry.file != null && entry.file.isDirectory());
        holder.title.setTextColor(onSurface);

        if (entry.originPath != null && !entry.originPath.isEmpty()) {
            holder.origin.setVisibility(View.VISIBLE);
            holder.origin.setText(entry.originPath);
            holder.origin.setTextColor(onSurfaceVariant);
        } else {
            holder.origin.setVisibility(View.GONE);
        }

        String modStr = dateFormat.format(new Date(entry.lastModified));
        String delStr = dateFormat.format(new Date(entry.deletedAt));
        SpannableStringBuilder metaBuilder = new SpannableStringBuilder();
        metaBuilder.append(modStr);
        metaBuilder.setSpan(new ForegroundColorSpan(onSurfaceVariant),
                0, metaBuilder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        metaBuilder.append(" · ");
        int delStart = metaBuilder.length();
        metaBuilder.append(delStr);
        metaBuilder.setSpan(new ForegroundColorSpan(errorColor),
                delStart, metaBuilder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        holder.meta.setText(metaBuilder);

        holder.card.setOnClickListener(v -> callback.onEntryClick(entry, key));
        holder.card.setOnLongClickListener(v -> {
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            callback.onEntryLongClick(entry, key);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final MaterialCardView card;
        final MaterialCheckBox checkBox;
        final ImageView icon;
        final TextView title;
        final TextView origin;
        final TextView meta;

        Holder(MaterialCardView card, MaterialCheckBox checkBox, ImageView icon,
               TextView title, TextView origin, TextView meta) {
            super(card);
            this.card = card;
            this.checkBox = checkBox;
            this.icon = icon;
            this.title = title;
            this.origin = origin;
            this.meta = meta;
        }
    }
}
