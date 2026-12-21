package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Environment;

import androidx.core.content.ContextCompat;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BookmarkStore;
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
    private static final String BOOKMARK_PREFIX = "folder_bookmark_";
    private static final String DOWNLOAD_ID = "folder_download";
    /** Old feature to retire. */
    private static final String LEGACY_ORGANIZER_PREFIX = "organizer_rule_";

    /** Max shortcuts we publish; launchers typically surface only the first few. */
    private static final int MAX = 4;
    /** Preference key holding the digest of the last published set (de-dup guard). */
    private static final String PREF_DIGEST = "folder_shortcuts_digest";

    private FolderShortcuts() {}

    private static String bookmarkId(String path) {
        // Shortcut ids must be stable and reasonably bounded; hash the path
        // instead of using the raw (possibly SAF-encoded, very long) path.
        return BOOKMARK_PREFIX + Integer.toHexString(path == null ? 0 : path.hashCode());
    }

    /** Collect folder paths to publish: user bookmarks first, then Download. */
    private static List<String> collect(Context context) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            BookmarkStore store = new BookmarkStore(context);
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

    /** Publish/refresh dynamic shortcuts. Safe to call from onResume. */
    public static synchronized void refresh(Context context) {
        try {
            List<String> paths = collect(context);
            String digest = digest(paths);
            String last = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(PREF_DIGEST, null);
            if (digest.equals(last)) {
                // A previous build may have published organizer shortcuts; purge them.
                removeLegacy(context);
                return;
            }

            // Remove every shortcut we own (bookmarks + download + legacy organizer).
            List<String> oldIds = new ArrayList<>();
            for (ShortcutInfoCompat s : ShortcutManagerCompat.getDynamicShortcuts(context)) {
                String id = s.getId();
                if (id != null && isOurs(id)) oldIds.add(id);
            }
            if (!oldIds.isEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, oldIds);

            List<ShortcutInfoCompat> infos = new ArrayList<>();
            int count = Math.min(MAX, paths.size());
            // Bitmap shortcut icons render reliably in launchers, unlike themed
            // vector resources. Bookmarks use a folder glyph; Download uses cloud.
            IconCompat folderIcon = badgeIcon(context, R.drawable.folder_24px);
            IconCompat downloadIcon = badgeIcon(context, R.drawable.cloud_download_24px);
            for (int i = 0; i < count; i++) {
                String path = paths.get(i);
                boolean isDownload = isDownloadPath(path);
                String id = isDownload ? DOWNLOAD_ID : bookmarkId(path);
                String label = isDownload ? context.getString(R.string.download) : labelOf(path);
                ShortcutInfoCompat info = new ShortcutInfoCompat.Builder(context, id)
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(isDownload ? downloadIcon : folderIcon)
                        .setIntent(BookmarkShortcuts.intent(context, new File(path), true))
                        .build();
                infos.add(info);
            }
            if (!infos.isEmpty()) ShortcutManagerCompat.addDynamicShortcuts(context, infos);
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putString(PREF_DIGEST, digest).apply();
        } catch (Throwable ignored) {
            // Shortcuts are optional; a launcher limitation must never break the app.
        }
    }

    /** Render a glyph into a bitmap shortcut icon with a solid badge. */
    private static IconCompat badgeIcon(Context context, int glyphRes) {
        final int size = 192;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // Rounded badge background so the glyph stays visible on any wallpaper.
        paint.setColor(0xFF37574F);
        canvas.drawRoundRect(new RectF(0, 0, size, size), size * 0.22f, size * 0.22f, paint);
        try {
            Drawable glyph = ContextCompat.getDrawable(context, glyphRes);
            if (glyph != null) {
                glyph = glyph.mutate();
                glyph.setTint(Color.WHITE);
                int inset = Math.round(size * 0.22f);
                glyph.setBounds(inset, inset, size - inset, size - inset);
                glyph.draw(canvas);
            }
        } catch (Throwable ignored) {
        }
        return IconCompat.createWithBitmap(bitmap);
    }

    private static boolean isOurs(String id) {
        return id.startsWith(BOOKMARK_PREFIX) || DOWNLOAD_ID.equals(id)
                || id.startsWith(LEGACY_ORGANIZER_PREFIX);
    }

    /** Even when the digest is unchanged, drop shortcuts from the retired feature. */
    private static void removeLegacy(Context context) {
        try {
            List<String> stale = new ArrayList<>();
            for (ShortcutInfoCompat s : ShortcutManagerCompat.getDynamicShortcuts(context)) {
                String id = s.getId();
                if (id != null && id.startsWith(LEGACY_ORGANIZER_PREFIX)) stale.add(id);
            }
            if (!stale.isEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, stale);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isDownloadPath(String path) {
        if (path == null) return false;
        try {
            File downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            return downloads != null && path.equals(downloads.getPath());
        } catch (Throwable ignored) {
            return false;
        }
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
        final int ICON_VERSION = 3;
        StringBuilder b = new StringBuilder().append("v").append(ICON_VERSION).append('|');
        int count = Math.min(MAX, paths.size());
        for (int i = 0; i < count; i++) b.append(paths.get(i)).append('|');
        return b.toString();
    }
}
