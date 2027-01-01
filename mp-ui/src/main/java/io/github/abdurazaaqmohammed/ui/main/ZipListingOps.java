package io.github.abdurazaaqmohammed.ui.main;

import android.text.TextUtils;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;

/** Zip read engine moved byte-identical from MainActivity; ZipRead record relocates with it. */
final class ZipListingOps {

    private ZipListingOps() {
    }

    /** True when the pane currently lists this exact archive location. */
    static boolean sameZipFolderShown(MainActivity main, File zipFile, String path, boolean pane1) {
    try {
        RecyclerView pane = main.paneView(pane1);
        if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter a) || !a.isInZip) return false;
        File shown = main.paneFolder(pane1);
        String inner = a.currentZipPath == null ? "" : a.currentZipPath;
        String target = path == null ? "" : path;
        return shown != null && zipFile != null
                && FileUtils.sameFile(shown, zipFile)
                && inner.equals(target);
    } catch (Exception e) {
        return false;
    }
    }

    /**
     * Background-safe half of an archive listing: entry scan + filter. Works
     * for every browsable archive format — zip via the central directory, the
     * other formats through {@link main.ArchiveBrowseUtil}.
     */
    static ZipRead readZipFolder(MainActivity main, File zipFile, String path, char[] password) throws IOException {
    List<ZipEntryInfo> entries = new ArrayList<>();
    ZipEntryInfo parent = null;
    boolean isZipLike = ArchiveBrowseUtil.isZipLike(zipFile);
    String[] nested = isZipLike ? ArchiveBrowseUtil.splitNestedPayloadPath(path) : null;
    if (nested != null) {
        String payloadZipPath = nested[0];
        String cacheKey = zipFile.getAbsolutePath() + "!" + payloadZipPath + ":" + zipFile.lastModified() + ":" + zipFile.length();
        io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.PayloadInfo info = io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.getCached(cacheKey);
        if (info == null) {
            try (InputStream raw = ZipCompat.openEntry(zipFile, payloadZipPath, password);
                 java.io.BufferedInputStream bis = new java.io.BufferedInputStream(raw)) {
                bis.mark(16);
                if (io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.isPayload(bis)) {
                    bis.reset();
                    info = io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.parse(bis, zipFile);
                    io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser.putCached(cacheKey, info);
                }
            } catch (Exception ignored) {
            }
        }
        if (info != null) {
            int lastSlash = payloadZipPath.lastIndexOf('/');
            String parentFull = lastSlash != -1 ? payloadZipPath.substring(0, lastSlash + 1) : "";
            parent = new ZipEntryInfo("..", parentFull, true, 0L, 0L, zipFile);
            entries.add(parent);
            for (io.github.abdurazaaqmohammed.util.archive.payload.PayloadEntry pe : info.partitions) {
                String pName = pe.getFileName();
                String fullEntryPath = payloadZipPath + "/" + pName;
                ZipEntryInfo infoEntry = new ZipEntryInfo(pName, fullEntryPath, false, pe.size, zipFile.lastModified(), zipFile);
                if (main.paneStateOps.isNotHidden(infoEntry)) entries.add(infoEntry);
            }
            return new ZipRead(entries, parent, ArchiveBrowseUtil.hasEncryptedEntries(zipFile), true);
        }
    }

    HashSet<String> seenDirs = new HashSet<>() {
    };
    {
        String parentPath = TextUtils.isEmpty(path) ? "" : path;
        if (!TextUtils.isEmpty(parentPath) && !parentPath.endsWith("/")) parentPath += "/";
        String parentFull = null;
        if (!TextUtils.isEmpty(path)) {
            String parentDir = new File(path).getParent();
            parentFull = (parentDir == null || parentDir.isEmpty())
                    ? "" : parentDir.replaceAll("/+$", "") + "/";
        }
        parent = new ZipEntryInfo("..", parentFull, true, 0L, 0L, zipFile);
        entries.add(parent);
        String prefix = parentPath;
        // Single pass: direct children are appended as they are met, and
        // child directories accumulate stats plus one synthetic entry.
        // The old code first materialized every entry of the whole
        // archive into a ZipEntryInfo list (on top of the list
        // listEntries already holds) before filtering - large archives
        // with 100k+ entries tripled their footprint here.
        Map<String, long[]> dirStats = new HashMap<>();
        Map<String, ZipEntryInfo> dirEntries = new HashMap<>();
        List<ArchiveBrowseUtil.RawEntry> rawEntries = ArchiveBrowseUtil.listEntries(zipFile, password);
        ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipFile);
        if (stagedSession != null && !stagedSession.isEmpty()) {
            rawEntries = ArchiveStagingStore.applyOverlay(stagedSession, rawEntries);
        }
        for (ArchiveBrowseUtil.RawEntry re : rawEntries) {
            String entryPath = re.path();
            if (!entryPath.startsWith(prefix) || entryPath.equals(prefix)) continue;
            boolean isDir = re.isDirectory();
            String rest = entryPath.substring(prefix.length());
            int nextSlash = rest.indexOf('/');
            if (nextSlash == -1) {
                String cleaned = isDir ? entryPath.replaceAll("/+$", "") : entryPath;
                String name = cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1);
                ZipEntryInfo info = new ZipEntryInfo(name, entryPath, isDir, re.size(), re.lastModified(), zipFile);
                if (main.paneStateOps.isNotHidden(info)) entries.add(info);
            } else {
                String childFullPath = prefix + rest.substring(0, nextSlash + 1);
                long[] st = dirStats.computeIfAbsent(childFullPath, k -> new long[2]);
                long s = re.size();
                if (s > 0) st[0] += s;
                long t = re.lastModified();
                if (t > st[1]) st[1] = t;
                if (seenDirs.add(childFullPath)) {
                    String cleaned = childFullPath.replaceAll("/+$", "");
                    ZipEntryInfo info2 = new ZipEntryInfo(
                            cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1),
                            childFullPath, true, 0L, 0L, zipFile);
                    dirEntries.put(childFullPath, info2);
                    if (main.paneStateOps.isNotHidden(info2)) entries.add(info2);
                }
            }
        }
        // Stats only settle once the scan is done; apply them to the
        // already-added directory rows.
        for (Map.Entry<String, long[]> e : dirStats.entrySet()) {
            ZipEntryInfo info2 = dirEntries.get(e.getKey());
            if (info2 != null) info2.setAggregated(e.getValue()[0], e.getValue()[1]);
        }
    }
    return new ZipRead(entries, parent, ArchiveBrowseUtil.hasEncryptedEntries(zipFile), isZipLike);
    }

    record ZipRead(List<ZipEntryInfo> entries, ZipEntryInfo parent, boolean passwordProtected, boolean archiveMutable) {}
}
