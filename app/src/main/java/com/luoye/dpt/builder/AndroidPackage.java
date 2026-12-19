package com.luoye.dpt.builder;

import android.content.Context;

import com.luoye.dpt.Dpt;
import com.luoye.dpt.config.Const;
import com.luoye.dpt.config.ProtectRules;
import com.luoye.dpt.config.ShellConfig;
import com.luoye.dpt.dex.JunkCodeGenerator;
import com.luoye.dpt.elf.ReadElf;
import com.luoye.dpt.model.Instruction;
import com.luoye.dpt.task.ThreadPool;
import com.luoye.dpt.util.CryptoUtils;
import com.luoye.dpt.util.DexUtils;
import com.luoye.dpt.util.DexVersionUtils;
import com.luoye.dpt.util.FileUtils;
import com.luoye.dpt.util.HexUtils;
import com.luoye.dpt.util.IoUtils;
import com.luoye.dpt.util.KeyUtils;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.MultiDexCodeUtils;
import com.luoye.dpt.util.ProgressListener;
import com.luoye.dpt.util.SoKeyUtils;
import com.luoye.dpt.util.StringUtils;
import com.luoye.dpt.util.ZipUtils;

import net.lingala.zip4j.model.enums.CompressionMethod;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Ported from luoyesiqiu/dpt-shell v2.23.0 (MIT) for on-device APK protection.
 *
 * <p>Adapted for Android: no desktop signing tools, no external jars beyond
 * the app's own libraries, and shell assets are read from a prepared directory
 * supplied by {@link #setShellBaseDir(String)}.</p>
 *
 * @author luoyesiqiu
 */
public abstract class AndroidPackage {

    /** Signs the processed unsigned APK with the app's signing key. */
    public interface ApkSigner {
        void sign(File unsignedApk, File signedApk) throws Exception;
    }

    public static abstract class Builder {
        public String filePath = null;
        public String outputPath = null;
        public String packageName = null;
        public boolean debuggable = false;
        public boolean sign = true;
        public boolean appComponentFactory = true;
        public boolean dumpCode = false;
        public List<String> excludedAbi;
        public String rulesFilePath;
        public boolean keepClasses = false;
        public boolean smaller = false;
        public int riskCheckFlags = 0;
        public Context context;
        public ApkSigner signer;
        public ProgressListener progressListener;

        public Builder filePath(String path) {
            this.filePath = path;
            return this;
        }

        public Builder outputPath(String outputPath) {
            this.outputPath = outputPath;
            return this;
        }

        public Builder excludedAbi(List<String> excludedAbi) {
            this.excludedAbi = excludedAbi;
            return this;
        }

        public Builder packageName(String packageName) {
            this.packageName = packageName;
            return this;
        }

        public Builder smaller(boolean smaller) {
            this.smaller = smaller;
            return this;
        }

        public Builder riskCheckFlags(int riskCheckFlags) {
            this.riskCheckFlags = riskCheckFlags;
            return this;
        }

        public Builder debuggable(boolean debuggable) {
            this.debuggable = debuggable;
            return this;
        }

        public Builder sign(boolean sign) {
            this.sign = sign;
            return this;
        }

        public Builder dumpCode(boolean dumpCode) {
            this.dumpCode = dumpCode;
            return this;
        }

        public Builder appComponentFactory(boolean appComponentFactory) {
            this.appComponentFactory = appComponentFactory;
            return this;
        }

        public Builder rulesFile(String rulesFilePath) {
            this.rulesFilePath = rulesFilePath;
            return this;
        }

        public Builder keepClasses(boolean keepClasses) {
            this.keepClasses = keepClasses;
            return this;
        }

        public Builder context(Context context) {
            this.context = context;
            return this;
        }

        public Builder signer(ApkSigner signer) {
            this.signer = signer;
            return this;
        }

        public Builder progressListener(ProgressListener progressListener) {
            this.progressListener = progressListener;
            return this;
        }

        public abstract AndroidPackage build();
    } // Builder

    private final Context context;
    private String filePath = null;
    private String packageName = null;
    private boolean debuggable = false;
    private boolean sign = true;
    private boolean appComponentFactory = true;
    private boolean dumpCode = false;
    private boolean smaller = false;
    private List<String> excludedAbi;
    private String outputPath = null;
    private String rulesFilePath = null;
    private boolean keepClasses = false;
    private int riskCheckFlags = 0;
    private final ApkSigner signer;
    private final ProgressListener progressListener;

    public AndroidPackage(Builder builder) {
        this.context = builder.context;
        setFilePath(builder.filePath);
        setDebuggable(builder.debuggable);
        setAppComponentFactory(builder.appComponentFactory);
        setSign(builder.sign);
        setPackageName(builder.packageName);
        setDumpCode(builder.dumpCode);
        setExcludedAbi(builder.excludedAbi);
        setOutputPath(builder.outputPath);
        setRulesFilePath(builder.rulesFilePath);
        setKeepClasses(builder.keepClasses);
        setSmaller(builder.smaller);
        setRiskCheckFlags(builder.riskCheckFlags);
        this.signer = builder.signer;
        this.progressListener = builder.progressListener;
    }

    public Context getContext() {
        return context;
    }

    public void reportProgress(int percent, String message) {
        if (progressListener == null) {
            return;
        }
        try {
            progressListener.onProgress(Math.max(0, Math.min(100, percent)), message);
        } catch (Exception ignored) {
        }
    }

    public static void setShellBaseDir(String dir) {
        FileUtils.setBaseDir(dir);
    }

    public int getRiskCheckFlags() {
        return riskCheckFlags;
    }

    public void setRiskCheckFlags(int riskCheckFlags) {
        this.riskCheckFlags = riskCheckFlags;
    }

    public boolean isSmaller() {
        return smaller;
    }

    public void setSmaller(boolean smaller) {
        this.smaller = smaller;
    }

    private void setKeepClasses(boolean keepClasses) {
        this.keepClasses = keepClasses;
    }

    public boolean isKeepClasses() {
        return keepClasses;
    }

    private void setRulesFilePath(String rulesFilePath) {
        this.rulesFilePath = rulesFilePath;
    }

    public String getRulesFilePath() {
        return rulesFilePath;
    }

    public String getOutputPath() {
        return outputPath;
    }

    public void setOutputPath(String outputPath) {
        this.outputPath = outputPath;
    }

    public void setExcludedAbi(List<String> excludedAbi) {
        this.excludedAbi = excludedAbi;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public boolean isDebuggable() {
        return debuggable;
    }

    public void setDebuggable(boolean debuggable) {
        this.debuggable = debuggable;
    }

    public boolean isSign() {
        return sign;
    }

    public void setSign(boolean sign) {
        this.sign = sign;
    }

    public boolean isAppComponentFactory() {
        return appComponentFactory;
    }

    public void setAppComponentFactory(boolean appComponentFactory) {
        this.appComponentFactory = appComponentFactory;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    /**
     * Resolve a class name from AndroidManifest.xml to its fully qualified
     * form. Android allows relative names there: a leading dot means the
     * manifest package is prepended (".MyApplication" in package
     * "com.example" is "com.example.MyApplication"), and a name without any
     * dot is also taken as relative to the manifest package.
     */
    protected String resolveManifestClassName(String className) {
        if (className == null || className.isEmpty()) {
            return "";
        }
        String pkg = getPackageName();
        if (pkg == null || pkg.isEmpty()) {
            return className;
        }
        if (className.startsWith(".")) {
            return pkg + className;
        }
        if (!className.contains(".")) {
            return pkg + "." + className;
        }
        return className;
    }

    public void setDumpCode(boolean dumpCode) {
        this.dumpCode = dumpCode;
    }

    public boolean isDumpCode() {
        return dumpCode;
    }

    /**
     * Combine the compressed dex file with the shell dex to create a new dex file.
     */
    protected void combineDexZipWithShellDex(String packageMainProcessPath) {
        reportProgress(71, "Building shell dex");
        try {
            File shellDexFile = new File(getProxyDexPath());
            File renameDexFile = new File(getRenameDexPath());

            ShellConfig shellConfig = ShellConfig.getInstance();

            boolean needRename = !isBlank(shellConfig.getShellPackageName())
                    && !Const.DEFAULT_SHELL_PACKAGE_NAME.equals(shellConfig.getShellPackageName());

            if (needRename) {
                DexUtils.renamePackageName(shellDexFile, renameDexFile, shellConfig.getSlashShellPackageName());
            }

            File originalDexZipFile = new File(getOutAssetsDir(packageMainProcessPath).getAbsolutePath()
                    + File.separator + Const.KEY_DEXES_STORE_NAME);
            byte[] zipData = IoUtils.readFile(originalDexZipFile.getAbsolutePath());
            byte[] unShellDexArray = IoUtils.readFile(!needRename ? shellDexFile.getAbsolutePath() : renameDexFile.getAbsolutePath());
            int zipDataLen = zipData.length;
            int unShellDexLen = unShellDexArray.length;
            LogUtils.info("Dexes zip file size: %s", zipDataLen);
            LogUtils.info("Proxy dex file size: %s", unShellDexLen);
            int totalLen = zipDataLen + unShellDexLen + 4;
            byte[] newDexBytes = new byte[totalLen];

            System.arraycopy(unShellDexArray, 0, newDexBytes, 0, unShellDexLen);
            System.arraycopy(zipData, 0, newDexBytes, unShellDexLen, zipDataLen);
            System.arraycopy(FileUtils.intToByte(zipDataLen), 0, newDexBytes, totalLen - 4, 4);

            FileUtils.fixFileSizeHeader(newDexBytes);
            FileUtils.fixSHA1Header(newDexBytes);
            FileUtils.fixCheckSumHeader(newDexBytes);

            String targetDexFile = getDexDir(packageMainProcessPath) + File.separator + "classes.dex";
            File file = new File(targetDexFile);
            if (!file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.createNewFile();
            }

            try (FileOutputStream localFileOutputStream = new FileOutputStream(targetDexFile)) {
                localFileOutputStream.write(newDexBytes);
                localFileOutputStream.flush();
            }
            LogUtils.info("New Dex file generated: " + targetDexFile);
            FileUtils.deleteRecurse(originalDexZipFile);
            FileUtils.deleteRecurse(renameDexFile);
        } catch (Exception e) {
            e.printStackTrace();
        }
        reportProgress(75, "Shell dex ready");
    }

    private String getSignedPackageName(String packageFileName) {
        return FileUtils.getNewFileName(packageFileName, "signed");
    }

    /**
     * Same HMAC-SHA256 key as native read_shell_config aes_key.
     */
    private byte[] deriveConfigAesKey(byte[] randomKey) {
        String packageName = getPackageName();
        if (packageName == null || packageName.isEmpty()) {
            throw new IllegalStateException("package name is empty, cannot derive config aes key");
        }
        String buildKey = Dpt.getBuildKey();
        if (buildKey == null || buildKey.isEmpty()) {
            throw new IllegalStateException("dpt build key is missing, cannot derive config aes key");
        }
        String keyMaterial = packageName + "_" + buildKey;
        return CryptoUtils.hmacSha256(randomKey, keyMaterial);
    }

    public void writeConfig(String packageDir, byte[] key) {
        File configFile = new File(getOutAssetsDir(packageDir).getAbsolutePath()
                + File.separator + Const.KEY_SHELL_CONFIG_STORE_NAME);
        ShellConfig shellConfig = ShellConfig.getInstance();
        shellConfig.setAppPackageName(getPackageName());
        String json = shellConfig.toJson();
        LogUtils.info("Write config: " + json);
        byte[] aesKey = deriveConfigAesKey(key);
        byte[] iv = KeyUtils.generateIV(key);
        byte[] secData = CryptoUtils.aesEncrypt(aesKey, iv, json.getBytes(StandardCharsets.UTF_8));
        if (secData == null) {
            throw new IllegalStateException("encrypt shell config failed");
        }
        IoUtils.writeFile(configFile.getAbsolutePath(), secData);
    }

    /**
     * Write proxy ApplicationName
     */
    public abstract void writeProxyAppName(String manifestDir);

    public abstract void writeProxyComponentFactoryName(String manifestDir);

    public abstract void setExtractNativeLibs(String manifestDir);

    public abstract void setDebuggable(String manifestDir, boolean debuggable);

    public File getWorkspaceDir() {
        return FileUtils.getDir(Const.ROOT_OF_OUT_DIR, "dptOut-" + Const.RANDOM_DIR_NAME);
    }

    /**
     * Get last process（zipalign，sign）dir
     */
    public File getLastProcessDir() {
        return FileUtils.getDir(Const.ROOT_OF_OUT_DIR, "dptLastProcess-" + Const.RANDOM_DIR_NAME);
    }

    protected abstract File getOutAssetsDir(String packageDir);

    public abstract String getLibDir(String packageDir);

    public abstract String getDexDir(String packageDir);

    public File getKeepDexTempDir(String packageDir) {
        return FileUtils.getDir(getDexDir(packageDir), "keep-dex-dir");
    }

    public String getProxyApplicationName() {
        return String.format(Locale.US, "%s.%s", ShellConfig.getInstance().getShellPackageName(), "ProxyApplication");
    }

    public String getProxyComponentFactory() {
        return String.format(Locale.US, "%s.%s", ShellConfig.getInstance().getShellPackageName(), "ProxyComponentFactory");
    }

    protected String getProxyDexPath() {
        return FileUtils.getExecutablePath() + File.separator + "shell-files" + File.separator + "dex" + File.separator + "classes.dex";
    }

    protected String getRenameDexPath() {
        return FileUtils.getExecutablePath() + File.separator + "shell-files" + File.separator + "dex" + File.separator + "rename_classes.dex";
    }

    protected String getJunkCodeDexPath() {
        return FileUtils.getExecutablePath() + File.separator + "shell-files" + File.separator + "dex" + File.separator + "junkcode.dex";
    }

    protected void addJunkCodeDex(String packageDir) {
        // Keep the junk dex separate. Merging it rewrites the whole classes.dex
        // and is slow on device; the shell loads every dex in the archive.
        addDex(getJunkCodeDexPath(), getDexDir(packageDir));
    }

    protected void addKeepDexes(String packageDir) {
        File keepDexTempDir = getKeepDexTempDir(packageDir);
        File[] files = keepDexTempDir.listFiles();

        if (files != null) {
            for (File file : files) {
                if (file.getName().endsWith(".dex")) {
                    addDex(file.getAbsolutePath(), getDexDir(packageDir));
                }
            }
        }
    }

    public void compressDexFiles(String packageDir) {
        reportProgress(62, "Compressing dex files");
        String alignedFilePath = getOutAssetsDir(packageDir).getAbsolutePath()
                + File.separator + Const.KEY_DEXES_STORE_NAME;
        ZipUtils.storeFiles(getDexFiles(getDexDir(packageDir)), alignedFilePath,
                (percent, message) -> reportProgress(62 + (percent * 8) / 100, message));
        LogUtils.info("dex store created: %s", alignedFilePath);
        reportProgress(70, "Dex files compressed");
    }

    public void copyNativeLibs(String packageDir) {
        reportProgress(76, "Copying shell libraries");
        File sourceDirRoot = new File(FileUtils.getExecutablePath(), "shell-files" + File.separator + "libs");
        File destDirRoot = new File(getOutAssetsDir(packageDir).getAbsolutePath(), Const.KEY_LIBS_DIR_NAME);

        if (!destDirRoot.exists()) {
            destDirRoot.mkdirs();
        }

        File[] abiDirs = sourceDirRoot.listFiles();
        if (abiDirs == null) {
            return;
        }

        for (File abiDir : abiDirs) {
            if (!abiDir.isDirectory()) {
                continue;
            }

            String abiName = abiDir.getName();

            if (excludedAbi != null && excludedAbi.contains(abiName)) {
                LogUtils.info("Skipping excluded ABI: " + abiName);
                continue;
            }

            File destAbiDir = new File(destDirRoot, abiName);
            if (!destAbiDir.exists()) {
                destAbiDir.mkdirs();
            }

            File[] libFiles = abiDir.listFiles();
            if (libFiles == null) {
                continue;
            }

            for (File libFile : libFiles) {
                if (libFile.isFile() && libFile.getName().endsWith(".so")) {
                    File destFile = new File(destAbiDir, libFile.getName());
                    try {
                        copyFile(libFile, destFile);
                    } catch (IOException e) {
                        LogUtils.error("Failed to copy library: %s", e.getMessage());
                    }
                }
            }
        }
        reportProgress(80, "Shell libraries copied");
    }

    public void encryptSoFiles(String packageOutDir, byte[] rc4Key) {
        reportProgress(80, "Encrypting shell libraries");
        File obfDir = new File(getOutAssetsDir(packageOutDir).getAbsolutePath() + File.separator, Const.KEY_LIBS_DIR_NAME);
        File[] soAbiDirs = obfDir.listFiles();
        if (soAbiDirs == null) {
            return;
        }
        int total = 0;
        for (File soAbiDir : soAbiDirs) {
            File[] soFiles = soAbiDir.listFiles();
            if (soFiles != null) {
                for (File soFile : soFiles) {
                    if (soFile.getAbsolutePath().endsWith(".so")) {
                        total++;
                    }
                }
            }
        }
        int done = 0;
        for (File soAbiDir : soAbiDirs) {
            File[] soFiles = soAbiDir.listFiles();
            if (soFiles == null) {
                continue;
            }

            for (File soFile : soFiles) {
                if (!soFile.getAbsolutePath().endsWith(".so")) {
                    continue;
                }
                encryptSoFile(soFile, rc4Key);
                SoKeyUtils.writeKey(soFile, rc4Key);
                done++;
                if (total > 0) {
                    reportProgress(80 + (done * 8) / total, "Encrypting shell libraries");
                }
            }
        }
        reportProgress(88, "Shell libraries encrypted");
    }

    private void encryptSoFile(File soFile, byte[] rc4Key) {
        try (ReadElf readElf = new ReadElf(soFile)) {
            List<ReadElf.SectionHeader> sectionHeaders = readElf.getSectionHeaders();
            for (ReadElf.SectionHeader sectionHeader : sectionHeaders) {
                if (".bitcode".equals(sectionHeader.getName())) {
                    LogUtils.info("start encrypt %s section: %s, offset: %s, size: %s",
                            soFile.getAbsolutePath(),
                            sectionHeader.getName(),
                            HexUtils.toHexString(sectionHeader.getOffset()),
                            sectionHeader.getSize()
                    );

                    byte[] bitcode = IoUtils.readFile(soFile.getAbsolutePath(),
                            sectionHeader.getOffset(),
                            (int) sectionHeader.getSize()
                    );

                    byte[] enc = CryptoUtils.rc4Crypt(rc4Key, bitcode);
                    IoUtils.writeFile(soFile.getAbsolutePath(), enc, sectionHeader.getOffset());
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void deleteAllDexFiles(String packageDir) {
        reportProgress(70, "Removing original dex files");
        List<File> dexFiles = getDexFiles(getDexDir(packageDir));
        for (File dexFile : dexFiles) {
            //noinspection ResultOfMethodCallIgnored
            dexFile.delete();
        }
    }

    private void addDex(String dexFilePath, String dexFilesSavePath) {
        File dexFile = new File(dexFilePath);
        List<File> dexFiles = getDexFiles(dexFilesSavePath);
        int newDexNameNumber = dexFiles.size() + 1;
        String newDexPath = dexFilesSavePath + File.separator + "classes.dex";
        if (newDexNameNumber > 1) {
            newDexPath = dexFilesSavePath + File.separator + String.format(Locale.US, "classes%d.dex", newDexNameNumber);
        }
        byte[] dexData = IoUtils.readFile(dexFile.getAbsolutePath());
        IoUtils.writeFile(newDexPath, dexData);
    }

    protected abstract String getManifestFilePath(String packageOutDir);

    public abstract void saveApplicationName(String packageOutDir);

    public abstract void saveAppComponentFactory(String packageOutDir);

    public boolean isAndroidPackageFile(File f) {
        return f.getAbsolutePath().endsWith(".apk");
    }

    public void processDexFiles(String packageDir, String dexCodeSavePath, byte[] soKey) {
        reportProgress(16, "Processing dex files");
        List<File> dexFiles = getDexFiles(getDexDir(packageDir));
        Map<Integer, List<Instruction>> instructionMap = new java.util.concurrent.ConcurrentHashMap<>();
        String appNameNew = Const.KEY_CODE_ITEM_STORE_NAME;
        String dataOutputPath = dexCodeSavePath + File.separator + appNameNew;

        final int dexCount = Math.max(1, dexFiles.size());
        final int[] progressByDex = new int[dexFiles.size()];
        final Object progressLock = new Object();

        CountDownLatch countDownLatch = new CountDownLatch(dexFiles.size());
        AtomicInteger totalClassesCount = new AtomicInteger(0);
        AtomicInteger keepClassesCount = new AtomicInteger(0);

        ShellConfig shellConfig = ShellConfig.getInstance();
        shellConfig.setInsnsCryptKey(deriveConfigAesKey(soKey));
        for (int dexIndex = 0; dexIndex < dexFiles.size(); dexIndex++) {
            final File dexFile = dexFiles.get(dexIndex);
            final int progressIndex = dexIndex;
            ThreadPool.getInstance().execute(() -> {
                final int dexNo = DexUtils.getDexNumber(dexFile.getName());
                if (dexNo < 0) {
                    countDownLatch.countDown();
                    return;
                }

                // Clinit injection only triggers optional runtime signature verification.
                // Signature verification stays disabled here, so skip the slow dex rewrite.
                if (isKeepClasses()) {
                    File keepDex = new File(getKeepDexTempDir(packageDir).getAbsolutePath() + File.separator + dexFile.getName());
                    File splitDex = new File(dexFile.getAbsolutePath() + "_split.dex");

                    try {
                        int[] classesCount = DexUtils.splitDex(dexFile, keepDex, splitDex);

                        keepClassesCount.set(keepClassesCount.get() + classesCount[0]);
                        totalClassesCount.set(totalClassesCount.get() + classesCount[1]);

                        //noinspection ResultOfMethodCallIgnored
                        dexFile.delete();

                        //noinspection ResultOfMethodCallIgnored
                        splitDex.renameTo(dexFile);
                    } catch (Exception e) {
                        LogUtils.warn("WARNING: split %s fail", dexFile.getName());
                        //noinspection ResultOfMethodCallIgnored
                        keepDex.delete();
                        //noinspection ResultOfMethodCallIgnored
                        splitDex.delete();
                    }
                }

                String extractedDexName = dexFile.getName().endsWith(".dex")
                        ? dexFile.getName().replaceAll("\\.dex$", "_extracted.dat") : "_extracted.dat";
                File extractedDexFile = new File(dexFile.getParent(), extractedDexName);

                List<Instruction> ret = DexUtils.extractAllMethods(dexFile, extractedDexFile,
                        getPackageName(), isDumpCode(), percent -> {
                            synchronized (progressLock) {
                                progressByDex[progressIndex] = percent;
                                int sum = 0;
                                for (int p : progressByDex) {
                                    sum += p;
                                }
                                int overall = 16 + (sum * 46) / (dexCount * 100);
                                reportProgress(overall, "Processing dex files");
                            }
                        });
                instructionMap.put(dexNo, ret);

                try {
                    //noinspection ResultOfMethodCallIgnored
                    dexFile.delete();
                    if (!extractedDexFile.renameTo(dexFile)) {
                        IoUtils.copyFile(extractedDexFile.getAbsolutePath(), dexFile.getAbsolutePath());
                        //noinspection ResultOfMethodCallIgnored
                        extractedDexFile.delete();
                    }
                } catch (Exception e) {
                    LogUtils.warn("WARNING: replace dex %s fail: %s", dexFile.getName(), e.getMessage());
                }

                if ("classes.dex".equals(dexFile.getName())) {
                    String dexSignature = DexUtils.getDexSignature(dexFile);
                    ShellConfig.getInstance().setDexSign(dexSignature);
                }
                countDownLatch.countDown();
            });

        }

        try {
            countDownLatch.await();
        } catch (Exception ignored) {
        }

        if (isKeepClasses()) {
            LogUtils.info("Keep classes: %d, total classes: %d", keepClassesCount.get(), totalClassesCount.get());
        }
        reportProgress(62, "Dex files processed");
        MultiDexCodeUtils.writeMultiDexCode(dataOutputPath, instructionMap);
    }

    /**
     * Get all dex files
     */
    public List<File> getDexFiles(String dir) {
        List<File> dexFiles = new ArrayList<>();
        File dirFile = new File(dir);
        File[] files = dirFile.listFiles();
        if (files != null) {
            Arrays.stream(files).filter(it -> it.getName().endsWith(".dex")).forEach(dexFiles::add);
        }
        return dexFiles;
    }

    protected boolean buildPackage(String originPackagePath, String unpackFilePath, String savePath) {
        String outputPath = getOutputPath();
        File outputPathFile;
        String outputDir;
        String resultFileName = null;

        if (outputPath != null) {
            outputPathFile = new File(outputPath);
            if (isAndroidPackageFile(outputPathFile)) {
                if (!outputPath.contains(File.separator)) {
                    outputPathFile = new File("." + File.separator + outputPath);
                }
                outputDir = outputPathFile.getParent();
                resultFileName = outputPathFile.getName();
            } else {
                outputDir = outputPath;
            }
        } else {
            outputDir = savePath;
        }

        File outputDirFile = new File(outputDir);
        if (!outputDirFile.exists()) {
            outputDirFile.mkdirs();
        }

        String originPackageName = new File(originPackagePath).getName();

        String unzipalignPackagePath = outputDir
                + File.separator
                + (resultFileName != null ? "temp_" + resultFileName
                : FileUtils.getNewFileName(originPackageName, "unzipalign"));

        if (isSmaller()) {
            LogUtils.info("Used smaller option");
        }
        reportProgress(89, "Building APK");
        ZipUtils.zip(unpackFilePath, unzipalignPackagePath, isSmaller(),
                (percent, message) -> reportProgress(89 + (percent * 6) / 100, "Building APK"));

        reportProgress(95, "Aligning APK");
        try {
            ApkZipAlignUtil.ensureInstallable(new File(unzipalignPackagePath));
        } catch (Exception e) {
            LogUtils.warn("WARNING: zip align failed: %s", e.getMessage());
        }

        String willSignPackagePath = unzipalignPackagePath;
        String signedPackagePath = outputDir
                + File.separator
                + (resultFileName != null ? resultFileName : getSignedPackageName(originPackageName));

        File willSignPackageFile = new File(willSignPackagePath);
        File signedPackageFile = new File(signedPackagePath);

        if (isSign()) {
            if (signer == null) {
                throw new IllegalStateException("No signer configured for protected package");
            }
            reportProgress(96, "Signing APK");
            try {
                signer.sign(willSignPackageFile, signedPackageFile);
            } catch (Exception e) {
                if (signedPackageFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    signedPackageFile.delete();
                }
                throw new IllegalStateException("Signing the protected package failed. "
                        + "The unsigned package was kept for manual signing.", e);
            }
            if (!signedPackageFile.isFile() || signedPackageFile.length() == 0) {
                if (signedPackageFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    signedPackageFile.delete();
                }
                throw new IllegalStateException("Signing the protected package failed. "
                        + "The unsigned package was kept for manual signing.");
            }
            //noinspection ResultOfMethodCallIgnored
            willSignPackageFile.delete();
        } else {
            if (signedPackageFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                signedPackageFile.delete();
            }
            if (!willSignPackageFile.renameTo(signedPackageFile)) {
                try {
                    copyFile(willSignPackageFile, signedPackageFile);
                    //noinspection ResultOfMethodCallIgnored
                    willSignPackageFile.delete();
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot move protected package", e);
                }
            }
        }

        reportProgress(100, "Protected APK ready");
        LogUtils.info("protected package output path: %s", signedPackagePath);
        return true;
    }

    private void processRuleFile() {
        try {
            if (!isBlank(getRulesFilePath())) {
                File file = new File(getRulesFilePath());
                LogUtils.debug("Exclude rules file: %s", file);
                List<String> strings = new ArrayList<>();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        strings.add(line);
                    }
                }
                ProtectRules protectRules = ProtectRules.getInstance();
                if (!strings.isEmpty()) {
                    protectRules.setExcludeRules(strings.toArray(new String[0]));
                }
            }
        } catch (IOException e) {
            LogUtils.info("Exclude rules file is unavailable: %s", e.getMessage());
        }
    }

    /**
     * Resolve auto shell package name to "{applicationPackage}.shell" after package name is known.
     */
    public void resolveDefaultShellPackageName() {
        ShellConfig shellConfig = ShellConfig.getInstance();
        if (!Const.SHELL_PACKAGE_NAME_AUTO.equals(shellConfig.getShellPackageName())) {
            return;
        }

        String packageName = getPackageName();
        if (isBlank(packageName)) {
            String fallback = StringUtils.generateIdentifier(10);
            shellConfig.setShellPackageName(fallback);
            LogUtils.warn("Package name is empty, fallback to random shell package name: %s", fallback);
            return;
        }

        String shellPackageName = packageName + ".shell";
        shellConfig.setShellPackageName(shellPackageName);
        LogUtils.info("Shell package name: %s", shellPackageName);
    }

    public void protect() throws IOException {
        String path = "shell-files";
        File shellFiles = new File(FileUtils.getExecutablePath() + File.separator + path);
        if (!shellFiles.exists()) {
            String msg = "Cannot find directory: shell-files!" + shellFiles;
            LogUtils.error(msg);
            throw new FileNotFoundException(msg);
        }

        File willProtectFile = new File(getFilePath());
        if (!willProtectFile.exists()) {
            String msg = String.format(Locale.US, "File not exists: %s", getFilePath());
            throw new FileNotFoundException(msg);
        }

        reportProgress(0, "Preparing shell");
        processRuleFile();
        ShellConfig.getInstance().init(Const.SHELL_PACKAGE_NAME_AUTO);
        ShellConfig.getInstance().setRiskCheckFlags(getRiskCheckFlags());

        JunkCodeGenerator.generateJunkCodeDex(new File(getJunkCodeDexPath()));
        reportProgress(3, "Preparing shell");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static void copyFile(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }
}
