package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BookmarkPrefsPort;

/**
 * SharedPreferences-backed adapter for {@link BookmarkPrefsPort}.
 * Delegates every call to {@link BookmarkStore}, so keys, legacy formats,
 * and synchronization stay exactly as before.
 */
public final class BookmarkPrefsPortImpl implements BookmarkPrefsPort {

    private final BookmarkStore store;

    public BookmarkPrefsPortImpl(Context context) {
        this.store = new BookmarkStore(context.getApplicationContext());
    }

    @Override
    public ArrayList<File> loadBookmarks() {
        return store.loadBookmarks();
    }

    @Override
    public void saveBookmarks(List<File> files) {
        store.saveBookmarks(files);
    }

    @Override
    public Map<String, String> loadLabels() {
        return store.loadLabels();
    }

    @Override
    public void saveLabels(Map<String, String> labels) {
        store.saveLabels(labels);
    }

    @Override
    public List<String> loadGroups() {
        return store.loadGroups();
    }

    @Override
    public void saveGroups(List<String> groups) {
        store.saveGroups(groups);
    }

    @Override
    public ArrayList<File> loadGroup(String group) {
        return store.loadGroup(group);
    }

    @Override
    public void saveGroup(String group, List<File> files) {
        store.saveGroup(group, files);
    }

    @Override
    public void deleteGroup(String group) {
        store.deleteGroup(group);
    }

    @Override
    public List<String> loadTabOrder() {
        return store.loadTabOrder();
    }

    @Override
    public void saveTabOrder(List<String> order) {
        store.saveTabOrder(order);
    }

    @Override
    public int lastTabIndex(int groupCount) {
        return store.lastTabIndex(groupCount);
    }
}