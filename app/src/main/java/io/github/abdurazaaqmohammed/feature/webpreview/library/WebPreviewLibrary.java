package io.github.abdurazaaqmohammed.feature.webpreview.library;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;

/**
 * Persistent JSON-backed Web Preview Library storing imported projects, metadata,
 * detection status, and recent preview history without duplicating original files.
 */
public final class WebPreviewLibrary {

    private static final String LIBRARY_FILE = "web_preview_library.json";
    private static final int MAX_RECENT = 8;

    private static final Object LOCK = new Object();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<WebProject>>() {}.getType();

    private final File storeFile;
    private List<WebProject> cache;

    public WebPreviewLibrary(Context context) {
        this(new File(context.getApplicationContext().getFilesDir(), LIBRARY_FILE));
    }

    public WebPreviewLibrary(File storeFile) {
        this.storeFile = storeFile;
    }

    public List<WebProject> getAllProjects() {
        synchronized (LOCK) {
            ensureLoaded();
            List<WebProject> copy = new ArrayList<>(cache);
            copy.sort(Comparator.comparingLong((WebProject p) -> Math.max(p.lastPreviewedTimestamp, p.importTimestamp)).reversed());
            return copy;
        }
    }

    public List<WebProject> getRecentProjects() {
        synchronized (LOCK) {
            ensureLoaded();
            List<WebProject> recent = new ArrayList<>();
            for (WebProject p : cache) {
                if (p.lastPreviewedTimestamp > 0) recent.add(p);
            }
            recent.sort(Comparator.comparingLong((WebProject p) -> p.lastPreviewedTimestamp).reversed());
            if (recent.size() > MAX_RECENT) {
                return new ArrayList<>(recent.subList(0, MAX_RECENT));
            }
            return recent;
        }
    }

    public List<WebProject> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<WebProject> all = getAllProjects();
        if (q.isEmpty()) return all;
        List<WebProject> filtered = new ArrayList<>();
        for (WebProject p : all) {
            boolean hit = containsIgnoreCase(p.displayName, q)
                    || containsIgnoreCase(p.entryPointRelativePath, q)
                    || containsIgnoreCase(p.originalPath, q)
                    || (p.type != null && p.type.name().toLowerCase(Locale.ROOT).contains(q));
            if (hit) filtered.add(p);
        }
        return filtered;
    }

    public WebProject findById(String id) {
        if (id == null) return null;
        synchronized (LOCK) {
            ensureLoaded();
            for (WebProject p : cache) {
                if (id.equals(p.id)) return p;
            }
            return null;
        }
    }

    public WebProject findByOriginalPath(String path, String subdir) {
        if (path == null) return null;
        String sub = subdir == null ? "" : subdir;
        synchronized (LOCK) {
            ensureLoaded();
            for (WebProject p : cache) {
                if (path.equals(p.originalPath) && sub.equals(p.archiveProjectSubdir == null ? "" : p.archiveProjectSubdir)) {
                    return p;
                }
            }
            return null;
        }
    }

    public void addOrUpdate(WebProject project) {
        if (project == null || project.id == null) return;
        synchronized (LOCK) {
            ensureLoaded();
            boolean replaced = false;
            for (int i = 0; i < cache.size(); i++) {
                if (project.id.equals(cache.get(i).id)) {
                    cache.set(i, project);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                cache.add(0, project);
            }
            persistLocked();
        }
    }

    public boolean remove(String id) {
        if (id == null) return false;
        synchronized (LOCK) {
            ensureLoaded();
            Iterator<WebProject> it = cache.iterator();
            while (it.hasNext()) {
                WebProject p = it.next();
                if (id.equals(p.id)) {
                    it.remove();
                    // Only delete temporary extracted workspace cache, NEVER original files
                    if (p.workspaceCachePath != null && !p.workspaceCachePath.isEmpty()) {
                        ArchiveProjectAnalyzer.deleteRecursively(new File(p.workspaceCachePath));
                    }
                    persistLocked();
                    return true;
                }
            }
            return false;
        }
    }

    public void rename(String id, String newName) {
        if (id == null || newName == null || newName.trim().isEmpty()) return;
        synchronized (LOCK) {
            ensureLoaded();
            for (WebProject p : cache) {
                if (id.equals(p.id)) {
                    p.displayName = newName.trim();
                    persistLocked();
                    return;
                }
            }
        }
    }

    public void setEntryPoint(String id, String relativeEntryPath) {
        if (id == null || relativeEntryPath == null || relativeEntryPath.trim().isEmpty()) return;
        synchronized (LOCK) {
            ensureLoaded();
            for (WebProject p : cache) {
                if (id.equals(p.id)) {
                    p.entryPointRelativePath = relativeEntryPath.trim();
                    persistLocked();
                    return;
                }
            }
        }
    }

    public void markPreviewed(String id) {
        if (id == null) return;
        synchronized (LOCK) {
            ensureLoaded();
            for (WebProject p : cache) {
                if (id.equals(p.id)) {
                    p.lastPreviewedTimestamp = System.currentTimeMillis();
                    persistLocked();
                    return;
                }
            }
        }
    }

    private void ensureLoaded() {
        if (cache != null) return;
        if (!storeFile.exists()) {
            cache = new ArrayList<>();
            return;
        }
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(storeFile), StandardCharsets.UTF_8)) {
            List<WebProject> loaded = GSON.fromJson(reader, LIST_TYPE);
            cache = loaded != null ? new ArrayList<>(loaded) : new ArrayList<>();
        } catch (Exception e) {
            cache = new ArrayList<>();
        }
    }

    private void persistLocked() {
        try {
            File parent = storeFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(storeFile), StandardCharsets.UTF_8)) {
                GSON.toJson(cache != null ? cache : Collections.emptyList(), LIST_TYPE, writer);
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean containsIgnoreCase(String field, String queryLower) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(queryLower);
    }
}
