package io.github.abdurazaaqmohammed.data.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdu.data.prefs.SearchHistoryHelper;
import io.github.abdu.domain.editor.SearchHistoryStore;
import io.github.abdu.data.editor.SearchHistoryStoreAdapter;

/** Locks the adapter mapping between the helper and the domain store. */
public class SearchHistoryStoreAdapterTest {

    /** Fake Ops: records every call with its parameters, returns scripted values. */
    private static final class FakeOps implements SearchHistoryStoreAdapter.Ops {
        final List<String> calls = new ArrayList<>();
        final AtomicInteger loadCount = new AtomicInteger();
        final AtomicInteger saveCount = new AtomicInteger();
        final AtomicInteger pushCount = new AtomicInteger();
        final AtomicInteger lastQueryCount = new AtomicInteger();

        List<SearchHistoryHelper.Item> loadReturn = new ArrayList<>();
        String lastQueryReturn = "";

        @Override
        public List<SearchHistoryHelper.Item> load(String key) {
            calls.add("load(" + key + ")");
            loadCount.incrementAndGet();
            return loadReturn;
        }

        @Override
        public void save(String key, List<SearchHistoryHelper.Item> items) {
            calls.add("save(" + key + ")=" + describe(items));
            saveCount.incrementAndGet();
        }

        @Override
        public void push(String key, String query) {
            calls.add("push(" + key + "," + query + ")");
            pushCount.incrementAndGet();
        }

        @Override
        public String lastQuery(String key) {
            calls.add("lastQuery(" + key + ")");
            lastQueryCount.incrementAndGet();
            return lastQueryReturn;
        }

        private static String describe(List<SearchHistoryHelper.Item> items) {
            StringBuilder sb = new StringBuilder();
            for (SearchHistoryHelper.Item it : items) {
                if (sb.length() > 0) sb.append('|');
                sb.append(it.query).append('/').append(it.pinned);
            }
            return sb.toString();
        }
    }

    private static SearchHistoryStore.Item item(String query, boolean pinned) {
        return new SearchHistoryStore.Item(query, pinned);
    }

    @Test
    public void loadMapsHelperItemsToDomainItemsAndPassesKeyThrough() {
        FakeOps ops = new FakeOps();
        ops.loadReturn = new ArrayList<>(Arrays.asList(
                new SearchHistoryHelper.Item("abc", true),
                new SearchHistoryHelper.Item("", false)));
        SearchHistoryStoreAdapter adapter = new SearchHistoryStoreAdapter(ops);

        List<SearchHistoryStore.Item> out = adapter.load("dex_search_history");

        assertEquals(1, ops.loadCount.get());
        assertEquals(1, ops.calls.size());
        assertEquals("load(dex_search_history)", ops.calls.get(0));
        assertEquals(2, out.size());
        assertEquals("abc", out.get(0).query);
        assertTrue(out.get(0).pinned);
        assertEquals("", out.get(1).query);
        assertFalse(out.get(1).pinned);
    }

    @Test
    public void saveMapsDomainItemsToHelperItemsIncludingNullAndEmptyQuery() {
        FakeOps ops = new FakeOps();
        SearchHistoryStoreAdapter adapter = new SearchHistoryStoreAdapter(ops);

        List<SearchHistoryStore.Item> in = new ArrayList<>();
        in.add(item("abc", true));
        in.add(item(null, false));
        in.add(item("", true));
        adapter.save("dex_search_history", in);

        assertEquals(1, ops.saveCount.get());
        assertEquals(1, ops.calls.size());
        assertEquals("save(dex_search_history)=abc/true|null/false|/true", ops.calls.get(0));
        assertEquals(3, in.size());
    }

    @Test
    public void pushDelegatesVerbatimIncludingNullAndBlankQuery() {
        FakeOps ops = new FakeOps();
        SearchHistoryStoreAdapter adapter = new SearchHistoryStoreAdapter(ops);

        adapter.push("dex_search_history", "foo bar ");
        adapter.push("dex_search_history", null);
        adapter.push("dex_strings_filter_history", "  ");

        assertEquals(3, ops.pushCount.get());
        assertEquals(3, ops.calls.size());
        assertEquals("push(dex_search_history,foo bar )", ops.calls.get(0));
        assertEquals("push(dex_search_history,null)", ops.calls.get(1));
        assertEquals("push(dex_strings_filter_history,  )", ops.calls.get(2));
    }

    @Test
    public void lastQueryDelegatesAndReturnsEmptyStringAsLegalValue() {
        FakeOps ops = new FakeOps();
        SearchHistoryStoreAdapter adapter = new SearchHistoryStoreAdapter(ops);

        ops.lastQueryReturn = "";
        assertEquals("", adapter.lastQuery("dex_search_history"));
        ops.lastQueryReturn = "query one";
        assertEquals("query one", adapter.lastQuery("dex_search_history"));
        assertEquals(2, ops.lastQueryCount.get());
        assertEquals("lastQuery(dex_search_history)", ops.calls.get(0));
        assertEquals("lastQuery(dex_search_history)", ops.calls.get(1));
    }

    @Test
    public void loadMapsEmptyHelperListToEmptyDomainList() {
        FakeOps ops = new FakeOps();
        ops.loadReturn = new ArrayList<>();
        SearchHistoryStoreAdapter adapter = new SearchHistoryStoreAdapter(ops);

        List<SearchHistoryStore.Item> out = adapter.load("dex_strings_filter_history");

        assertTrue(out.isEmpty());
        assertEquals(0, out.size());
        assertEquals("load(dex_strings_filter_history)", ops.calls.get(0));
    }
}
