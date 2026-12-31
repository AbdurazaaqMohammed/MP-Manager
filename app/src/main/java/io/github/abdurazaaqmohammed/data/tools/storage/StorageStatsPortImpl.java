package io.github.abdurazaaqmohammed.data.tools.storage;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;

import io.github.abdurazaaqmohammed.domain.tools.storage.DeleteSummary;
import io.github.abdurazaaqmohammed.domain.tools.storage.ElevatedDeletePort;
import io.github.abdurazaaqmohammed.domain.tools.storage.LargeFileEntry;
import io.github.abdurazaaqmohammed.domain.tools.storage.StorageScanListener;
import io.github.abdurazaaqmohammed.domain.tools.storage.StorageScanResult;
import io.github.abdurazaaqmohammed.domain.tools.storage.StorageStatsPort;
import io.github.abdurazaaqmohammed.domain.tools.storage.VolumeInfo;
import io.github.abdurazaaqmohammed.util.io.StorageUtil;

/** Storage statistics, scan, and file deletion adapter delegating existing helpers. */
public final class StorageStatsPortImpl implements StorageStatsPort {
    private static final List<String> BUCKET_NAMES = Arrays.asList(
            "Images", "Videos", "Audio", "Documents", "Archives", "APKs", "Other");
    private static final long LARGE_FILE_MIN_BYTES = 1024L * 1024L;
    private static final int MAX_LARGE_FILES = 40;
    private static final int MAX_VISITED_DIRS = 400000;
    private static final int PROGRESS_EVERY_DIRS = 400;

    private final Context appContext;
    private final ElevatedDeletePort elevated;

    public StorageStatsPortImpl(android.content.Context context, ElevatedDeletePort elevated) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.elevated = elevated;
    }

    @Override
    public List<VolumeInfo> listVolumes() {
        List<StorageUtil.StorageInfo> infos = StorageUtil.getStorageInfos(appContext);
        List<VolumeInfo> out = new ArrayList<>();
        if (infos == null) return out;
        for (StorageUtil.StorageInfo si : infos) {
            if (si == null) continue;
            out.add(new VolumeInfo(si.name, si.path, si.totalBytes, si.freeBytes, si.usedBytes,
                    si.description, si.volumeUuid, si.grantedTreeUri));
        }
        return out;
    }

    @Override
    public StorageScanResult scanExternalStorage() {
        return scanExternalStorage(null);
    }

    @Override
    public StorageScanResult scanExternalStorage(StorageScanListener listener) {
        Map<String, Long> buckets = new LinkedHashMap<>();
        for (String name : BUCKET_NAMES) buckets.put(name, 0L);
        PriorityQueue<LargeFileEntry> top = new PriorityQueue<>(MAX_LARGE_FILES,
                (LargeFileEntry a, LargeFileEntry b) -> Long.compare(a.size, b.size));
        long totalFiles = 0L;
        boolean cancelled = false;
        try {
            File rootDir = Environment.getExternalStorageDirectory();
            Deque<File> stack = new ArrayDeque<>();
            if (rootDir != null) stack.push(rootDir);
            int visited = 0;
            while (!stack.isEmpty() && !isCancelled(listener) && visited < MAX_VISITED_DIRS) {
                File dir = stack.pop();
                File[] kids;
                try {
                    kids = dir.listFiles();
                } catch (Exception e) {
                    continue;
                }
                if (kids == null) continue;
                for (File kid : kids) {
                    if (isCancelled(listener)) {
                        cancelled = true;
                        break;
                    }
                    try {
                        if (kid.isDirectory()) {
                            if (!isSymlink(kid)) stack.push(kid);
                        } else {
                            long len = kid.length();
                            totalFiles++;
                            String bucket = bucketForFileName(kid.getName());
                            buckets.put(bucket, buckets.get(bucket) + len);
                            if (len > LARGE_FILE_MIN_BYTES) {
                                if (top.size() < MAX_LARGE_FILES) {
                                    top.offer(new LargeFileEntry(kid, len, bucket));
                                } else if (top.peek() != null && len > top.peek().size) {
                                    top.poll();
                                    top.offer(new LargeFileEntry(kid, len, bucket));
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                visited++;
                if (visited % PROGRESS_EVERY_DIRS == 0 && listener != null) {
                    listener.onProgress(totalFiles);
                }
            }
        } catch (Exception ignored) {
        }
        if (isCancelled(listener)) cancelled = true;
        List<LargeFileEntry> sorted = new ArrayList<>(top);
        sorted.sort((a, b) -> Long.compare(b.size, a.size));
        long grand = 0L;
        for (Long value : buckets.values()) {
            if (value != null) grand += value;
        }
        return new StorageScanResult(totalFiles, buckets, grand, sorted, cancelled);
    }

    private static boolean isCancelled(StorageScanListener listener) {
        return listener != null && listener.isCancelled();
    }

    private boolean isSymlink(File file) {
        try {
            File canon = Build.VERSION.SDK_INT >= 26
                    ? file.getCanonicalFile() : new File(file.getCanonicalPath());
            File parent = file.getAbsoluteFile().getParentFile();
            return parent != null && !canon.getParent().equals(parent.getCanonicalPath());
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String bucketForFileName(String fileName) {
        String n = fileName == null ? "" : fileName.toLowerCase(Locale.US);
        int dot = n.lastIndexOf('.');
        String ext = dot >= 0 ? n.substring(dot + 1) : "";
        if (isExt(ext, new String[]{"jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg", "raw", "dng"})) {
            return "Images";
        }
        if (isExt(ext, new String[]{"mp4", "mkv", "webm", "avi", "mov", "3gp", "ts", "m2ts", "flv"})) {
            return "Videos";
        }
        if (isExt(ext, new String[]{"mp3", "wav", "ogg", "flac", "m4a", "aac", "opus", "mid", "midi"})) {
            return "Audio";
        }
        if (isExt(ext, new String[]{"pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv",
                "epub", "rtf", "odt"})) {
            return "Documents";
        }
        if (isExt(ext, new String[]{"zip", "rar", "7z", "tar", "gz", "bz2", "xz"})) return "Archives";
        if (isExt(ext, new String[]{"apk", "apks", "xapk"})) return "APKs";
        return "Other";
    }

    private boolean isExt(String ext, String[] list) {
        for (String s : list) if (s.equals(ext)) return true;
        return false;
    }

    @Override
    public boolean deleteFile(File file) {
        if (file == null) return false;
        try {
            elevated.deleteElevated(file.getAbsolutePath());
        } catch (Exception ignored) {
        }
        if (file.exists()) {
            try {
                file.delete();
            } catch (Exception ignored) {
            }
        }
        return !file.exists();
    }

    @Override
    public DeleteSummary deleteFiles(List<File> files) {
        List<File> targets = files == null ? new ArrayList<File>() : files;
        int ok = 0;
        List<String> failed = new ArrayList<>();
        for (File file : targets) {
            if (deleteFile(file)) {
                ok++;
            } else if (file != null) {
                failed.add(file.getAbsolutePath());
            }
        }
        return new DeleteSummary(ok, targets.size(), failed);
    }
}
