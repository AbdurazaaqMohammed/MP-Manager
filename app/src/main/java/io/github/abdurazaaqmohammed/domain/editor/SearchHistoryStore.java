package io.github.abdurazaaqmohammed.domain.editor;

import java.util.List;

public interface SearchHistoryStore {
    String KEY_DEX = "dex_search_history";
    String KEY_DEX_STRINGS_FILTER = "dex_strings_filter_history";
    String KEY_COMPARE_TEXT = "compare_text_search_history";
    String KEY_COMPARE_DEX = "compare_dex_search_history";

    final class Item {
        public String query;
        public boolean pinned;

        public Item(String query, boolean pinned) {
            this.query = query;
            this.pinned = pinned;
        }
    }

    List<Item> load(String key);
    void save(String key, List<Item> items);
    void push(String key, String query);
    String lastQuery(String key);
}
