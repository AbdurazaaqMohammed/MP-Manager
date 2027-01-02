package io.github.abdurazaaqmohammed.domain.recyclebin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.Test;
import io.github.abdu.domain.recyclebin.RecycleBinFilterRules;
import io.github.abdu.domain.recyclebin.RecycleBinItem;

public class RecycleBinFilterRulesTest {
    private final RecycleBinFilterRules rules = RecycleBinFilterRules.defaultInstance;

    @Test
    public void filtersByNameOrOriginCaseInsensitivelyAndTrimsQuery() {
        List<Item> input = List.of(
                item("Alpha.txt", "/home/docs/a", 30, 3, "k1"),
                item("beta.log", "/Home/Docs/b", 20, 2, "k2"),
                item("Gamma.txt", null, 10, 1, "k3"));

        assertEquals(List.of(input.get(0), input.get(1)),
                rules.filterAndSort(input, "  /home/DOCS ", RecycleBinFilterRules.SortOrder.DELETION_TIME));
        assertEquals(List.of(input.get(1)),
                rules.filterAndSort(input, "LOG", RecycleBinFilterRules.SortOrder.NAME));
        assertEquals(3, rules.filterAndSort(input, "   ", null).size());
    }

    @Test
    public void sortsEachModeStablyWithoutMutatingInput() {
        Item first = item("b.txt", null, 20, 5, "a");
        Item second = item("B.txt", null, 10, 9, "b");
        Item third = item("c.txt", null, 20, 7, "c");
        List<Item> input = new ArrayList<>(List.of(second, first, third));

        assertEquals(List.of(first, third, second),
                rules.filterAndSort(input, null, RecycleBinFilterRules.SortOrder.DELETION_TIME));
        assertEquals(List.of(second, third, first),
                rules.filterAndSort(input, null, RecycleBinFilterRules.SortOrder.MODIFIED_TIME));
        assertEquals(List.of(second, first, third),
                rules.filterAndSort(input, null, RecycleBinFilterRules.SortOrder.NAME));
        assertEquals(List.of(second, first, third), input);
    }

    @Test
    public void presentKeysMatchesSelectionKeysAndHandlesNulls() {
        Item a = item("a", null, 1, 1, "abs/a");
        Set<String> keys = rules.presentKeys(List.of(a, item("b", null, 1, 1, "abs/b")));
        assertTrue(keys.contains("abs/a"));
        assertEquals(2, keys.size());
        assertTrue(rules.presentKeys(null).isEmpty());
        assertTrue(rules.filterAndSort(null, "x", null).isEmpty());
    }

    private static Item item(String name, String origin, long deletedAt, long modified, String key) {
        return new Item(name, origin, deletedAt, modified, key);
    }

    private static final class Item implements RecycleBinItem {
        final String name;
        final String origin;
        final String key;
        final long deletedAt;
        final long modified;

        Item(String name, String origin, long deletedAt, long modified, String key) {
            this.name = name;
            this.origin = origin;
            this.key = key;
            this.deletedAt = deletedAt;
            this.modified = modified;
        }

        @Override public File file() { return null; }
        @Override public String path() { return key; }
        @Override public String key() { return key; }
        @Override public String displayName() { return name; }
        @Override public String originPath() { return origin; }
        @Override public long deletedAt() { return deletedAt; }
        @Override public long lastModified() { return modified; }
        @Override public String reason() { return "delete"; }
        @Override public boolean isDirectory() { return false; }
        @Override public long size() { return -1; }
    }
}
