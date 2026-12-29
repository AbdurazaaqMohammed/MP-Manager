package io.github.abdurazaaqmohammed.domain.recyclebin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pure filtering, sorting, and selection-key rules for recycle bin lists. */
public final class RecycleBinFilterRules {

    public enum SortOrder {
        DELETION_TIME,
        MODIFIED_TIME,
        NAME
    }

    public static final RecycleBinFilterRules defaultInstance = new RecycleBinFilterRules();

    private RecycleBinFilterRules() {
    }

    public <T extends RecycleBinItem> List<T> filterAndSort(
            List<T> items, String query, SortOrder sortOrder) {
        List<T> out = new ArrayList<>();
        if (items == null) return out;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (T item : items) {
            if (item == null) continue;
            String name = item.displayName();
            String origin = item.originPath();
            boolean matches = q.isEmpty()
                    || (name != null && name.toLowerCase(Locale.ROOT).contains(q))
                    || (origin != null && origin.toLowerCase(Locale.ROOT).contains(q));
            if (matches) out.add(item);
        }
        final SortOrder order = sortOrder == null ? SortOrder.DELETION_TIME : sortOrder;
        Collections.sort(out, (a, b) -> {
            if (order == SortOrder.DELETION_TIME) {
                return Long.compare(b.deletedAt(), a.deletedAt());
            }
            if (order == SortOrder.MODIFIED_TIME) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
            return a.displayName().compareToIgnoreCase(b.displayName());
        });
        return out;
    }

    public Set<String> presentKeys(Collection<? extends RecycleBinItem> items) {
        Set<String> keys = new HashSet<>();
        if (items == null) return keys;
        for (RecycleBinItem item : items) {
            if (item != null) keys.add(item.key());
        }
        return keys;
    }
}
