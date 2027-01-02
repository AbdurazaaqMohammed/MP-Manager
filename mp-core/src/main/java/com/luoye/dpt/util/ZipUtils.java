package com.luoye.dpt.util;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import com.luoye.dpt.config.Const;
import com.luoye.dpt.task.ThreadPool;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionMethod;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.FilterOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipUtils {
    private static final List<String> defaultStoreList = Arrays.asList(
            "assets/" + Const.KEY_SHELL_CONFIG_STORE_NAME,
            "assets/" + Const.KEY_DEXES_STORE_NAME,
            "assets/" + Const.KEY_CODE_ITEM_STORE_NAME
    );

    private static final List<String> biggerFileList = Arrays.asList(
            "assets/" + Const.KEY_CODE_ITEM_STORE_NAME
    );

    private static final String META_INF_NAME = "META-INF";

    /**
     * Signature files under META-INF must be dropped before re-sign,
     * but META-INF/services (ServiceLoader) and other resources must be kept.
     */
    private static boolean isSignatureMetaInfFile(String entryName) {
        String name = entryName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        String fileName = slash >= 0 ? name.substring(slash + 1) : name;
        String upper = fileName.toUpperCase(Locale.US);
        return upper.equals("MANIFEST.MF")
                || upper.endsWith(".SF")
                || upper.endsWith(".RSA")
                || upper.endsWith(".DSA")
                || upper.endsWith(".EC");
    }

    /**
     * don not compress file list
     */
    private static final List<String> doNotCompress = new ArrayList<>(defaultStoreList);
    /**
     * when unzip apk on window, the file name maybe conflict.
     * this is fix it
     */
    private static final Map<String, String> resConflictFiles = new HashMap<>();
    private static final HashMap<String, CompressionMethod> compressedLevelMap = new HashMap<>();
    private static final String RENAME_SUFFIX = ".renamed";

    private static void setCompressionMethod(String fileName,ZipParameters zipParameters) {
        if (compressedLevelMap.containsKey(fileName)) {
            zipParameters.setCompressionMethod(compressedLevelMap.get(fileName));
        }
        if(defaultStoreList.contains(fileName)) {
            zipParameters.setCompressionMethod(CompressionMethod.STORE);
        }
    }

    private static void addEntry(ZipFile zipFile,String rootDir,File parent) throws IOException{
        ZipParameters zipParameters = new ZipParameters();
        if(parent.isDirectory()) {
            File[] list = parent.listFiles();
            if(list == null) {
                return;
            }
            if (list.length > 0) {
                for (File f : list) {
                    if (f.isDirectory()) {
                        addEntry(zipFile, rootDir, f);
                    } else {
                        String entryName = f.getAbsolutePath().replace(rootDir,"").substring(1);
                        entryName = entryName.replaceAll("\\\\","/");
                        File entryFile = new File(entryName);
                        zipParameters.setRootFolderNameInZip(entryFile.getParent());
                        setCompressionMethod(entryName, zipParameters);
                        zipFile.addFile(f.getAbsoluteFile(), zipParameters);
                    }
                }
            } else {
                String entryName = parent.getAbsolutePath().replace(rootDir,"").substring(1);
                entryName = entryName.replaceAll("\\\\","/");
                File entryFile = new File(entryName);
                zipParameters.setRootFolderNameInZip(entryFile.getParent());
                setCompressionMethod(entryName, zipParameters);
                zipFile.addFolder(parent, zipParameters);
            }
        }
        else {
            String entryName = parent.getAbsolutePath().replace(rootDir,"").substring(1);
            entryName = entryName.replaceAll("\\\\","/");
            File entryFile = new File(entryName);
            zipParameters.setRootFolderNameInZip(entryFile.getParent());
            setCompressionMethod(entryName, zipParameters);
            zipFile.addFile(parent, zipParameters);
        }
    }
    /**
     * Compress files to apk
     */
    public static void compressToApk(String srcDir, String destFile) {
        ZipFile zipFile = null;
        try {
            zipFile = new ZipFile(destFile);
            File dir = new File(srcDir);
            addEntry(zipFile, dir.getAbsolutePath(), dir);
            List<FileHeader> fileHeaders = zipFile.getFileHeaders();
            for (FileHeader fileHeader : fileHeaders) {
                String fileName = fileHeader.getFileName();
                if (fileName.contains(RENAME_SUFFIX)) {
                    String newFileName = fileName.replaceAll(RENAME_SUFFIX + "\\d+$", "");
                    zipFile.renameFile(fileHeader, newFileName);
                    LogUtils.noisy("compress file name restore: %s -> %s", fileName, newFileName);
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zipFile);
        }
    }

    private static void writeZipEntry(ZipInputStream zipInputStream, String targetFilePath) {
        FileOutputStream fos = null;
        try {
            File targetFile = new File(targetFilePath);
            if (!targetFile.getParentFile()
                           .exists()) {
                targetFile.getParentFile()
                          .mkdirs();
            }
            fos = new FileOutputStream(targetFile);
            int len = 0;
            byte[] buf = new byte[65536];
            while ((len = zipInputStream.read(buf)) != -1) {
                fos.write(buf, 0, len);
            }
        } catch (IOException e) {
            LogUtils.error("writeZipEntry err = %s", e);
        } finally {
            IoUtils.close(fos);
        }
    }

    /**
     * Unzip apk
     */
    public static void extractAPK(String zipFilePath, String destDir) {
        ZipInputStream zipInputStream = null;
        Map<String, Integer> zipEntryNameMap = new HashMap<>();
        try {
            zipInputStream = new ZipInputStream(new FileInputStream(zipFilePath));
            ZipEntry zipEntry = null;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {

                String zipEntryName = zipEntry.getName();

                CompressionMethod compressionMethod = CompressionMethod.getCompressionMethodFromCode(zipEntry.getMethod());

                compressedLevelMap.put(zipEntryName, compressionMethod);

                String lowerCase = zipEntryName.toLowerCase(Locale.US);
                String finalFileName = zipEntryName;
                if (zipEntryNameMap.get(lowerCase) != null) {
                    int num = zipEntryNameMap.get(lowerCase) + 1;
                    finalFileName = zipEntryName + RENAME_SUFFIX + num;
                    zipEntryNameMap.put(lowerCase, num);
                } else {
                    zipEntryNameMap.put(lowerCase, 0);
                }
                writeZipEntry(zipInputStream, destDir + File.separator + finalFileName);

            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zipInputStream);
        }
    }

    /**
     * Unzip a file
     */
    public static void extractFile(String zipFilePath, String fileName, String destDir) {
        ZipFile zipFile = null;
        try {
            zipFile = new ZipFile(zipFilePath);
            FileHeader fileHeader = zipFile.getFileHeader(fileName);
            zipFile.extractFile(fileHeader, destDir);
        } catch (ZipException e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zipFile);
        }
    }

    /** Stores files uncompressed with 4-byte alignment (used for the dex archive). */
    public static void storeFiles(List<File> files, String destFile, ProgressListener listener) {
        if (files == null) {
            return;
        }
        try (CountingOutputStream counting = new CountingOutputStream(new BufferedOutputStream(new FileOutputStream(destFile), 65536));
             ZipOutputStream zos = new ZipOutputStream(counting)) {
            zos.setLevel(Deflater.NO_COMPRESSION);
            int total = files.size();
            for (int i = 0; i < total; i++) {
                File f = files.get(i);
                ZipEntry entry = new ZipEntry(f.getName());
                entry.setMethod(ZipEntry.STORED);
                entry.setSize(f.length());
                entry.setCrc(calFileCRC32(f));
                alignStoredEntry(entry, f.getName(), counting.getCount());
                zos.putNextEntry(entry);
                try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(f), 65536)) {
                    byte[] data = new byte[65536];
                    int count;
                    while ((count = bis.read(data)) != -1) {
                        zos.write(data, 0, count);
                    }
                }
                zos.closeEntry();
                if (listener != null) {
                    listener.onProgress(total == 0 ? 100 : ((i + 1) * 100) / total, "Compressing dex files");
                }
            }
            zos.finish();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Compress to common zip file
     */
    public static void compress(List<File> files, String destFile, Map<String, CompressionMethod> rulesMap) {
        if (files == null) {
            return;
        }
        ZipFile zipFile = null;
        try {
            zipFile = new ZipFile(destFile);
            for (File f : files) {
                ZipParameters zipParameters = new ZipParameters();
                if(rulesMap != null) {
                    for (String key : rulesMap.keySet()) {
                        if (f.getName().matches(key)) {
                            zipParameters.setCompressionMethod(rulesMap.get(key));
                            break;
                        }
                    }
                }
                if (f.isDirectory()) {
                    zipFile.addFolder(f.getAbsoluteFile(), zipParameters);
                } else {
                    zipFile.addFile(f.getAbsoluteFile(), zipParameters);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zipFile);
        }
    }

    /**
     * unzip
     *
     * @param zipPath apk/aab path
     * @param dirPath unzip dir path
     */
    public static void unZip(String zipPath, String dirPath) {
        unZip(zipPath, dirPath, null);
    }

    public static void unZip(String zipPath, String dirPath, ProgressListener listener) {
        java.util.zip.ZipFile zipFile = null;
        try {
            File zip = new File(zipPath);
            File dir = new File(dirPath);
            if (dir.exists()) {
                FileUtils.deleteRecurse(dir);
            }
            final java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zip);
            zipFile = zf;
            List<ZipEntry> entriesToExtract = new ArrayList<>();
            List<File> targets = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry zipEntry = entries.nextElement();
                String name = zipEntry.getName();
                if (name.startsWith("META-INF/") && isSignatureMetaInfFile(name)) {
                    continue;
                }
                if (zipEntry.isDirectory()) {
                    continue;
                }
                File file = new File(dir, name);
                if (file.exists()) {
                    String fileName = file.getName();
                    int count = 1;
                    for (String v : resConflictFiles.values()) {
                        if (v.equalsIgnoreCase(fileName)) {
                            count++;
                        }
                    }
                    String rename;
                    do {
                        rename = count + fileName;
                        file = new File(file.getParentFile(), rename);
                        count++;
                    } while (file.exists());
                    resConflictFiles.put(rename, fileName);
                }
                if (!file.getParentFile().exists()) {
                    file.getParentFile().mkdirs();
                }
                if (zipEntry.getCompressedSize() == zipEntry.getSize()) {
                    doNotCompress.add(file.getAbsolutePath().replace(dir.getAbsolutePath() + File.separator, ""));
                }
                entriesToExtract.add(zipEntry);
                targets.add(file);
            }

            final int count = entriesToExtract.size();
            if (count == 0) {
                return;
            }
            final CountDownLatch latch = new CountDownLatch(count);
            final AtomicInteger done = new AtomicInteger();
            final int[] lastPercent = {-1};
            final Object progressLock = new Object();
            for (int i = 0; i < count; i++) {
                final ZipEntry entry = entriesToExtract.get(i);
                final File file = targets.get(i);
                ThreadPool.getInstance().execute(() -> {
                    try (InputStream is = zf.getInputStream(entry);
                         BufferedOutputStream fos = new BufferedOutputStream(new FileOutputStream(file), 65536)) {
                        byte[] buffer = new byte[65536];
                        int len;
                        while ((len = is.read(buffer)) != -1) {
                            fos.write(buffer, 0, len);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        int finished = done.incrementAndGet();
                        if (listener != null) {
                            synchronized (progressLock) {
                                int percent = (finished * 100) / count;
                                if (percent != lastPercent[0]) {
                                    lastPercent[0] = percent;
                                    listener.onProgress(percent, "Extracting APK");
                                }
                            }
                        }
                        latch.countDown();
                    }
                });
            }
            latch.await();
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zipFile);
        }
    }

    /**
     * zip apk/aab
     *
     * @param dirPath apk/aab unzip dir path
     * @param zipPath zip apk path
     */
    public static void zip(String dirPath, String zipPath, boolean smaller) {
        zip(dirPath, zipPath, smaller, null);
    }

    public static void zip(String dirPath, String zipPath, boolean smaller, ProgressListener listener) {
        if(smaller) {
            doNotCompress.removeAll(biggerFileList);
        }
        ZipOutputStream zos = null;
        try {
            File zip = new File(zipPath);
            if(zip.exists()) {
                zip.delete();
            }
            CountingOutputStream counting = new CountingOutputStream(new BufferedOutputStream(new FileOutputStream(zip), 65536));
            CheckedOutputStream cos = new CheckedOutputStream(counting, new CRC32());
            zos = new ZipOutputStream(cos);
            zos.setLevel(Deflater.BEST_SPEED);
            for (int i = 0; i < doNotCompress.size(); i++) {
                String check = doNotCompress.get(i);
                check = check.replaceAll("/", Matcher.quoteReplacement(File.separator));
                doNotCompress.set(i, check);
            }
            File dir = new File(dirPath);
            int totalFiles = countFiles(dir);
            ZipProgress progress = new ZipProgress(listener, totalFiles);
            compress(dir, zos, "", doNotCompress, resConflictFiles, progress, counting);
            zos.flush();
            if (listener != null) {
                listener.onProgress(100, "Building APK");
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            IoUtils.close(zos);
        }
    }

    private static int countFiles(File file) {
        if (file == null) return 0;
        if (!file.isDirectory()) return 1;
        int count = 0;
        File[] files = file.listFiles();
        if (files != null) {
            for (File child : files) {
                count += countFiles(child);
            }
        }
        return count;
    }

    private static final class CountingOutputStream extends FilterOutputStream {
        private long count;

        CountingOutputStream(java.io.OutputStream out) {
            super(out);
        }

        long getCount() {
            return count;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            count++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            count += len;
        }
    }

    private static final class ZipProgress {
        final ProgressListener listener;
        final int total;
        int done;
        int lastPercent = -1;

        ZipProgress(ProgressListener listener, int total) {
            this.listener = listener;
            this.total = total;
        }

        void tick() {
            if (listener == null || total <= 0) return;
            done++;
            int percent = (done * 100) / total;
            if (percent != lastPercent) {
                lastPercent = percent;
                listener.onProgress(percent, "Building APK");
            }
        }
    }

    private static void compress(File srcFile, ZipOutputStream zos, String basePath,
                                 List<String> doNotCompress, Map<String, String> resConflictFiles,
                                 ZipProgress progress, CountingOutputStream counting) throws Exception {
        if (srcFile.isDirectory()) {
            compressDir(srcFile, zos, basePath, doNotCompress, resConflictFiles, progress, counting);
        } else {
            compressFile(srcFile, zos, basePath, doNotCompress, resConflictFiles, progress, counting);
        }
    }

    private static void compressDir(File dir, ZipOutputStream zos, String basePath,
                                    List<String> doNotCompress, Map<String, String> resConflictFiles,
                                    ZipProgress progress, CountingOutputStream counting) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        if (files.length == 0) {
            String entryName = basePath + dir.getName() + "/";
            ZipEntry entry = new ZipEntry(entryName);
            zos.putNextEntry(entry);
            zos.closeEntry();
        }
        for (File file : files) {
            compress(file, zos, basePath + dir.getName() + "/", doNotCompress, resConflictFiles, progress, counting);
        }
    }

    private static void compressFile(File file, ZipOutputStream zos, String dir,
                                     List<String> doNotCompress, Map<String, String> resConflictFiles,
                                     ZipProgress progress, CountingOutputStream counting) throws Exception {
        String fileName = file.getName();
        if (resConflictFiles.containsKey(fileName)) {
            fileName = resConflictFiles.get(fileName);
        }
        String dirName = dir + fileName;
        // Keep META-INF/services for ServiceLoader (e.g. kotlinx.coroutines Main dispatcher),
        // but exclude old signature files to avoid resign conflicts.
        if (dirName.contains(META_INF_NAME) && isSignatureMetaInfFile(dirName)) {
            return;
        }
        String[] dirNameNew = dirName.split("/");

        StringBuilder buffer = new StringBuilder();

        if (dirNameNew.length > 1) {
            for (int i = 1; i < dirNameNew.length; i++) {
                buffer.append("/");
                buffer.append(dirNameNew[i]);

            }
        } else {
            buffer.append("/");
        }

        String entryName = buffer.substring(1);
        ZipEntry entry = new ZipEntry(entryName);
        String rawPath = file.getAbsolutePath();
        int index = rawPath.indexOf(dirNameNew[0]);
        boolean forceStore = "AndroidManifest.xml".equals(entryName) || "resources.arsc".equals(entryName);
        if (forceStore || (index != -1 && doNotCompress.contains(rawPath.substring(index + 1 + dirNameNew[0].length())))) {
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(file.length());
            entry.setCrc(calFileCRC32(file));
            alignStoredEntry(entry, entryName, counting.getCount());
        }
        zos.putNextEntry(entry);
        try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(file), 65536)) {
            int count;
            byte[] data = new byte[65536];
            while ((count = bis.read(data, 0, data.length)) != -1) {
                zos.write(data, 0, count);
            }
        }
        zos.closeEntry();
        if (progress != null) {
            progress.tick();
        }
    }

    /** Adds an alignment extra field so stored entry data starts at the required offset. */
    private static void alignStoredEntry(ZipEntry entry, String name, long offset) {
        int align = 4;
        if (name.equals("resources.arsc")) {
            align = 4;
        } else if (ApkZipAlignUtil.requiresMmapAlignment(name)) {
            align = 16384;
        }
        int nameLen = name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        long base = offset + 30L + nameLen;
        int rem = (int) (base % align);
        int extraLen = rem == 0 ? 0 : align - rem;
        if (extraLen > 0 && extraLen < 4) {
            extraLen += align;
        }
        if (extraLen > 0) {
            byte[] extra = new byte[extraLen];
            // 0xd935 is the alignment extra id used by zipalign tools.
            extra[0] = (byte) 0x35;
            extra[1] = (byte) 0xd9;
            int payload = extraLen - 4;
            extra[2] = (byte) (payload & 0xff);
            extra[3] = (byte) ((payload >>> 8) & 0xff);
            entry.setExtra(extra);
        }
    }

    private static long calFileCRC32(File file) throws IOException {
        try (FileInputStream fi = new FileInputStream(file);
             CheckedInputStream checksum = new CheckedInputStream(fi, new CRC32());
             BufferedInputStream in = new BufferedInputStream(checksum)) {
            while (in.read() != -1);
            return checksum.getChecksum().getValue();
        }
    }
}
