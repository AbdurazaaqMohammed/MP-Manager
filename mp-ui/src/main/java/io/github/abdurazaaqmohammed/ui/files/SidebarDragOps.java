package io.github.abdurazaaqmohammed.ui.files;

import androidx.annotation.Nullable;

import java.io.File;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter.EntryType;
import io.github.abdurazaaqmohammed.ui.files.SidebarAdapter.SidebarEntry;

/** Drag reorder and order-sync engine extracted from {@link SidebarAdapter}. */
final class SidebarDragOps {

    private SidebarDragOps() {
    }

    /** True for a built-in bookmark row that is not part of the saved bookmark list. */
    private static boolean isBuiltinBookmark(@Nullable SidebarEntry entry) {
        return entry != null && entry.type() == EntryType.BOOKMARK
                && (entry.id() == null || !entry.id().startsWith("bookmark\u0001"));
    }

    /** Returns true when {@code dragged} can interactively swap across {@code target} in-place. */
    static boolean canDragMove(@Nullable SidebarEntry dragged, @Nullable SidebarEntry target) {
        if (dragged == null || target == null || dragged.type() == EntryType.STORAGE) return false;
        if (isBuiltinBookmark(dragged) || isBuiltinBookmark(target)) return false;
        if (dragged.type() == EntryType.HEADER) return target.type() == EntryType.HEADER;
        return dragged.type() == target.type() && Objects.equals(dragged.section(), target.section());
    }

    /**
     * Smoothly reorders items or section blocks during {@code ItemTouchHelper} dragging via
     * {@link #notifyItemMoved(int, int)} without rebuilding or detaching the active ViewHolder.
     */
    static boolean dragMoveEntry(SidebarAdapter a, int fromPos, int toPos) {
        if (fromPos < 0 || toPos < 0 || fromPos >= a.entries.size() || toPos >= a.entries.size() || fromPos == toPos) {
            return false;
        }
        SidebarEntry dragged = a.entries.get(fromPos);
        SidebarEntry target = a.entries.get(toPos);
        if (!canDragMove(dragged, target)) return false;

        if (dragged.type() == EntryType.HEADER) {
            return dragMoveSectionBlock(a, dragged.section(), target.section());
        }

        int step = fromPos < toPos ? 1 : -1;
        for (int i = fromPos + step; step > 0 ? i <= toPos : i >= toPos; i += step) {
            if (!canDragMove(dragged, a.entries.get(i))) return false;
        }
        for (int i = fromPos; i != toPos; i += step) {
            Collections.swap(a.entries, i, i + step);
            a.notifyItemMoved(i, i + step);
        }
        if (dragged.type() == EntryType.BOOKMARK) syncBookmarkSources(a);
        else if (dragged.type() == EntryType.TOOL) syncToolOrder(a);
        else if (dragged.type() == EntryType.PIN) syncPinnedOrder(a);
        a.lastSnapshots = a.captureSnapshots();
        return true;
    }

    private static boolean dragMoveSectionBlock(SidebarAdapter a, String sourceSection, String targetSection) {
        if (sourceSection == null || targetSection == null || sourceSection.equals(targetSection)) return false;
        int sIdx = a.sectionOrder.indexOf(sourceSection);
        int tIdx = a.sectionOrder.indexOf(targetSection);
        if (sIdx < 0 || tIdx < 0 || sIdx == tIdx) return false;

        int srcStart = -1;
        int srcEnd = -1;
        int dstStart = -1;
        int dstEnd = -1;
        for (int i = 0; i < a.entries.size(); i++) {
            SidebarEntry e = a.entries.get(i);
            if (sourceSection.equals(e.section())) {
                if (srcStart < 0) srcStart = i;
                srcEnd = i;
            } else if (targetSection.equals(e.section())) {
                if (dstStart < 0) dstStart = i;
                dstEnd = i;
            }
        }
        if (srcStart < 0 || dstStart < 0) return false;

        if (srcStart > dstStart) {
            // Moving source section block up before target header.
            int count = srcEnd - srcStart + 1;
            for (int k = 0; k < count; k++) {
                moveSingleItemWithNotify(a, srcStart + k, dstStart + k);
            }
        } else {
            // Moving intermediate + target section rows up before source so source shifts cleanly after target.
            int moveUpStart = srcEnd + 1;
            int count = dstEnd - srcEnd;
            for (int k = 0; k < count; k++) {
                moveSingleItemWithNotify(a, moveUpStart + k, srcStart + k);
            }
        }

        int step = sIdx < tIdx ? 1 : -1;
        for (int i = sIdx; i != tIdx; i += step) {
            Collections.swap(a.sectionOrder, i, i + step);
        }
        a.lastSnapshots = a.captureSnapshots();
        return true;
    }

    private static void moveSingleItemWithNotify(SidebarAdapter a, int from, int to) {
        if (from == to) return;
        SidebarEntry moved = a.entries.remove(from);
        a.entries.add(to, moved);
        a.notifyItemMoved(from, to);
    }

    private static void syncPinnedOrder(SidebarAdapter a) {
        List<SidebarEntry> ordered = new ArrayList<>();
        for (SidebarEntry entry : a.entries) {
            if (entry.type() == EntryType.PIN) ordered.add(entry);
        }
        for (SidebarEntry existing : a.pinned) {
            if (!ordered.contains(existing)) ordered.add(existing);
        }
        a.pinned.clear();
        a.pinned.addAll(ordered);
    }

    private static void syncBookmarkSources(SidebarAdapter a) {
        List<File> orderedDefault = new ArrayList<>();
        Map<String, List<File>> orderedGroups = new LinkedHashMap<>();
        for (String group : a.groups.keySet()) orderedGroups.put(group, new ArrayList<>());
        for (SidebarEntry entry : a.entries) {
            if (entry.type() != EntryType.BOOKMARK || entry.file() == null) continue;
            String[] parts = entry.id().split("\\u0001", -1);
            if (parts.length < 3) continue;
            if (parts[1].equals("bookmarks")) orderedDefault.add(entry.file());
            else orderedGroups.computeIfAbsent(parts[1], key -> new ArrayList<>()).add(entry.file());
        }
        a.defaultBookmarks.clear();
        a.defaultBookmarks.addAll(orderedDefault);
        a.groups.clear();
        a.groups.putAll(orderedGroups);
    }

    private static void syncToolOrder(SidebarAdapter a) {
        a.toolOrder.clear();
        for (SidebarEntry entry : a.entries) {
            if (entry.type() == EntryType.TOOL) a.toolOrder.add(entry.id());
        }
    }
}
