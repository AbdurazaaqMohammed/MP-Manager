package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Zip entry extract engine: single-entry and batched folder extraction. */
final class ZipExtractHelper {

    private final FileOperationsHelper host;

    ZipExtractHelper(FileOperationsHelper host) {
        this.host = host;
    }
    void extractZipEntry(ZipEntryInfo zipEntry, File destinationFolder, String targetName) throws IOException {
        String zipEntryPath = zipEntry.getFullPath();
        if (zipEntryPath == null) return;
        File zipFile = zipEntry.getZipFile();
        String entryName = (targetName != null && !targetName.isEmpty()) ? targetName : zipEntry.getName();
        // Entries are written under the display name only, so a file inside
        // "docs/" does not land in destination/docs/.
        if (zipEntry.isDirectory()) {
            String prefix = zipEntryPath.endsWith("/") ? zipEntryPath : zipEntryPath + "/";
            ArchiveStagingSession srcSession = ArchiveStagingStore.getSession(zipFile);
            if (srcSession != null && !srcSession.isEmpty()) {
                List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                        zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(srcSession, baseEntries);
                Map<String, File> extractTargets = new LinkedHashMap<>();
                Map<File, File> stagedCopies = new LinkedHashMap<>();
                List<File> emptyFoldersToCreate = new ArrayList<>();
                for (ArchiveBrowseUtil.RawEntry re : overlay) {
                    String name = re.path();
                    if (!name.startsWith(prefix)) continue;
                    String rel = name.substring(prefix.length());
                    if (rel.isEmpty()) continue;
                    if (re.isDirectory()) {
                        if (!ZipEntryPathUtils.hasRawDescendant(overlay, ZipEntryPathUtils.normalizeEntryPath(name))) {
                            emptyFoldersToCreate.add(new File(destinationFolder, entryName + "/" + rel));
                        }
                        continue;
                    }
                    File target = new File(destinationFolder, entryName + "/" + rel);
                    ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(srcSession, baseEntries, name);
                    if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                        stagedCopies.put(resolved.stagedPayloadFile(), target);
                    } else {
                        String origin = resolved != null && resolved.originBasePath() != null
                                ? resolved.originBasePath() : name;
                        extractTargets.put(origin, target);
                    }
                }
                if (extractTargets.isEmpty() && stagedCopies.isEmpty()) {
                    //noinspection ResultOfMethodCallIgnored
                    new File(destinationFolder, entryName).mkdirs();
                    for (File d : emptyFoldersToCreate) //noinspection ResultOfMethodCallIgnored
                        d.mkdirs();
                    return;
                }
                if (!extractTargets.isEmpty()) {
                    ArchivePasswordPrompt.runWithPassword(host.context, zipFile, true, null, pw -> {
                        for (File target : extractTargets.values()) {
                            if (target.exists()) RecycleBin.moveToBin(host.context, target, "overwrite");
                        }
                        ArchiveBrowseUtil.extractEntries(zipFile, extractTargets, pw, host.transferListener());
                    });
                }
                for (Map.Entry<File, File> sc : stagedCopies.entrySet()) {
                    File target = sc.getValue();
                    if (target.getParentFile() != null) //noinspection ResultOfMethodCallIgnored
                        target.getParentFile().mkdirs();
                    if (target.exists()) RecycleBin.moveToBin(host.context, target, "overwrite");
                    FileUtils.copyFile(sc.getKey(), target);
                }
                for (File d : emptyFoldersToCreate) //noinspection ResultOfMethodCallIgnored
                    d.mkdirs();
                return;
            }
            Map<String, File> targets = new LinkedHashMap<>();
            for (ArchiveBrowseUtil.RawEntry re : ArchiveBrowseUtil.listEntries(zipFile)) {
                String name = re.path();
                if (!name.startsWith(prefix) || re.isDirectory()) continue;
                File target = new File(destinationFolder, entryName + "/" + name.substring(prefix.length()));
                targets.put(name, target);
            }
            if (targets.isEmpty()) {
                //noinspection ResultOfMethodCallIgnored
                new File(destinationFolder, entryName).mkdirs();
                return;
            }
            ArchivePasswordPrompt.runWithPassword(host.context, zipFile, true, null, pw -> {
                for (File target : targets.values()) {
                    if (target.exists()) {
                        RecycleBin.moveToBin(host.context, target, "overwrite");
                    }
                }
                ArchiveBrowseUtil.extractEntries(zipFile, targets, pw, host.transferListener());
            });
        } else {
            File target = new File(destinationFolder, entryName);
            ArchiveStagingSession srcSession = ArchiveStagingStore.getSession(zipFile);
            if (srcSession != null && !srcSession.isEmpty()) {
                List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                        zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(srcSession, baseEntries, zipEntryPath);
                if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                    if (target.exists()) {
                        RecycleBin.moveToBin(host.context, target, "overwrite");
                    }
                    FileUtils.copyFile(resolved.stagedPayloadFile(), target);
                    return;
                }
                String origin = resolved != null && resolved.originBasePath() != null
                        ? resolved.originBasePath() : zipEntryPath;
                ArchivePasswordPrompt.runWithPassword(host.context, zipFile, true, null, pw -> {
                    if (target.exists()) {
                        RecycleBin.moveToBin(host.context, target, "overwrite");
                    }
                    ArchiveBrowseUtil.extractEntry(zipFile, origin, target, pw);
                });
                return;
            }
            ArchivePasswordPrompt.runWithPassword(host.context, zipFile, true, null, pw -> {
                if (target.exists()) {
                    RecycleBin.moveToBin(host.context, target, "overwrite");
                }
                ArchiveBrowseUtil.extractEntry(zipFile, zipEntryPath, target, pw);
            });
        }
    }
}
