package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.settings.main.SearchHistoryPrefsPort;

/** Delegates the search-history port to {@link SearchHistoryHelper}; logic stays unchanged. */
public final class SearchHistoryPrefsPortImpl implements SearchHistoryPrefsPort {

    private final Context context;

    public SearchHistoryPrefsPortImpl(Context context) {
        this.context = context;
    }

    @Override
    public void push(String key, String query) {
        SearchHistoryHelper.push(context, key, query);
    }
}
