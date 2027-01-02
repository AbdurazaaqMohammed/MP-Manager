package io.github.abdu.ui.system.shell;

import android.text.TextUtils;

import java.util.HashSet;
import java.util.Set;

// CommandShellActivity bookmark and history persistence. Bodies move verbatim from CommandShellActivity.
public final class CommandShellStoreOps {

    private CommandShellStoreOps() {
    }

    static void loadBookmarksAndHistory(CommandShellActivity host) {
        Set<String> saved = host.prefs.getStringSet(host.KEY_BOOKMARKS, null);
        if (saved != null) {
            host.bookmarkSet.addAll(saved);
        }
        String hist = host.prefs.getString(host.KEY_HISTORY, "");
        if (!TextUtils.isEmpty(hist)) {
            String[] arr = hist.split("\n");
            for (String h : arr) {
                if (!h.trim().isEmpty() && !host.historyList.contains(h.trim())) {
                    host.historyList.add(h.trim());
                }
            }
        }
    }

    static void saveBookmarks(CommandShellActivity host) {
        host.prefs.edit().putStringSet(host.KEY_BOOKMARKS, new HashSet<>(host.bookmarkSet)).apply();
    }

    static void saveHistory(CommandShellActivity host) {
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, host.historyList.size() - 100);
        for (int i = start; i < host.historyList.size(); i++) {
            sb.append(host.historyList.get(i)).append("\n");
        }
        host.prefs.edit().putString(host.KEY_HISTORY, sb.toString()).apply();
    }
}
