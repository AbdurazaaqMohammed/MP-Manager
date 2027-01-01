package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;
import io.github.abdurazaaqmohammed.util.misc.ColorUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter.EntryType;
import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter.SidebarEntry;
import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter.ViewHolder;

/** Row render and bind engine extracted from {@link SidebarAdapter}. */
final class SidebarRenderOps {

    private SidebarRenderOps() {
    }

    static void onBindViewHolder(SidebarAdapter a, ViewHolder holder, int position) {
        SidebarEntry entry = a.getEntry(position);
        if (entry == null) return;
        int type = holder.viewType;
        if (type == 0) {
            holder.itemView.setElevation(0f);
            boolean headerHidden = a.isHidden(entry);
            holder.itemView.setAlpha(headerHidden ? 0.6f : 1f);
            holder.headerTitle.setAlpha(headerHidden ? 0.45f : 1f);
            MarqueeTextHelper.setTextPreservingMarquee(holder.headerTitle, entry.label(), a.marqueeActive);
            holder.headerDragHandle.setVisibility(View.GONE);
            holder.headerDragHandle.setOnTouchListener(null);
            holder.headerToggle.setVisibility(a.organizeMode ? View.GONE : View.VISIBLE);
            boolean groupCollapsed = !a.organizeMode && Boolean.TRUE.equals(a.collapsed.get(entry.section()));
            Drawable d = ResourcesCompat.getDrawable(a.context.getResources(),
                    groupCollapsed ? R.drawable.arrow_drop_up_24px : R.drawable.arrow_drop_down_24px, null);
            if (d != null) holder.headerToggle.setImageDrawable(d.mutate());
            holder.headerToggle.setContentDescription(a.context.getString(
                    groupCollapsed ? R.string.sidebar_expand : R.string.sidebar_collapse));
            ((View) holder.headerToggle.getParent()).setOnClickListener(v -> {
                if (a.callbacks != null) a.callbacks.onHeaderToggle(entry);
            });
            if ("storage".equals(entry.section()) && !a.organizeMode && a.callbacks != null) {
                holder.itemView.setOnLongClickListener(v -> {
                    a.callbacks.onStorageHeaderLongPressed(v);
                    return true;
                });
            } else {
                holder.itemView.setOnLongClickListener(null);
            }
            holder.headerToggle.animate().cancel();
            holder.headerToggle.setRotation(0f);
            if (entry.section().equals(a.animateToggleSection)) {
                a.animateToggleSection = null;
                holder.headerToggle.setAlpha(0.45f);
                holder.headerToggle.setScaleX(0.88f);
                holder.headerToggle.setScaleY(0.88f);
                holder.headerToggle.animate().alpha(headerHidden ? 0.45f : 1f).scaleX(1f).scaleY(1f).setDuration(180L).start();
            } else {
                holder.headerToggle.setAlpha(headerHidden ? 0.45f : 1f);
                holder.headerToggle.setScaleX(1f);
                holder.headerToggle.setScaleY(1f);
            }
            return;
        }
        View view = holder.itemView;
        if (type == 1) {
            StorageUtil.StorageInfo info = entry.storage();
            MarqueeTextHelper.setTextPreservingMarquee(holder.storageName, info.name, a.marqueeActive);
            Drawable glyph = null;
            if (entry.type() == EntryType.PIN) {
                if (entry.file() != null || entry.icon() == R.drawable.folder_24px) {
                    glyph = FileIconSpec.FOLDER.drawable(a.context);
                } else {
                    glyph = ResourcesCompat.getDrawable(a.context.getResources(), entry.icon(), a.context.getTheme());
                    if (glyph != null) {
                        glyph = glyph.mutate();
                        DrawableCompat.setTint(glyph,
                                MaterialColors.getColor(holder.storageName, android.R.attr.colorPrimary));
                    }
                }
                if (glyph != null) {
                    int size = (int) (20 * a.context.getResources().getDisplayMetrics().density + 0.5f);
                    glyph.setBounds(0, 0, size, size);
                }
            }
            holder.storageName.setCompoundDrawablesRelative(glyph, null, null, null);
            holder.storageName.setCompoundDrawablePadding((int) (8 * a.context.getResources().getDisplayMetrics().density));
            boolean known = info.totalBytes >= 0 && info.usedBytes >= 0 && info.freeBytes >= 0;
            ((View) holder.storageProgress.getParent()).setVisibility(known ? View.VISIBLE : View.GONE);
            holder.storageUsedPercent.setText(a.context.getString(R.string.usedpt, info.usedPercent()));
            if (known) {
                holder.storageFreeSpace.setVisibility(View.VISIBLE);
                holder.storageFreeSpace.setText(a.context.getString(R.string.used,
                        FileSize.getHumanReadableFileSize(info.usedBytes), FileSize.getHumanReadableFileSize(info.freeBytes)));
            } else {
                if (info.freeBytes >= 0) {
                    holder.storageFreeSpace.setVisibility(View.VISIBLE);
                    holder.storageFreeSpace.setText(a.context.getString(
                            R.string.network_storage_free, FileSize.getHumanReadableFileSize(info.freeBytes)));
                } else if (TextUtils.isEmpty(info.description)) {
                    holder.storageFreeSpace.setVisibility(View.GONE);
                } else {
                    holder.storageFreeSpace.setVisibility(View.VISIBLE);
                    holder.storageFreeSpace.setText(info.description);
                }
            }
            holder.storageProgress.setProgress(info.usedPercent());
            view.setOnClickListener(v -> {
                if (a.callbacks != null) a.callbacks.onEntryClicked(entry, v);
            });
            view.setOnLongClickListener(v -> {
                if (a.callbacks == null) return false;
                if (entry.type() == EntryType.PIN) a.callbacks.onEntryLongPressed(entry, v);
                else a.callbacks.onEntryStorageLongPressed(entry, v);
                return true;
            });
            return;
        }
        boolean hidden = a.isHidden(entry);
        boolean isPinFolder = entry.type() == EntryType.PIN && (entry.file() != null || entry.icon() == R.drawable.folder_24px);
        boolean useFileArt = !hidden && ((entry.type() == EntryType.BOOKMARK && entry.file() != null) || isPinFolder);
        if (useFileArt) {
            ImageViewCompat.setImageTintList(holder.optionIcon, null);
            FileIconSpec spec = isPinFolder
                    ? FileIconSpec.FOLDER
                    : FileIconSpec.forPath(entry.file().getPath(), !entry.file().isFile());
            holder.optionIcon.setImageDrawable(spec.drawable(a.context));
        } else {
            holder.optionIcon.setImageResource(hidden ? R.drawable.visibility_off_24px : entry.icon());
        }
        holder.optionIcon.setEnabled(!hidden);
        holder.optionIcon.setAlpha(hidden ? 0.55f : 1f);
        MarqueeTextHelper.setTextPreservingMarquee(holder.optionText, entry.label(), a.marqueeActive);
        holder.optionText.setEnabled(!hidden);
        holder.optionText.setAlpha(hidden ? 0.55f : 1f);
        view.setAlpha(hidden ? 0.7f : 1f);
        view.setTranslationY(0f);
        view.setElevation(0f);
        holder.optionDragHandle.setVisibility(View.GONE);
        holder.optionDragHandle.setOnTouchListener(null);
        holder.optionHideButton.setVisibility(View.GONE);
        holder.optionHideButton.setOnClickListener(null);
        if (!useFileArt) {
            TypedValue value = new TypedValue();
            Resources.Theme theme = a.context.getTheme();
            theme.resolveAttribute(android.R.attr.colorPrimary, value, true);
            ImageViewCompat.setImageTintList(holder.optionIcon, ColorStateList.valueOf(value.data));
            Drawable drawable = holder.optionIcon.getDrawable();
            if (drawable != null) {
                drawable = drawable.mutate();
                ColorUtil.changeImageColor(drawable, value.data);
                holder.optionIcon.setImageDrawable(drawable);
            }
        }
        view.setOnClickListener(v -> {
            if (a.callbacks != null) a.callbacks.onEntryClicked(entry, v);
        });
        view.setOnLongClickListener(v -> {
            if (a.callbacks != null) a.callbacks.onEntryLongPressed(entry, v);
            return true;
        });
        int surfaceColor = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.TRANSPARENT);
        if (view instanceof MaterialCardView card) card.setCardBackgroundColor(surfaceColor);
    }
}
