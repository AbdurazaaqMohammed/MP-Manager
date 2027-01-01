package io.github.abdurazaaqmohammed.data.editor;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;

/**
 * Adapts data.prefs.SearchHistoryHelper to the domain SearchHistoryStore.
 * The helper needs a Context, so the composition root binds the helper
 * calls through Ops. The Context stays in the app layer.
 * Ordering, pinning, limit, and storage format stay in the helper.
 * Item mapping happens here. The adapter is stateless and thread-safe.
 */
public final class SearchHistoryStoreAdapter implements SearchHistoryStore {

    /** Helper calls bound by the composition root. Keeps Context out. */
    public interface Ops {
        List<SearchHistoryHelper.Item> load(String key);
        void save(String key, List<SearchHistoryHelper.Item> items);
        void push(String key, String query);
        String lastQuery(String key);
    }

    private final Ops ops;

    public SearchHistoryStoreAdapter(Ops ops) {
        this.ops = ops;
    }

    @Override
    public List<Item> load(String key) {
        List<SearchHistoryHelper.Item> raw = ops.load(key);
        List<Item> out = new ArrayList<>(raw.size());
        for (SearchHistoryHelper.Item it : raw) {
            out.add(new Item(it.query, it.pinned));
        }
        return out;
    }

    @Override
    public void save(String key, List<Item> items) {
        List<SearchHistoryHelper.Item> raw = new ArrayList<>(items.size());
        for (Item it : items) {
            raw.add(new SearchHistoryHelper.Item(it.query, it.pinned));
        }
        ops.save(key, raw);
    }

    @Override
    public void push(String key, String query) {
        ops.push(key, query);
    }

    @Override
    public String lastQuery(String key) {
        return ops.lastQuery(key);
    }
}
