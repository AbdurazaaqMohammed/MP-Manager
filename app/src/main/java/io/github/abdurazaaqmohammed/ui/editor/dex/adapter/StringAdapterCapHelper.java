package io.github.abdurazaaqmohammed.ui.editor.dex.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.StringFilterRules;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

/**
 * Static view creation and row binding helpers for {@link StringAdapter}.
 */
public final class StringAdapterCapHelper {

    private static final int MAX_PREVIEW_CHARS = 240;

    private StringAdapterCapHelper() {
    }

    public static StringAdapter.ViewHolder createViewHolder(ViewGroup parent, int viewType, int viewTypeHeader) {
        if (viewType == viewTypeHeader) {
            TextView header = new TextView(parent.getContext());
            int padH = Math.round(16 * parent.getResources().getDisplayMetrics().density);
            int padV = Math.round(6 * parent.getResources().getDisplayMetrics().density);
            header.setPadding(padH, padV, padH, padV);
            header.setTextSize(12f);
            header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
            header.setSingleLine(true);
            header.setEllipsize(android.text.TextUtils.TruncateAt.START);
            header.setTextColor(MaterialColors.getColor(parent.getContext(),
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF616161));
            header.setBackgroundColor(MaterialColors.getColor(parent.getContext(),
                    com.google.android.material.R.attr.colorSurfaceContainerHighest, 0x1A000000));
            header.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AppFont.applyTo(header);
            return new StringAdapter.ViewHolder(header, true);
        }
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_string_translation, parent, false);
        return new StringAdapter.ViewHolder(view, false);
    }

    public static void bindItem(StringAdapter.ViewHolder holder, String original,
            Map<String, String> modifiedStrings, Map<String, String> baselineTranslations,
            boolean countEmptyAsTranslated, int colorNormal, boolean selectionMode,
            BooleanSupplier selectionModeSupplier, int selectionHighlightColor, Set<String> selected,
            StringAdapter.OnStringClickListener listener,
            Supplier<StringAdapter.OnStringLongClickListener> longClickListenerSupplier,
            Consumer<String> toggleAction, Function<View, Integer> modifiedColorResolver,
            Function<View, Integer> hintColorResolver) {
        final boolean hasPending = modifiedStrings.containsKey(original);
        final String pending = hasPending ? modifiedStrings.get(original) : baselineTranslations.get(original);

        holder.original.setText(StringFilterRules.defaultInstance.formatPreview(original, MAX_PREVIEW_CHARS));
        if (pending != null && (!pending.isEmpty() || (hasPending && countEmptyAsTranslated))) {
            holder.translation.setText(StringFilterRules.defaultInstance.formatPreview(pending, MAX_PREVIEW_CHARS));
            holder.translation.setTextColor(hasPending
                    ? modifiedColorResolver.apply(holder.itemView) : colorNormal);
        } else {
            holder.translation.setText("—");
            holder.translation.setTextColor(hintColorResolver.apply(holder.itemView));
        }

        if (selectionMode) {
            holder.itemView.setBackgroundColor(selected.contains(original)
                    ? selectionHighlightColor : Color.TRANSPARENT);
        } else {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
        }

        holder.itemView.setOnClickListener(v -> {
            if (selectionModeSupplier.getAsBoolean()) {
                Haptics.perform(v, Haptics.Event.SELECTION);
                toggleAction.accept(original);
            } else if (listener != null) {
                listener.onStringClick(original);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            StringAdapter.OnStringLongClickListener longClickListener = longClickListenerSupplier.get();
            if (longClickListener != null) {
                Haptics.perform(v, Haptics.Event.LONG_PRESS);
                longClickListener.onStringLongClick(original);
                return true;
            }
            return false;
        });
    }

    public static boolean selectRange(List<String> displayedStrings, Set<String> selected,
                                      String fromOriginal, String toOriginal) {
        if (displayedStrings == null || fromOriginal == null || toOriginal == null) return false;
        int fromIdx = displayedStrings.indexOf(fromOriginal);
        int toIdx = displayedStrings.indexOf(toOriginal);
        if (fromIdx < 0 || toIdx < 0) return false;
        int start = Math.min(fromIdx, toIdx);
        int end = Math.max(fromIdx, toIdx);
        for (int i = start; i <= end; i++) {
            selected.add(displayedStrings.get(i));
        }
        return true;
    }
}
