package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Environment;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BookmarkPrefsPort;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Publishes the user's bookmark folders plus the system Download folder as
 * launcher dynamic shortcuts, so a long press on the app icon opens a list of
 * frequently used folders. Tapping one reuses the existing bookmark-open route
 * ({@link BookmarkShortcuts}) and navigates straight to that folder.
 *
 * <p>This replaces the old organizer-rule shortcuts: those ids are always
 * removed. Only our own ids are touched; tool/DNS/bookmark-pinned shortcuts
 * created elsewhere are left untouched. Dynamic shortcuts are a launcher
 * courtesy — on API &lt; 25 or launchers that ignore them nothing shows, but
 * this never throws.</p>
 */
public final class FolderShortcuts {

    /** Prefixes we own and are allowed to add/remove. */
    private static final String OWN_PREFIX = "folder_";
    private static final String BOOKMARK_PREFIX = OWN_PREFIX + "bookmark_";
    private static final String DOWNLOAD_ID = "folder_download";
    /** Old feature to retire. */
    private static final String LEGACY_ORGANIZER_PREFIX = "organizer_rule_";

    /** Max shortcuts we publish; launchers typically surface only the first few. */
    private static final int MAX = 4;
    /** Preference key holding the digest of the last published set (de-dup guard). */
    private static final String PREF_DIGEST = "folder_shortcuts_digest";

    private FolderShortcuts() {}

    private static BookmarkPrefsPort bookmarkPrefs() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().bookmarkPrefs();
    }

    private static AppSettingsPrefsPort appSettingsPrefs() {
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().appSettingsPrefs();
    }

    private static String idOf(String path) {
        if (isDownloadPath(path)) return DOWNLOAD_ID;
        // Reuse the shared shortcut identity hash, but keep our own prefix so
        // this never touches a bookmark shortcut pinned by the user.
        return OWN_PREFIX + BookmarkShortcuts.id(path == null ? "" : path);
    }

    /** Collect folder paths to publish: user bookmarks first, then Download. */
    private static List<String> collect() {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            BookmarkPrefsPort store = bookmarkPrefs();
            addAll(out, seen, store.loadBookmarks());
            for (String group : store.loadGroups()) {
                addAll(out, seen, store.loadGroup(group));
            }
        } catch (Throwable ignored) {
        }
        // Fixed system Download folder as the last candidate.
        try {
            File downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            if (downloads != null && downloads.getPath() != null
                    && !seen.contains(downloads.getPath())) {
                out.add(downloads.getPath());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void addAll(List<String> out, Set<String> seen, List<File> files) {
        if (files == null) return;
        for (File raw : files) {
            if (raw == null) continue;
            File f = SafFs.wrap(raw);
            String path = f.getPath();
            if (path == null || path.isEmpty() || !seen.add(path)) continue;
            out.add(path);
        }
    }

    /**
     * Keep the list at the launcher limit while never dropping Download just
     * because the user has many bookmarks: it replaces the last bookmark slot.
     */
    private static List<String> limit(List<String> paths) {
        if (paths.size() <= MAX) return paths;
        List<String> chosen = new ArrayList<>(paths.subList(0, MAX));
        String download = downloadPath();
        if (download != null && paths.contains(download) && !chosen.contains(download)) {
            chosen.set(MAX - 1, download);
        }
        return chosen;
    }

    private static String downloadPath() {
        try {
            File downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            return downloads == null ? null : downloads.getPath();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isDownloadPath(String path) {
        if (path == null) return false;
        String downloads = downloadPath();
        return downloads != null && path.equals(downloads);
    }

    /** Publish/refresh dynamic shortcuts. Safe to call from onResume. */
    public static synchronized void refresh(Context context) {
        try {
            List<String> chosen = limit(collect());
            String digest = digest(chosen);
            Set<String> desired = new HashSet<>();
            for (String path : chosen) desired.add(idOf(path));

            // Compare the live shortcut set too: the launcher or the system
            // can drop dynamic shortcuts while the digest preference stays,
            // and the digest alone would then suppress every future publish.
            Set<String> current = new HashSet<>();
            for (ShortcutInfoCompat s : ShortcutManagerCompat.getDynamicShortcuts(context)) {
                String id = s.getId();
                if (id != null && isOurs(id)) current.add(id);
            }
            String last = appSettingsPrefs().getString(PREF_DIGEST, null);
            if (digest.equals(last) && desired.equals(current)) {
                return;
            }

            // Remove every shortcut we own (bookmarks + download + legacy organizer).
            List<String> oldIds = new ArrayList<>(current);
            if (!oldIds.isEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, oldIds);

            List<ShortcutInfoCompat> infos = new ArrayList<>();
            // Reuse the shared bookmark-shortcut artwork so the launcher icon
            // follows the same theme-pack-aware folder rendering as pinned
            // bookmark shortcuts instead of a second private palette.
            Bitmap icon = BookmarkShortcuts.render(context, FileIconSpec.FOLDER,
                    FileIconSpec.FOLDER.foreground(), FileIconSpec.FOLDER.background(),
                    true, null, false);
            IconCompat shortcutIcon = IconCompat.createWithBitmap(icon);
            for (String path : chosen) {
                String id = idOf(path);
                String label = isDownloadPath(path)
                        ? context.getString(R.string.download)
                        : labelOf(path);
                ShortcutInfoCompat info = new ShortcutInfoCompat.Builder(context, id)
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(shortcutIcon)
                        .setIntent(BookmarkShortcuts.intent(context, new File(path), true))
                        .build();
                infos.add(info);
            }
            if (!infos.isEmpty()) ShortcutManagerCompat.addDynamicShortcuts(context, infos);
            appSettingsPrefs().putString(PREF_DIGEST, digest);
        } catch (Throwable ignored) {
            // Shortcuts are optional; a launcher limitation must never break the app.
        }
    }

    private static boolean isOurs(String id) {
        return id.startsWith(BOOKMARK_PREFIX) || DOWNLOAD_ID.equals(id)
                || id.startsWith(LEGACY_ORGANIZER_PREFIX);
    }

    private static String labelOf(String path) {
        try {
            File f = SafFs.wrap(new File(path));
            String name = f.getName();
            if (name != null && !name.isEmpty()) return name;
            String display = SafFile.displayPathOf(f);
            return display != null ? display : path;
        } catch (Throwable ignored) {
            return path;
        }
    }

    private static String digest(List<String> paths) {
        // Bump ICON_VERSION whenever the published icon/appearance changes so
        // existing shortcuts are republished after an app update.
        final int ICON_VERSION = 5;
        StringBuilder b = new StringBuilder().append("v").append(ICON_VERSION).append('|');
        for (String path : paths) b.append(idOf(path)).append('|');
        return b.toString();
    }
}
