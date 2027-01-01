package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.SidebarToolSelection;
import io.github.abdurazaaqmohammed.ui.common.util.MarqueeTextHelper;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;

public class SidebarAdapter extends RecyclerView.Adapter<SidebarAdapter.ViewHolder> {

    public enum EntryType {
        HEADER, STORAGE, TOOL, BOOKMARK, PIN
    }

    public record SidebarEntry(EntryType type, String section, String id, String label, int icon,
                               File file, StorageUtil.StorageInfo storage) {

        public String dragPayload() {
                return type.name() + "\u0001" + section + "\u0001" + (id == null ? "" : id);
            }
        }

    private record EntrySnapshot(EntryType type, String section, String id, String label, int icon,
                                 boolean collapsed, boolean organize, boolean hidden,
                                 long totalBytes, long usedBytes, long freeBytes,
                                 String description, boolean animate) {}

    public interface Callbacks {
        void onEntryClicked(SidebarEntry entry, View view);

        void onHeaderToggle(SidebarEntry entry);

        default void onStorageHeaderLongPressed(View view) {}

        void onEntryStorageLongPressed(SidebarEntry entry, View view);

        void onEntryLongPressed(SidebarEntry entry, View view);

        void onEntryDragHandleTouched(SidebarEntry entry, RecyclerView.ViewHolder holder);

        void onEntryHideRequested(SidebarEntry entry);
    }

    final Context context;
    final Callbacks callbacks;
    static final String BOOKMARK_GROUP_PREFIX = "bookmark_group:";
    /** id prefix of a pack tool row inside the plugins section. */
    public static final String PACK_TOOL_PREFIX = SidebarToolSelection.PACK_TOOL_PREFIX;
    final List<SidebarEntry> entries = new ArrayList<>();
    List<EntrySnapshot> lastSnapshots = new ArrayList<>();
    final Map<String, Boolean> collapsed = new LinkedHashMap<>();
    final List<String> sectionOrder = new ArrayList<>();
    final List<StorageUtil.StorageInfo> storage = new ArrayList<>();
    final List<File> defaultBookmarks = new ArrayList<>();
    final Map<String, List<File>> groups = new LinkedHashMap<>();
    boolean showBookmarks;
    boolean showGroups;
    boolean showPlugins = true;
    boolean organizeMode;
    boolean hideSectionHeaders;
    final List<String> toolOrder = new ArrayList<>();
    /** Canonical ids of hub tools the user explicitly added (see SidebarToolSelection). */
    final Set<String> addedTools = new HashSet<>();
    final Map<String, String> labels = new LinkedHashMap<>();
    final Set<String> hiddenItems = new HashSet<>();
    final List<SidebarEntry> pinned = new ArrayList<>();
    final List<SidebarEntry> builtinBookmarks = new ArrayList<>();
    String animateToggleSection;
    boolean marqueeActive;

    public SidebarAdapter(Context context, Callbacks callbacks) {
        this.context = context;
        this.callbacks = callbacks;
        sectionOrder.add("storage");
        sectionOrder.add("bookmarks");
        sectionOrder.add("tools");
        sectionOrder.add("plugins");
    }

    List<EntrySnapshot> captureSnapshots() {
        List<EntrySnapshot> out = new ArrayList<>(entries.size());
        for (SidebarEntry entry : entries) {
            StorageUtil.StorageInfo info = entry.storage;
            boolean isCollapsed = !organizeMode && entry.type == EntryType.HEADER && Boolean.TRUE.equals(collapsed.get(entry.section));
            boolean anim = entry.type == EntryType.HEADER && entry.section.equals(animateToggleSection);
            out.add(new EntrySnapshot(
                    entry.type, entry.section, entry.id, entry.label, entry.icon,
                    isCollapsed, organizeMode, isHidden(entry),
                    info != null ? info.totalBytes : -2L,
                    info != null ? info.usedBytes : -2L,
                    info != null ? info.freeBytes : -2L,
                    info != null ? info.description : null,
                    anim));
        }
        return out;
    }

