package io.github.abdurazaaqmohammed.domain.settings.main;

/** Search history port: push queries for the Live Reload editor and explorer. */
public interface SearchHistoryPrefsPort {

    String KEY_LIVE_EDITOR_SEARCH = "live_editor_search_history";

    String KEY_LIVE_EXPLORER_SEARCH = "live_explorer_search_history";

    /** Add a query to the history list for the given key. Empty queries are ignored. */
    void push(String key, String query);
}
