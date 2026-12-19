package com.luoye.dpt.builder;

import com.luoye.dpt.config.ShellConfig;
import com.luoye.dpt.res.DptManifestEditor;
import com.luoye.dpt.util.FileUtils;
import com.luoye.dpt.util.KeyUtils;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.ZipUtils;

import java.io.File;
import java.io.IOException;

/**
 * APK processor entry point.
 *
 * @author luoyesiqiu
 */
public class Apk extends AndroidPackage {

    public static class Builder extends AndroidPackage.Builder {
        @Override
        public Apk build() {
            return new Apk(this);
        }
    }

    protected Apk(Builder builder) {
        super(builder);
    }

    @Override
    protected File getOutAssetsDir(String packageDir) {
        return FileUtils.getDir(packageDir, "assets");
    }

    @Override
    public String getLibDir(String packageDir) {
        return packageDir + File.separator + "lib";
    }

    @Override
    public String getDexDir(String packageDir) {
        return packageDir;
    }

    @Override
    protected String getManifestFilePath(String packageOutDir) {
        return packageOutDir + File.separator + "AndroidManifest.xml";
    }

    private File resourcesFile(String packageDir) {
        return new File(packageDir, "resources.arsc");
    }

    @Override
    public void writeProxyAppName(String manifestDir) {
        try {
            DptManifestEditor.writeApplicationName(new File(getManifestFilePath(manifestDir)),
                    resourcesFile(manifestDir), getContext(), getProxyApplicationName());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write proxy application name", e);
        }
    }

    @Override
    public void writeProxyComponentFactoryName(String manifestDir) {
        try {
            DptManifestEditor.writeAppComponentFactory(new File(getManifestFilePath(manifestDir)),
                    resourcesFile(manifestDir), getContext(), getProxyComponentFactory());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write proxy component factory", e);
        }
    }

    @Override
    public void setExtractNativeLibs(String manifestDir) {
        try {
            DptManifestEditor.setExtractNativeLibs(new File(getManifestFilePath(manifestDir)),
                    resourcesFile(manifestDir), getContext());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot set extractNativeLibs", e);
        }
    }

    @Override
    public void setDebuggable(String manifestDir, boolean debuggable) {
        try {
            DptManifestEditor.setDebuggable(new File(getManifestFilePath(manifestDir)),
                    resourcesFile(manifestDir), getContext(), debuggable);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot set debuggable", e);
        }
    }

    @Override
    public void saveApplicationName(String packageOutDir) {
        String androidManifestFile = getManifestFilePath(packageOutDir);
        ShellConfig shellConfig = ShellConfig.getInstance();
        String appName = DptManifestEditor.getApplicationName(new File(androidManifestFile),
                resourcesFile(packageOutDir));
        appName = resolveManifestClassName(appName);
        shellConfig.setApplicationName(appName);
    }

    @Override
    public void saveAppComponentFactory(String packageOutDir) {
        String androidManifestFile = getManifestFilePath(packageOutDir);
        ShellConfig shellConfig = ShellConfig.getInstance();
        String acfName = DptManifestEditor.getAppComponentFactory(new File(androidManifestFile),
                resourcesFile(packageOutDir));
        acfName = resolveManifestClassName(acfName);
        shellConfig.setAppComponentFactoryName(acfName);
    }

    private static void process(Apk apk) {
        byte[] encKey = KeyUtils.generateKey();

        File apkFile = new File(apk.getFilePath());
        String apkMainProcessPath = apk.getWorkspaceDir().getAbsolutePath();

        LogUtils.info("Workspace path: " + apkMainProcessPath);
        apk.reportProgress(3, "Extracting APK");
        ZipUtils.unZip(apk.getFilePath(), apkMainProcessPath,
                (percent, message) -> apk.reportProgress(3 + (percent * 9) / 100, message));
        apk.reportProgress(12, "Editing manifest");

        File manifestFile = new File(apkMainProcessPath + File.separator + "AndroidManifest.xml");
        File resourcesFile = new File(apkMainProcessPath + File.separator + "resources.arsc");

        /*======================================*
         * Process AndroidManifest.xml
         *======================================*/
        if (apk.isDebuggable()) {
            LogUtils.info("Make apk debuggable.");
        }
        String[] originals;
        try {
            originals = DptManifestEditor.editForShell(manifestFile, resourcesFile,
                    apk.getContext(), apk.isDebuggable(), apk.isAppComponentFactory());
        } catch (IOException e) {
            throw new IllegalStateException("Cannot edit AndroidManifest.xml", e);
        }
        apk.setPackageName(originals[0]);
        ShellConfig shellConfig = ShellConfig.getInstance();
        shellConfig.setApplicationName(apk.resolveManifestClassName(originals[1]));
        if (apk.isAppComponentFactory()) {
            shellConfig.setAppComponentFactoryName(apk.resolveManifestClassName(originals[2]));
        }
        apk.reportProgress(15, "Manifest ready");

        /*======================================*
         * Process .dex files
         *======================================*/
        String assetsPath = apk.getOutAssetsDir(apkMainProcessPath).getAbsolutePath();

        apk.addJunkCodeDex(apkMainProcessPath);
        apk.processDexFiles(apkMainProcessPath, assetsPath, encKey);
        apk.compressDexFiles(apkMainProcessPath);
        apk.deleteAllDexFiles(apkMainProcessPath);
        apk.combineDexZipWithShellDex(apkMainProcessPath);
        apk.addKeepDexes(apkMainProcessPath);
        FileUtils.deleteRecurse(apk.getKeepDexTempDir(apkMainProcessPath));
        apk.reportProgress(75, "Preparing libraries");

        /*======================================*
         * Process .so files
         *======================================*/
        apk.copyNativeLibs(apkMainProcessPath);

        apk.encryptSoFiles(apkMainProcessPath, encKey);

        /*======================================*
         * Build package
         *======================================*/
        apk.writeConfig(apkMainProcessPath, encKey);

        boolean buildSuccess = apk.buildPackage(apkFile.getAbsolutePath(), apkMainProcessPath, FileUtils.getUserDir());

        File apkMainProcessFile = new File(apkMainProcessPath);
        if (apkMainProcessFile.exists()) {
            FileUtils.deleteRecurse(apkMainProcessFile);
        }
        if (!buildSuccess) {
            throw new IllegalStateException("Signing the protected package failed. "
                    + "The unsigned package was kept for manual signing.");
        }
        LogUtils.info("All done.");
    }

    @Override
    public void protect() throws IOException {
        super.protect();
        process(this);
    }
}
