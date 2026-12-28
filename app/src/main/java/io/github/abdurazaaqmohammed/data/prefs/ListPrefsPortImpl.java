package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import java.util.Set;

import io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort;

/** Delegates the list-prefs port to {@link ListPrefs}; storage logic stays unchanged. */
public class ListPrefsPortImpl implements ListPrefsPort {

    private final ListPrefs delegate;

    public ListPrefsPortImpl(Context context) {
        this.delegate = new ListPrefs(context);
    }

    @Override
    public int sortBy(String folderPath) {
        return delegate.sortBy(folderPath);
    }

    @Override
    public boolean sortReverse(String folderPath) {
        return delegate.sortReverse(folderPath);
    }

    @Override
    public boolean hasFolderSort(String folderPath) {
        return delegate.hasFolderSort(folderPath);
    }

    @Override
    public void removeFolderSort(String folderPath) {
        delegate.removeFolderSort(folderPath);
    }

    @Override
    public void saveSort(String folderPath, int sortBy, boolean reverse) {
        delegate.saveSort(folderPath, sortBy, reverse);
    }

    @Override
    public boolean showSystemHidden() {
        return delegate.showSystemHidden();
    }

    @Override
    public boolean showManualHidden() {
        return delegate.showManualHidden();
    }

    @Override
    public Set<String> manuallyHidden() {
        return delegate.manuallyHidden();
    }

    @Override
    public void hide(String path) {
        delegate.hide(path);
    }

    @Override
    public void unhide(String path) {
        delegate.unhide(path);
    }
}