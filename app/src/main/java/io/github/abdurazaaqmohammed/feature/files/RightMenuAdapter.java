package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.files.RightMenuOrder;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.util.misc.ColorUtil;

/**
 * Right (more-options) drawer adapter matching {@link SidebarAdapter}'s Material 3
 * card capsules, collapsible sections, DiffUtil animations, inline drag-and-drop
 * organize mode, and drawer-scoped horizontal marquee.
 */
public class RightMenuAdapter extends RecyclerView.Adapter<RightMenuAdapter.ViewHolder> {

    public enum EntryType {
        MEDIA, HEADER, ITEM, MINIMIZED_ITEM
    }

    public record RightEntry(EntryType type, String section, String id, String label, int icon,
                             boolean checkbox, boolean checked,
                             @Nullable MinimizedEditors.Item minimizedItem) {
    }

    private record EntrySnapshot(EntryType type, String section, String id, String label, int icon,
                                 boolean collapsed, boolean organize, boolean hidden,
                                 boolean checkbox, boolean checked, boolean animate) {
    }

    public interface Callbacks {
        void onItemClicked(RightEntry entry, View view);

        void onCheckboxChanged(RightEntry entry, boolean checked);

        void onMinimizedClicked(MinimizedEditors.Item item);

        void onMinimizedClosed(MinimizedEditors.Item item);

        void onHeaderToggle(RightEntry entry);

        void onDragHandleTouched(RightEntry entry, RecyclerView.ViewHolder holder);

        void onHideRequested(RightEntry entry);
    }

    private final Context context;
    private final Callbacks callbacks;

    private final List<RightEntry> entries = new ArrayList<>();
    private List<EntrySnapshot> lastSnapshots = new ArrayList<>();
    private final List<String> sectionOrder = new ArrayList<>();
    private final List<String> itemOrder = new ArrayList<>();
    private final Set<String> hiddenIds = new HashSet<>();
    private final Map<String, Boolean> collapsed = new LinkedHashMap<>();

    private boolean organizeMode;
    private boolean marqueeActive;
    private boolean hideSectionHeaders;
    private String animateToggleSection;

    private boolean hasMedia;
    private String mediaTitle;
    private boolean hasSearchResults;
    private boolean inSearchMode;
    private boolean showMinimizedInRight;
    private boolean individualMinimized;
    private final List<MinimizedEditors.Item> minimizedItems = new ArrayList<>();
    private boolean showSystemHidden;
    private boolean showManualHidden;

    public RightMenuAdapter(Context context, Callbacks callbacks) {
        this.context = context;
        this.callbacks = callbacks;
    }

    public void setData(List<String> sections,
                        List<String> order,
                        Set<String> hidden,
                        Set<String> collapsedSections,
                        boolean hasMedia,
                        @Nullable String mediaTitle,
                        boolean hasSearchResults,
                        boolean inSearchMode,
                        boolean showMinimizedInRight,
                        boolean individualMinimized,
                        @Nullable List<MinimizedEditors.Item> minimized,
                        boolean showSystemHidden,
                        boolean showManualHidden,
                        boolean hideSectionHeaders) {
        sectionOrder.clear();
        if (sections != null) sectionOrder.addAll(sections);
        for (String s : RightMenuOrder.DEFAULT_SECTION_ORDER) {
            if (!sectionOrder.contains(s)) sectionOrder.add(s);
        }
        itemOrder.clear();
        if (order != null) itemOrder.addAll(order);
        for (String id : RightMenuOrder.DEFAULT_ORDER) {
            if (!itemOrder.contains(id)) itemOrder.add(id);
        }
        hiddenIds.clear();
        if (hidden != null) hiddenIds.addAll(hidden);
        collapsed.clear();
        if (collapsedSections != null) {
            for (String s : collapsedSections) collapsed.put(s, true);
        }
        this.hasMedia = hasMedia;
        this.mediaTitle = mediaTitle;
        this.hasSearchResults = hasSearchResults;
        this.inSearchMode = inSearchMode;
        this.showMinimizedInRight = showMinimizedInRight;
        this.individualMinimized = individualMinimized;
        minimizedItems.clear();
        if (minimized != null) minimizedItems.addAll(minimized);
        this.showSystemHidden = showSystemHidden;
        this.showManualHidden = showManualHidden;
        this.hideSectionHeaders = hideSectionHeaders;
        rebuild();
    }

