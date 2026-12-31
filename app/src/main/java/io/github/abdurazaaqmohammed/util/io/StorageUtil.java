package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

public class StorageUtil {

    /** Storage texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<StorageTexts> texts =
            () -> { throw new IllegalStateException("StorageTexts not bound"); };

    /** Binds the storage texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<StorageTexts> supplier) { texts = supplier; }

    /** Authority of Android's physical external storage DocumentsProvider. */
    public static final String EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents";

    public static class StorageInfo {
        public String name;
        public String path;
        public long totalBytes;
        public long freeBytes;
        public long usedBytes;
        /** Optional description for a pinned network volume with unknown capacity. */
        public String description;
        /** Filesystem UUID for a removable or non-primary volume, null for primary/internal rows. */
        public String volumeUuid;
        /** Persisted SAF tree grant that can open this volume without direct path access. */
        public String grantedTreeUri;

        public int usedPercent() {
            if (totalBytes <= 0) return 0;
            return (int) Math.max(0, Math.min(100, usedBytes * 100.0 / totalBytes));
        }
    }

    /** True when the app can open and list a local directory through File APIs without root. */
    public static boolean isDirectFolderUsable(File dir) {
        if (dir == null) return false;
        try {
            return dir.isDirectory() && dir.canRead() && dir.list() != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    static String volumeRootDocId(String uuid) {
        return uuid + ":";
    }

    static boolean isTreeDocIdForVolume(String docId, String uuid) {
        if (docId == null || uuid == null || uuid.isEmpty()) return false;
        return docId.equals(uuid) || docId.startsWith(volumeRootDocId(uuid));
    }

    /** Derives /storage/<uuid> from an app-specific external files directory path. */
    static String volumeRootFromAppSpecificDir(String path) {
        if (path == null) return null;
        int idx = path.indexOf("/Android/data/");
        if (idx <= 0) return null;
        String root = path.substring(0, idx);
        return root.startsWith("/storage/") || root.startsWith("/mnt/") ? root : null;
    }

    static String uuidFromStorageRoot(String rootPath) {
        if (rootPath == null) return null;
        int slash = rootPath.lastIndexOf('/');
        if (slash < 0 || slash == rootPath.length() - 1) return null;
        if (!"/storage".equals(rootPath.substring(0, slash))) return null;
        String name = rootPath.substring(slash + 1);
        if ("emulated".equalsIgnoreCase(name) || "self".equalsIgnoreCase(name)) return null;
        return name;
    }

    private static String safeUuid(StorageVolume vol) {
        try {
            String uuid = vol.getUuid();
            return TextUtils.isEmpty(uuid) ? null : uuid;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean safeIsPrimary(StorageVolume vol) {
        try {
            return vol.isPrimary();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isMountedVolume(StorageVolume vol) {
        try {
            String state = vol.getState();
            return state == null || Environment.MEDIA_MOUNTED.equals(state)
                    || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static File legacyVolumeDir(StorageVolume vol) {
        if (Build.VERSION.SDK_INT >= 30) return null;
        try {
            Object path = StorageVolume.class.getMethod("getPath").invoke(vol);
            return path instanceof String && !TextUtils.isEmpty((String) path)
                    ? new File((String) path) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static File modernVolumeDir(StorageVolume vol) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                return vol.getDirectory();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static void collectAppVisibleVolumeRoots(Context ctx, Map<String, File> byPath,
                                                     Map<String, File> byUuid) {
        try {
            File[] dirs = ctx.getExternalFilesDirs(null);
            if (dirs == null) return;
            for (File appDir : dirs) {
                if (appDir == null) continue;
                String root = volumeRootFromAppSpecificDir(appDir.getAbsolutePath());
                if (root == null) continue;
                String state = Environment.getExternalStorageState(appDir);
                if (!Environment.MEDIA_MOUNTED.equals(state)
                        && !Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) continue;
                File rootDir = new File(root);
                byPath.putIfAbsent(root, rootDir);
                String uuid = uuidFromStorageRoot(root);
                if (uuid != null) byUuid.putIfAbsent(uuid, rootDir);
            }
        } catch (Exception ignored) {
        }
    }

    private static File resolveVolumeDirectory(Context ctx, StorageVolume vol, String uuid,
                                               Map<String, File> inferredByUuid) {
        List<File> candidates = new ArrayList<>();
        File modern = modernVolumeDir(vol);
        if (modern != null) candidates.add(modern);
        if (uuid != null) candidates.add(new File("/storage/" + uuid));
        File legacy = legacyVolumeDir(vol);
        if (legacy != null) candidates.add(legacy);
        if (uuid != null && inferredByUuid.containsKey(uuid)) candidates.add(inferredByUuid.get(uuid));
        if (uuid != null) candidates.add(new File("/mnt/media_rw/" + uuid));

        boolean privileged = PrivilegeManager.Files.fileOpsOn(ctx);
        for (File candidate : candidates) {
            if (isDirectFolderUsable(candidate)
                    || (privileged && PrivilegeManager.Files.exists(ctx, candidate.getAbsolutePath()))) {
                return candidate;
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private static String findGrantedTreeUriForVolume(Context ctx, String uuid) {
        if (uuid == null || uuid.isEmpty()) return null;
        try {
            List<UriPermission> grants = ctx.getContentResolver().getPersistedUriPermissions();
            String bestUri = null;
            int bestDocLength = Integer.MAX_VALUE;
            for (UriPermission grant : grants) {
                if (grant == null || !grant.isReadPermission()) continue;
                Uri uri = grant.getUri();
                if (uri == null || !EXTERNAL_STORAGE_AUTHORITY.equals(uri.getAuthority())) continue;
                String docId = DocumentsContract.getTreeDocumentId(uri);
                if (isTreeDocIdForVolume(docId, uuid) && docId != null
                        && docId.length() < bestDocLength) {
                    bestDocLength = docId.length();
                    bestUri = uri.toString();
                }
            }
            return bestUri;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void addVolumeInfo(Context ctx, List<StorageInfo> out, File dir, String uuid,
                                      boolean isPrimary, String label) {
        StorageInfo si = new StorageInfo();
        si.path = dir.getAbsolutePath();
        si.volumeUuid = isPrimary ? null : uuid;
        si.name = label != null ? label : texts.get().storage();
        si.grantedTreeUri = isPrimary ? null : findGrantedTreeUriForVolume(ctx, uuid);
        boolean usable = isDirectFolderUsable(dir)
                || PrivilegeManager.Files.fileOpsOn(ctx);
        if (usable || isPrimary) {
            fillStorageBytes(ctx, si);
        } else {
            si.totalBytes = -1;
            si.usedBytes = -1;
            si.freeBytes = -1;
            si.description = si.grantedTreeUri != null
                    ? texts.get().documentsBacked() : texts.get().grantAccessHint();
        }
        out.add(si);
    }

    public static List<StorageInfo> getStorageInfos(@NonNull Context ctx) {
        List<StorageInfo> list = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= 21) {
            Map<String, File> inferredByPath = new LinkedHashMap<>();
            Map<String, File> inferredByUuid = new LinkedHashMap<>();
            collectAppVisibleVolumeRoots(ctx, inferredByPath, inferredByUuid);
            Set<String> addedPaths = new HashSet<>();
            Set<String> addedUuids = new HashSet<>();

            StorageManager sm = (StorageManager) ctx.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) {
                for (StorageVolume vol : sm.getStorageVolumes()) {
                    if (!isMountedVolume(vol)) continue;
                    boolean isPrimary = safeIsPrimary(vol);
                    String uuid = safeUuid(vol);
                    File dir = resolveVolumeDirectory(ctx, vol, uuid, inferredByUuid);
                    if (dir == null) continue;
                    String path = dir.getAbsolutePath();
                    if (!isPrimary) {
                        if (uuid != null && !addedUuids.add(uuid)) continue;
                        if (!addedPaths.add(path)) continue;
                    } else {
                        addedPaths.add(path);
                    }

                    String label;
                    if (isPrimary) {
                        label = texts.get().internalStorage();
                    } else {
                        CharSequence desc = null;
                        try {
                            desc = vol.getDescription(ctx);
                        } catch (Exception ignored) {
                        }
                        label = TextUtils.isEmpty(desc) ? texts.get().storage() : desc.toString();
                    }
                    addVolumeInfo(ctx, list, dir, uuid, isPrimary, label);
                }
            }

            // Also surface mounted volumes visible through getExternalFilesDirs even if
            // StorageManager omitted them (e.g. scoped-storage restricted secondary volumes).
            for (Map.Entry<String, File> entry : inferredByPath.entrySet()) {
                String path = entry.getKey();
                String uuid = uuidFromStorageRoot(path);
                if (uuid == null || addedPaths.contains(path)) continue;
                if (!addedUuids.add(uuid)) continue;
                addedPaths.add(path);
                addVolumeInfo(ctx, list, entry.getValue(), uuid, false, uuid);
            }
        } else {
            // Fallback for older devices (basic)
            StorageInfo internal = new StorageInfo();
            internal.name = texts.get().internalStorage();
            internal.path = Environment.getExternalStorageDirectory().getPath();
            StatFs s = new StatFs(internal.path);
            long bs = s.getBlockSizeLong();
            internal.totalBytes = bs * s.getBlockCountLong();
            internal.freeBytes = bs * s.getAvailableBlocksLong();
            internal.usedBytes = internal.totalBytes - internal.freeBytes;
            list.add(internal);

            File rootDirectory = Environment.getRootDirectory();
            StorageInfo sys = new StorageInfo();
            sys.name = texts.get().system();
            sys.path = rootDirectory.getPath();
            StatFs s2 = new StatFs(sys.path);
            long bs2 = s2.getBlockSizeLong();
            sys.totalBytes = bs2 * s2.getBlockCountLong();
            sys.freeBytes = bs2 * s2.getAvailableBlocksLong();
            sys.usedBytes = sys.totalBytes - sys.freeBytes;
            list.add(sys);
        }

        try {
            if (PrivilegeManager.Files.fileOpsOn(ctx)) {
                // Discover additional OTG mounts under /mnt/media_rw directly via root
                File[] mediaRwList = PrivilegeManager.Files.listWithStat(ctx, "/mnt/media_rw");
                if (mediaRwList != null) {
                    for (File m : mediaRwList) {
                        String mName = m.getName();
                        // Ignore known non-OTG dummy mount directories
                        if ("sdcard".equalsIgnoreCase(mName) || "usb1".equalsIgnoreCase(mName) || "usb2".equalsIgnoreCase(mName) || "emulated".equalsIgnoreCase(mName)) {
                            continue;
                        }
                        String mPath = m.getAbsolutePath();
                        boolean alreadyAdded = false;
                        for (StorageInfo existing : list) {
                            if (mPath.equals(existing.path) || (existing.path != null && (existing.path.endsWith("/" + mName) || existing.path.contains(mName)))) {
                                alreadyAdded = true;
                                break;
                            }
                        }
                        if (!alreadyAdded) {
                            StorageInfo otg = new StorageInfo();
                            otg.name = "USB Storage (" + mName + ")";
                            // Prefer standard /storage/[UUID] if it exists/can be resolved
                            File storageCandidate = new File("/storage/" + mName);
                            if (storageCandidate.exists() || PrivilegeManager.Files.exists(ctx, storageCandidate.getAbsolutePath())) {
                                otg.path = storageCandidate.getAbsolutePath();
                            } else {
                                otg.path = mPath;
                            }

                            fillStorageBytes(ctx, otg);
                            // Only include if it has actual capacity or contains files
                            if (otg.totalBytes > 0 && !containsPath(list, otg.path)) {
                                list.add(otg);
                            }
                        }
                    }
                }

                StorageInfo root = new StorageInfo();
                root.name = "Root (/)";
                root.path = "/";
                fillStorageBytes(ctx, root);
                list.add(root);
            }
        } catch (Exception ignored) {
        }

        return list;
    }

    private static boolean containsPath(List<StorageInfo> list, String path) {
        if (path == null) return false;
        for (StorageInfo si : list) {
            if (si != null && path.equals(si.path)) return true;
        }
        return false;
    }

    private static void fillStorageBytes(Context ctx, StorageInfo si) {
        if (si == null || si.path == null) return;
        try {
            StatFs s = new StatFs(si.path);
            long bs = s.getBlockSizeLong();
            si.totalBytes = bs * s.getBlockCountLong();
            si.freeBytes = bs * s.getAvailableBlocksLong();
            si.usedBytes = si.totalBytes - si.freeBytes;
            if (si.totalBytes > 0) return;
        } catch (Exception ignored) {
        }

        // Fallback for root-protected paths like /mnt/media_rw/... or /
        if (PrivilegeManager.Files.fileOpsOn(ctx)) {
            try {
                if (PrivilegeManager.Root.isRootMode(ctx)) {
                    ShellSession.ShellResult r = PrivilegeManager.Root.execute(ctx, "toybox stat -f -c '%b %a %s' " + ShellQuote.escapeShellArg(si.path) + " 2>/dev/null || stat -f -c '%b %a %s' " + ShellQuote.escapeShellArg(si.path) + " 2>/dev/null", 5);
                    if (r.isSuccess() && r.output() != null && !r.output().trim().isEmpty()) {
                        String[] parts = r.output().trim().split("\\s+");
                        if (parts.length >= 3) {
                            long totalBlocks = Long.parseLong(parts[0]);
                            long freeBlocks = Long.parseLong(parts[1]);
                            long blockSize = Long.parseLong(parts[2]);
                            si.totalBytes = blockSize * totalBlocks;
                            si.freeBytes = blockSize * freeBlocks;
                            si.usedBytes = Math.max(0, si.totalBytes - si.freeBytes);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    public static void populateStorageUI(@NonNull MainActivity ctx, @NonNull LinearLayout storageContainer) {
        storageContainer.removeAllViews();

        List<StorageInfo> infos = getStorageInfos(ctx);
        LayoutInflater inflater = LayoutInflater.from(ctx);

        if (infos.isEmpty()) {
            TextView tv = new TextView(ctx);
            AppFont.applyTo(tv);
            tv.setText(texts.get().noMountedStorageFound());
            storageContainer.addView(tv);
            return;
        }

        for (StorageInfo si : infos) {
            View row = inflater.inflate(R.layout.item_storage, storageContainer, false);
            row.setOnClickListener(v -> ctx.runFromDrawer(GravityCompat.START, () ->
                    ctx.loadFolderInPane(new File(si.path), ctx.lastPaneSelected == 1)));
            row.setOnLongClickListener(v -> {
                String s = texts.get().manageStorage();
                PopupMenus.show(v, menu -> {
                    menu.add(s);
                    menu.add(texts.get().openLocation());
                }, item -> {
                    if (s.equals(item.getTitle().toString())) {
                        ctx.runFromDrawer(GravityCompat.START, () ->
                                ctx.startActivity(new Intent(ctx, StorageManagerActivity.class)));
                    } else {
                        ctx.runFromDrawer(GravityCompat.START, () ->
                                ctx.loadFolderInPane(new File(si.path), ctx.lastPaneSelected == 1));
                    }
                    return true;
                });
                return true;
            });
            TextView tvName = row.findViewById(R.id.tvStorageName);
            ProgressBar pb = row.findViewById(R.id.pbUsed);
            TextView tvUsedFree = row.findViewById(R.id.tvUsedFree);
            AppFont.applyTo(tvName);
            AppFont.applyTo(tvUsedFree);

            tvName.setText(si.name);
            pb.setProgress(si.usedPercent());

            tvUsedFree.setText(String.format(texts.get().used(), FileSize.getHumanReadableFileSize(si.usedBytes), FileSize.getHumanReadableFileSize(si.freeBytes)));
            TextView tvPercent = row.findViewById(R.id.tvUsedPercent);
            AppFont.applyTo(tvPercent);

            int usedPct = si.usedPercent();
            pb.setProgress(usedPct);
            tvPercent.setText(String.format(texts.get().usedPct(), usedPct));
            storageContainer.addView(row);
        }
    }
}