    void dispatchEntriesDiff() {
        final List<EntrySnapshot> oldList = lastSnapshots;
        final List<EntrySnapshot> newList = captureSnapshots();
        lastSnapshots = newList;
        dispatchDiff(oldList, newList, this,
                (a, b) -> a.type == b.type && Objects.equals(a.section, b.section) && Objects.equals(a.id, b.id));
    }

    static <T> void dispatchDiff(List<T> oldList, List<T> newList, RecyclerView.Adapter<?> target,
            BiPredicate<T, T> sameItem) {
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() { return oldList.size(); }

            @Override
            public int getNewListSize() { return newList.size(); }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return sameItem.test(oldList.get(oldPos), newList.get(newPos));
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                return oldList.get(oldPos).equals(newList.get(newPos));
            }
        }).dispatchUpdatesTo(target);
    }

    public void setData(List<String> order, boolean showBookmarks, boolean showGroups,
            List<StorageUtil.StorageInfo> storage, List<File> defaultBookmarks,
            Map<String, List<File>> groups, Map<String, String> labels, boolean showPlugins) {
        sectionOrder.clear();
        if (order != null) {
            for (String section : order) {
                if (section != null && !sectionOrder.contains(section)) sectionOrder.add(section);
            }
        }
        for (String section : new String[]{"storage", "bookmarks", "tools", "plugins"}) {
            if (!sectionOrder.contains(section)) sectionOrder.add(section);
        }
        this.showBookmarks = showBookmarks;
        this.showGroups = showGroups;
        this.showPlugins = showPlugins;
        if (!showGroups) {
            sectionOrder.removeIf(section -> section.startsWith(BOOKMARK_GROUP_PREFIX));
        }
        if (groups != null) {
            for (String group : groups.keySet()) {
                String section = BOOKMARK_GROUP_PREFIX + group;
                if (showGroups && !sectionOrder.contains(section)) sectionOrder.add(section);
            }
        }
        this.storage.clear();
        if (storage != null) this.storage.addAll(storage);
        this.defaultBookmarks.clear();
        if (defaultBookmarks != null) this.defaultBookmarks.addAll(defaultBookmarks);
        this.groups.clear();
        if (groups != null) {
            for (Map.Entry<String, List<File>> entry : groups.entrySet()) {
                this.groups.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
        }
        this.labels.clear();
        if (labels != null) this.labels.putAll(labels);
        rebuild();
    }

    public void refreshStorage(List<StorageUtil.StorageInfo> infos) {
        storage.clear();
        if (infos != null) storage.addAll(infos);
        rebuild();
    }

    /**
     * Rows shown after the storage volumes: pinned provider locations and FTP
     * client profiles. Entries come prebuilt from the controller (their labels
     * need provider queries), already typed {@link EntryType#PIN} with the
     * "storage" section.
     */
    public void setPinned(List<SidebarEntry> rows) {
        pinned.clear();
        if (rows != null) pinned.addAll(rows);
        rebuild();
    }

    /**
     * Built-in bookmark rows shown after the user bookmarks. They use
     * {@link EntryType#BOOKMARK} with an id that is not a saved bookmark path,
     * so bookmark order sync ignores them.
     */
    public void setBuiltinBookmarks(List<SidebarEntry> rows) {
        builtinBookmarks.clear();
        if (rows != null) builtinBookmarks.addAll(rows);
    }

    public void setOrganizeMode(boolean enabled) {
        organizeMode = enabled;
        rebuild();
    }

    public void setHideSectionHeaders(boolean hide) {
        this.hideSectionHeaders = hide;
    }

    public void setHiddenItems(Set<String> items) {
        hiddenItems.clear();
        hiddenItems.addAll(SidebarToolSelection.canonicalizeHidden(items));
    }

    public Set<String> getHiddenItems() {
        return new HashSet<>(hiddenItems);
    }

    /** Explicitly added hub tools (canonical ids, packtool:/custom: prefixed rows). */
    public void setAddedTools(Set<String> ids) {
        addedTools.clear();
        addedTools.addAll(SidebarToolSelection.sanitizeAdded(ids));
    }

    public Set<String> getAddedTools() {
        return new HashSet<>(addedTools);
    }

    public void hideEntry(SidebarEntry entry) {
        if (entry == null) return;
        hiddenItems.add(entryKey(entry));
        rebuild();
    }

    public void unhideEntry(SidebarEntry entry) {
        if (entry == null) return;
        hiddenItems.remove(entryKey(entry));
        rebuild();
    }

    public boolean isHidden(SidebarEntry entry) {
        return entry != null && hiddenItems.contains(entryKey(entry));
    }

    String entryKey(SidebarEntry entry) {
        return entry.type.name() + "\u0001" + entry.id;
    }

    public void setToolOrder(List<String> order) {
        toolOrder.clear();
        if (order != null) toolOrder.addAll(order);
    }

    public List<String> getToolOrder() {
        List<String> result = new ArrayList<>();
        for (SidebarEntry entry : entries) {
            if (entry.type == EntryType.TOOL) result.add(entry.id);
        }
        return result;
    }

    public void setCollapsedState(String section, boolean value) {
        collapsed.put(section, value);
    }

    public void rebuild() {
        SidebarBuildOps.rebuild(this);
    }

    public void setShowPlugins(boolean enabled) {
        showPlugins = enabled;
    }

    public void setCollapsed(String section, boolean value) {
        collapsed.put(section, value);
        animateToggleSection = section;
        rebuild();
    }

    public boolean isCollapsed(String section) {
        return Boolean.TRUE.equals(collapsed.get(section));
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    public int getCount() {
        return getItemCount();
    }

    public SidebarEntry getEntry(int position) {
        return position >= 0 && position < entries.size() ? entries.get(position) : null;
    }

    public List<String> getSectionOrder() {
        return new ArrayList<>(sectionOrder);
    }

    /** Returns true when {@code dragged} can interactively swap across {@code target} in-place. */
    public boolean canDragMove(@Nullable SidebarEntry dragged, @Nullable SidebarEntry target) {
        return SidebarDragOps.canDragMove(dragged, target);
    }

    /**
     * Smoothly reorders items or section blocks during {@code ItemTouchHelper} dragging via
     * {@link #notifyItemMoved(int, int)} without rebuilding or detaching the active ViewHolder.
     */
    public boolean dragMoveEntry(int fromPos, int toPos) {
        return SidebarDragOps.dragMoveEntry(this, fromPos, toPos);
    }

    public List<String> getPinnedOrderIds() {
        List<String> ids = new ArrayList<>();
        for (SidebarEntry entry : pinned) {
            if (entry.id != null && !entry.id.isEmpty()) ids.add(entry.id);
        }
        return ids;
    }

    public List<File> getBookmarkListForGroup(String groupKey) {
        if ("bookmarks".equals(groupKey)) return new ArrayList<>(defaultBookmarks);
        List<File> group = groups.get(groupKey);
        return group == null ? new ArrayList<>() : new ArrayList<>(group);
    }

    private int indexOf(SidebarEntry entry) {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i) == entry) return i;
        return -1;
    }

    @Override
    public int getItemViewType(int position) {
        SidebarEntry entry = getEntry(position);
        EntryType type = entry.type;
        if (type == EntryType.HEADER) return 0;
        if (type == EntryType.STORAGE || (type == EntryType.PIN && entry.storage != null && !organizeMode)) return 1;
        return 2;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        View view;
        if (viewType == 0) view = inflater.inflate(R.layout.item_sidebar_header, parent, false);
        else if (viewType == 1) view = inflater.inflate(R.layout.item_storage, parent, false);
        else view = inflater.inflate(R.layout.item_dropdown_option, parent, false);
        ViewHolder holder = new ViewHolder(view, viewType);
        view.setTag(holder);
        return holder;
    }

    public void setMarqueeActive(boolean active, @Nullable RecyclerView list) {
        if (this.marqueeActive == active && list == null) return;
        this.marqueeActive = active;
        if (list != null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                RecyclerView.ViewHolder vh = list.getChildViewHolder(list.getChildAt(i));
                if (vh instanceof ViewHolder sh) {
                    applyMarquee(sh, active);
                }
            }
        }
    }

    private static void applyMarquee(@NonNull ViewHolder holder, boolean active) {
        MarqueeTextHelper.setActive(holder.headerTitle, active);
        MarqueeTextHelper.setActive(holder.storageName, active);
        MarqueeTextHelper.setActive(holder.optionText, active);
    }

    @Override
    public void onViewAttachedToWindow(@NonNull ViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        postAttachMarquee(holder, () -> marqueeActive, SidebarAdapter::applyMarquee);
    }

    static <VH extends RecyclerView.ViewHolder> void postAttachMarquee(VH holder, BooleanSupplier marqueeActive,
            BiConsumer<VH, Boolean> apply) {
        if (marqueeActive.getAsBoolean()) {
            holder.itemView.post(() -> {
                if (marqueeActive.getAsBoolean() && holder.itemView.isAttachedToWindow()) {
                    apply.accept(holder, true);
                }
            });
        } else {
            apply.accept(holder, false);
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
        SidebarRenderOps.onBindViewHolder(this, holder, position);
    }

    /** Legacy row-binding helper retained for direct instrumentation callers. */
    @NonNull
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        int type = getItemViewType(position);
        ViewHolder holder = (convertView != null && convertView.getTag() instanceof ViewHolder vh
                && vh.viewType == type) ? vh : onCreateViewHolder(parent, type);
        onBindViewHolder(holder, position);
        return holder.itemView;
    }

    public static final class ViewHolder extends RecyclerView.ViewHolder {
        final int viewType;
        final TextView headerTitle;
        final ImageView headerDragHandle;
        final ImageView headerToggle;
        final TextView storageName;
        final TextView storageUsedPercent;
        final TextView storageFreeSpace;
        final ProgressBar storageProgress;
        final ImageView optionIcon;
        final TextView optionText;
        final ImageView optionDragHandle;
        final ImageButton optionHideButton;

        ViewHolder(@NonNull View itemView, int viewType) {
            super(itemView);
            this.viewType = viewType;
            if (viewType == 0) {
                headerTitle = itemView.findViewById(R.id.sidebarSectionTitle);
                MarqueeTextHelper.configure(headerTitle);
                headerDragHandle = itemView.findViewById(R.id.sidebarSectionDragHandle);
                headerToggle = itemView.findViewById(R.id.sidebarSectionToggle);
                storageName = null;
                storageUsedPercent = null;
                storageFreeSpace = null;
                storageProgress = null;
                optionIcon = null;
                optionText = null;
                optionDragHandle = null;
                optionHideButton = null;
            } else if (viewType == 1) {
                headerTitle = null;
                headerDragHandle = null;
                headerToggle = null;
                storageName = itemView.findViewById(R.id.tvStorageName);
                MarqueeTextHelper.configure(storageName);
                storageUsedPercent = itemView.findViewById(R.id.tvUsedPercent);
                storageFreeSpace = itemView.findViewById(R.id.tvUsedFree);
                storageProgress = itemView.findViewById(R.id.pbUsed);
                optionIcon = null;
                optionText = null;
                optionDragHandle = null;
                optionHideButton = null;
            } else {
                headerTitle = null;
                headerDragHandle = null;
                headerToggle = null;
                storageName = null;
                storageUsedPercent = null;
                storageFreeSpace = null;
                storageProgress = null;
                optionIcon = itemView.findViewById(R.id.optionIcon);
                optionText = itemView.findViewById(R.id.optionText);
                MarqueeTextHelper.configure(optionText);
                optionDragHandle = itemView.findViewById(R.id.optionDragHandle);
                optionHideButton = itemView.findViewById(R.id.optionHideButton);
            }
        }
    }
}