    public void setOrganizeMode(boolean enabled) {
        if (this.organizeMode == enabled) return;
        this.organizeMode = enabled;
        rebuild();
    }

    public boolean isOrganizeMode() {
        return organizeMode;
    }

    public void updateCheckboxValue(String id, boolean checked) {
        if (RightMenuOrder.SHOW_SYSTEM_HIDDEN.equals(id)) {
            this.showSystemHidden = checked;
        } else if (RightMenuOrder.SHOW_MANUAL_HIDDEN.equals(id)) {
            this.showManualHidden = checked;
        }
        for (int i = 0; i < entries.size(); i++) {
            RightEntry e = entries.get(i);
            if (e.type == EntryType.ITEM && Objects.equals(e.id, id)) {
                entries.set(i, new RightEntry(e.type, e.section, e.id, e.label, e.icon,
                        e.checkbox, checked, e.minimizedItem));
                break;
            }
        }
        lastSnapshots = captureSnapshots();
    }

    public void setCollapsed(String section, boolean value) {
        if (value) collapsed.put(section, true);
        else collapsed.remove(section);
        animateToggleSection = section;
        rebuild();
    }

    public boolean isCollapsed(String section) {
        return Boolean.TRUE.equals(collapsed.get(section));
    }

    public Set<String> getCollapsedSections() {
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, Boolean> e : collapsed.entrySet()) {
            if (Boolean.TRUE.equals(e.getValue())) out.add(e.getKey());
        }
        return out;
    }

    public void toggleHidden(String id) {
        if (id == null) return;
        if (hiddenIds.contains(id)) hiddenIds.remove(id);
        else hiddenIds.add(id);
        rebuild();
    }

    public boolean isHidden(RightEntry entry) {
        return entry != null
                && (entry.type == EntryType.ITEM || entry.type == EntryType.HEADER)
                && hiddenIds.contains(entry.id);
    }

    public Set<String> getHiddenIds() {
        return new HashSet<>(hiddenIds);
    }

    public List<String> getSectionOrder() {
        return new ArrayList<>(sectionOrder);
    }

    public List<String> getItemOrder() {
        return new ArrayList<>(itemOrder);
    }

    public RightEntry getEntry(int position) {
        return position >= 0 && position < entries.size() ? entries.get(position) : null;
    }

    public void setMarqueeActive(boolean active, @Nullable RecyclerView list) {
        if (this.marqueeActive == active && list == null) return;
        this.marqueeActive = active;
        if (list != null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                RecyclerView.ViewHolder vh = list.getChildViewHolder(list.getChildAt(i));
                if (vh instanceof ViewHolder rh) {
                    applyMarquee(rh, active);
                }
            }
        }
    }

    private static void applyMarquee(@NonNull ViewHolder holder, boolean active) {
        MarqueeTextHelper.setActive(holder.headerTitle, active);
        MarqueeTextHelper.setActive(holder.optionText, active);
    }

    private void rebuild() {
        boolean showHeaders = organizeMode || !hideSectionHeaders;
        entries.clear();
        if (!organizeMode && hasMedia) {
            String title = (mediaTitle != null && !mediaTitle.isEmpty())
                    ? mediaTitle
                    : context.getString(R.string.media_player);
            entries.add(new RightEntry(EntryType.MEDIA, "", "__media__", title,
                    R.drawable.music_24px, false, false, null));
        }

        for (String section : sectionOrder) {
            String headerId = "header:" + section;
            boolean headerHidden = hiddenIds.contains(headerId);
            if (!organizeMode && headerHidden) continue;
            List<RightEntry> sectionItems = buildSectionEntries(section);
            if (!organizeMode && sectionItems.isEmpty()) continue;
            if (showHeaders) {
                entries.add(new RightEntry(EntryType.HEADER, section, headerId,
                        RightMenuOrder.sectionLabelFor(context, section), 0, false, false, null));
            }
            if (!showHeaders || organizeMode || !isCollapsed(section)) {
                entries.addAll(sectionItems);
            }
        }
        dispatchEntriesDiff();
    }

    private List<RightEntry> buildSectionEntries(String section) {
        List<RightEntry> out = new ArrayList<>();
        for (String id : itemOrder) {
            if (RightMenuOrder.PREFERENCES.equals(id)) continue;
            if (!section.equals(RightMenuOrder.sectionFor(id))) continue;
            if (!organizeMode && hiddenIds.contains(id)) continue;

            if (RightMenuOrder.SEARCH_RESULTS.equals(id)) {
                if (!organizeMode && !hasSearchResults) continue;
                out.add(new RightEntry(EntryType.ITEM, section, id,
                        RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                        false, false, null));
            } else if (RightMenuOrder.CLEAR_SEARCH.equals(id)) {
                if (!organizeMode && !inSearchMode) continue;
                out.add(new RightEntry(EntryType.ITEM, section, id,
                        RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                        false, false, null));
            } else if (RightMenuOrder.MINIMIZED_PROCESSES.equals(id)) {
                if (organizeMode) {
                    out.add(new RightEntry(EntryType.ITEM, section, id,
                            RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                            false, false, null));
                } else if (showMinimizedInRight && !minimizedItems.isEmpty()) {
                    if (!individualMinimized) {
                        String label = context.getString(R.string.minimized_processes)
                                + " (" + minimizedItems.size() + ")";
                        out.add(new RightEntry(EntryType.ITEM, section, id, label,
                                R.drawable.ic_arrow_up_mt, false, false, null));
                    } else {
                        for (int i = 0; i < minimizedItems.size(); i++) {
                            MinimizedEditors.Item minItem = minimizedItems.get(i);
                            String minId = "min:" + i + ":" + (minItem.title == null ? "" : minItem.title);
                            out.add(new RightEntry(EntryType.MINIMIZED_ITEM, section, minId,
                                    minItem.title, R.drawable.ic_arrow_up_mt,
                                    false, false, minItem));
                        }
                    }
                }
            } else if (RightMenuOrder.SHOW_SYSTEM_HIDDEN.equals(id)) {
                out.add(new RightEntry(EntryType.ITEM, section, id,
                        RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                        true, showSystemHidden, null));
            } else if (RightMenuOrder.SHOW_MANUAL_HIDDEN.equals(id)) {
                out.add(new RightEntry(EntryType.ITEM, section, id,
                        RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                        true, showManualHidden, null));
            } else {
                out.add(new RightEntry(EntryType.ITEM, section, id,
                        RightMenuOrder.labelFor(context, id), RightMenuOrder.iconFor(id),
                        false, false, null));
            }
        }
        return out;
    }

    private List<EntrySnapshot> captureSnapshots() {
        List<EntrySnapshot> out = new ArrayList<>(entries.size());
        for (RightEntry e : entries) {
            boolean isCol = !organizeMode && e.type == EntryType.HEADER && isCollapsed(e.section);
            boolean anim = e.type == EntryType.HEADER && e.section.equals(animateToggleSection);
            out.add(new EntrySnapshot(
                    e.type, e.section, e.id, e.label, e.icon,
                    isCol, organizeMode, isHidden(e),
                    e.checkbox, e.checked, anim));
        }
        return out;
    }

    private void dispatchEntriesDiff() {
        final List<EntrySnapshot> oldList = lastSnapshots;
        final List<EntrySnapshot> newList = captureSnapshots();
        lastSnapshots = newList;
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldList.size();
            }

            @Override
            public int getNewListSize() {
                return newList.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                EntrySnapshot a = oldList.get(oldPos);
                EntrySnapshot b = newList.get(newPos);
                return a.type == b.type && Objects.equals(a.section, b.section) && Objects.equals(a.id, b.id);
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                return oldList.get(oldPos).equals(newList.get(newPos));
            }
        }).dispatchUpdatesTo(this);
    }

    public boolean canDragMove(@Nullable RightEntry dragged, @Nullable RightEntry target) {
        if (!organizeMode || dragged == null || target == null) return false;
        if (dragged.type == EntryType.MEDIA || dragged.type == EntryType.MINIMIZED_ITEM) return false;
        if (dragged.type == EntryType.HEADER) return target.type == EntryType.HEADER;
        return dragged.type == EntryType.ITEM
                && target.type == EntryType.ITEM
                && Objects.equals(dragged.section, target.section);
    }

    public boolean dragMoveEntry(int fromPos, int toPos) {
        if (fromPos < 0 || toPos < 0 || fromPos >= entries.size() || toPos >= entries.size() || fromPos == toPos) {
            return false;
        }
        RightEntry dragged = entries.get(fromPos);
        RightEntry target = entries.get(toPos);
        if (!canDragMove(dragged, target)) return false;

        if (dragged.type == EntryType.HEADER) {
            return dragMoveSectionBlock(dragged.section, target.section);
        }

        int step = fromPos < toPos ? 1 : -1;
        for (int i = fromPos + step; step > 0 ? i <= toPos : i >= toPos; i += step) {
            if (!canDragMove(dragged, entries.get(i))) return false;
        }
        for (int i = fromPos; i != toPos; i += step) {
            RightEntry a = entries.get(i);
            RightEntry b = entries.get(i + step);
            Collections.swap(entries, i, i + step);
            int idxA = itemOrder.indexOf(a.id);
            int idxB = itemOrder.indexOf(b.id);
            if (idxA >= 0 && idxB >= 0) {
                Collections.swap(itemOrder, idxA, idxB);
            }
            notifyItemMoved(i, i + step);
        }
        lastSnapshots = captureSnapshots();
        return true;
    }

    private boolean dragMoveSectionBlock(String sourceSection, String targetSection) {
        if (sourceSection == null || targetSection == null || sourceSection.equals(targetSection)) return false;
        int sIdx = sectionOrder.indexOf(sourceSection);
        int tIdx = sectionOrder.indexOf(targetSection);
        if (sIdx < 0 || tIdx < 0 || sIdx == tIdx) return false;

        int srcStart = -1;
        int srcEnd = -1;
        int dstStart = -1;
        int dstEnd = -1;
        for (int i = 0; i < entries.size(); i++) {
            RightEntry e = entries.get(i);
            if (sourceSection.equals(e.section)) {
                if (srcStart < 0) srcStart = i;
                srcEnd = i;
            } else if (targetSection.equals(e.section)) {
                if (dstStart < 0) dstStart = i;
                dstEnd = i;
            }
        }
        if (srcStart < 0 || dstStart < 0) return false;

        if (srcStart > dstStart) {
            int count = srcEnd - srcStart + 1;
            for (int k = 0; k < count; k++) {
                moveSingleItemWithNotify(srcStart + k, dstStart + k);
            }
        } else {
            int moveUpStart = srcEnd + 1;
            int count = dstEnd - srcEnd;
            for (int k = 0; k < count; k++) {
                moveSingleItemWithNotify(moveUpStart + k, srcStart + k);
            }
        }

        int step = sIdx < tIdx ? 1 : -1;
        for (int i = sIdx; i != tIdx; i += step) {
            Collections.swap(sectionOrder, i, i + step);
        }
        lastSnapshots = captureSnapshots();
        return true;
    }

    private void moveSingleItemWithNotify(int from, int to) {
        if (from == to) return;
        RightEntry moved = entries.remove(from);
        entries.add(to, moved);
        notifyItemMoved(from, to);
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    @Override
    public int getItemViewType(int position) {
        RightEntry entry = getEntry(position);
        return (entry != null && entry.type == EntryType.HEADER) ? 0 : 1;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        View view = inflater.inflate(
                viewType == 0 ? R.layout.item_sidebar_header : R.layout.item_right_menu_option,
                parent, false);
        return new ViewHolder(view, viewType);
    }

    @Override
    public void onViewAttachedToWindow(@NonNull ViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        if (marqueeActive) {
            holder.itemView.post(() -> {
                if (marqueeActive && holder.itemView.isAttachedToWindow()) {
                    applyMarquee(holder, true);
                }
            });
        } else {
            applyMarquee(holder, false);
        }
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull ViewHolder holder) {
        applyMarquee(holder, false);
        super.onViewDetachedFromWindow(holder);
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        applyMarquee(holder, false);
        super.onViewRecycled(holder);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        RightEntry entry = getEntry(position);
        if (entry == null) return;
        holder.itemView.setElevation(0f);
        holder.itemView.setTranslationY(0f);

        if (holder.viewType == 0) {
            boolean headerHidden = isHidden(entry);
            holder.itemView.setAlpha(headerHidden ? 0.6f : 1f);
            holder.headerTitle.setAlpha(headerHidden ? 0.45f : 1f);
            MarqueeTextHelper.setTextPreservingMarquee(holder.headerTitle, entry.label, marqueeActive);
            holder.headerDragHandle.setVisibility(View.GONE);
            holder.headerDragHandle.setOnTouchListener(null);
            holder.headerToggle.setVisibility(organizeMode ? View.GONE : View.VISIBLE);
            boolean groupCollapsed = !organizeMode && isCollapsed(entry.section);
            Drawable d = ResourcesCompat.getDrawable(context.getResources(),
                    groupCollapsed ? R.drawable.arrow_drop_up_24px : R.drawable.arrow_drop_down_24px, null);
            if (d != null) holder.headerToggle.setImageDrawable(d.mutate());
            holder.headerToggle.setContentDescription(context.getString(
                    groupCollapsed ? R.string.sidebar_expand : R.string.sidebar_collapse));
            holder.itemView.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onHeaderToggle(entry);
            });
            holder.headerToggle.animate().cancel();
            holder.headerToggle.setRotation(0f);
            if (entry.section.equals(animateToggleSection)) {
                animateToggleSection = null;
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

        boolean hidden = isHidden(entry);
        holder.optionIcon.setImageResource(hidden ? R.drawable.visibility_off_24px : entry.icon);
        TypedValue primaryValue = new TypedValue();
        Resources.Theme theme = context.getTheme();
        theme.resolveAttribute(android.R.attr.colorPrimary, primaryValue, true);
        ImageViewCompat.setImageTintList(holder.optionIcon, ColorStateList.valueOf(primaryValue.data));
        Drawable drawable = holder.optionIcon.getDrawable();
        if (drawable != null) {
            drawable = drawable.mutate();
            ColorUtil.changeImageColor(drawable, primaryValue.data);
            holder.optionIcon.setImageDrawable(drawable);
        }

        holder.optionIcon.setEnabled(!hidden);
        holder.optionIcon.setAlpha(hidden ? 0.55f : 1f);
        MarqueeTextHelper.setTextPreservingMarquee(holder.optionText, entry.label, marqueeActive);
        holder.optionText.setEnabled(!hidden);
        holder.optionText.setAlpha(hidden ? 0.55f : 1f);
        holder.itemView.setAlpha(hidden ? 0.7f : 1f);

        int surfaceColor = MaterialColors.getColor(
                holder.itemView, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.TRANSPARENT);
        if (holder.itemView instanceof MaterialCardView card) {
            card.setCardBackgroundColor(surfaceColor);
        }

        holder.checkbox.setOnCheckedChangeListener(null);
        if (organizeMode && entry.type == EntryType.ITEM) {
            holder.checkbox.setVisibility(View.GONE);
            holder.closeButton.setVisibility(View.GONE);
            holder.hideButton.setVisibility(View.GONE);
            holder.hideButton.setOnClickListener(null);
            holder.dragHandle.setVisibility(View.GONE);
            holder.dragHandle.setOnTouchListener(null);
            holder.itemView.setClickable(true);
            holder.itemView.setContentDescription(context.getString(
                    hidden ? R.string.restore_sidebar_item : R.string.hide) + ": " + entry.label);
            holder.itemView.setOnClickListener(v -> {
                if (callbacks != null) callbacks.onHideRequested(entry);
            });
        } else {
            holder.hideButton.setVisibility(View.GONE);
            holder.dragHandle.setVisibility(View.GONE);
            holder.hideButton.setOnClickListener(null);
            holder.dragHandle.setOnTouchListener(null);
            holder.itemView.setClickable(true);

            if (entry.checkbox) {
                holder.closeButton.setVisibility(View.GONE);
                holder.checkbox.setVisibility(View.VISIBLE);
                holder.checkbox.setChecked(entry.checked);
                holder.checkbox.setOnCheckedChangeListener((btn, isChecked) -> {
                    if (callbacks != null) callbacks.onCheckboxChanged(entry, isChecked);
                });
                holder.itemView.setOnClickListener(v -> holder.checkbox.toggle());
            } else if (entry.type == EntryType.MINIMIZED_ITEM && entry.minimizedItem != null) {
                holder.checkbox.setVisibility(View.GONE);
                holder.closeButton.setVisibility(View.VISIBLE);
                holder.closeButton.setOnClickListener(v -> {
                    if (callbacks != null) callbacks.onMinimizedClosed(entry.minimizedItem);
                });
                holder.itemView.setOnClickListener(v -> {
                    if (callbacks != null) callbacks.onMinimizedClicked(entry.minimizedItem);
                });
            } else {
                holder.checkbox.setVisibility(View.GONE);
                holder.closeButton.setVisibility(View.GONE);
                holder.itemView.setOnClickListener(v -> {
                    if (callbacks != null) callbacks.onItemClicked(entry, v);
                });
            }
        }
    }

    public static final class ViewHolder extends RecyclerView.ViewHolder {
        final int viewType;
        final TextView headerTitle;
        final ImageView headerDragHandle;
        final ImageView headerToggle;
        final ImageView optionIcon;
        final TextView optionText;
        final CompoundButton checkbox;
        final ImageButton closeButton;
        final ImageButton hideButton;
        final ImageView dragHandle;
        ViewHolder(@NonNull View itemView, int viewType) {
            super(itemView);
            this.viewType = viewType;
            if (viewType == 0) {
                headerTitle = itemView.findViewById(R.id.sidebarSectionTitle);
                MarqueeTextHelper.configure(headerTitle);
                headerDragHandle = itemView.findViewById(R.id.sidebarSectionDragHandle);
                headerToggle = itemView.findViewById(R.id.sidebarSectionToggle);
                optionIcon = null;
                optionText = null;
                checkbox = null;
                closeButton = null;
                hideButton = null;
                dragHandle = null;
            } else {
                headerTitle = null;
                headerDragHandle = null;
                headerToggle = null;
                optionIcon = itemView.findViewById(R.id.rightOptionIcon);
                optionText = itemView.findViewById(R.id.rightOptionText);
                MarqueeTextHelper.configure(optionText);
                checkbox = itemView.findViewById(R.id.rightOptionCheckbox);
                closeButton = itemView.findViewById(R.id.rightOptionCloseButton);
                hideButton = itemView.findViewById(R.id.rightOptionHideButton);
                dragHandle = itemView.findViewById(R.id.rightOptionDragHandle);
            }
        }
    }
}
