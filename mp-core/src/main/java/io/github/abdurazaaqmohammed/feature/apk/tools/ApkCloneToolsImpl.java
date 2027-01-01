package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;
import android.content.pm.PackageInfo;

import com.reandroid.apk.ApkModule;

import io.github.abdurazaaqmohammed.domain.apk.ApkCoexistenceCloner;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoUtil;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCloneReport;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkCloneTools;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import mt.modder.hub.apkCloner.util.ApkCloner;

/** Coexistence manifest rewriting and full package cloning adapter. */
public final class ApkCloneToolsImpl implements ApkCloneTools {

    private final Context appContext;

    public ApkCloneToolsImpl() {
        this(null);
    }

    public ApkCloneToolsImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean isValidPackageName(String pkg) {
        return ApkCoexistenceCloner.isValidPackageName(pkg);
    }

    @Override
    public String rewriteAuthorities(String authorities, String oldPkg, String newPkg) {
        return ApkCoexistenceCloner.rewriteAuthorities(authorities, oldPkg, newPkg);
    }

    @Override
    public String suggestClonedPackageName(String packageName) {
        if (packageName == null || packageName.isEmpty()) return "";
        String suggested = ApkCloner.changeEndCharacter(packageName);
        return suggested != null ? suggested : packageName;
    }

    @Override
    public ApkCloneReport cloneManifestForCoexistence(File inputApk, String newPackageId,
                                                     File outputApk) throws IOException {
        if (inputApk == null || outputApk == null) throw new IOException("Input and output APK are required");
        File parent = outputApk.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create output directory: " + parent);
        }
        try (ApkModule module = ApkModule.loadApkFile(inputApk)) {
            module.setLoadDefaultFramework(false);
            ApkCoexistenceCloner.CloneReport r =
                    ApkCoexistenceCloner.cloneManifestForCoexistence(module, newPackageId);
            module.refreshTable();
            module.writeApk(outputApk);
            return toReport(r);
        }
    }

    @Override
    public List<String> validateClonedStructure(File inputApk, String oldPkg, String newPkg) throws IOException {
        if (inputApk == null) return List.of("Missing input APK");
        try (ApkModule module = ApkModule.loadApkFile(inputApk)) {
            module.setLoadDefaultFramework(false);
            List<String> warnings = ApkCoexistenceCloner.validateClonedStructure(module, oldPkg, newPkg);
            return warnings == null ? List.of() : List.copyOf(warnings);
        }
    }

    @Override
    public File cloneApk(File inputApk, String newPackageId) throws Exception {
        return cloneApk(inputApk, newPackageId, null);
    }

    @Override
    public File cloneApk(File inputApk, String newPackageId, io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress callback) throws Exception {
        if (inputApk == null || newPackageId == null) throw new IllegalArgumentException("Input and new package required");
        String oldPkg = "";
        if (appContext != null) {
            try {
                PackageInfo pi = ApkInfoUtil.getPackageInfo(appContext, inputApk);
                if (pi != null && pi.packageName != null) oldPkg = pi.packageName;
            } catch (Exception ignored) {
            }
        }
        ApkCloner cloner = new ApkCloner(appContext, new ApkCloner.ApkClonerCallBack() {
            @Override public void onProgress(int progress, int total) {
                if (callback != null) callback.update(progress, total);
            }
            @Override public void onMessage(String name) {
                if (callback != null) callback.onMessage(name);
            }
        });
        cloner.setPath(inputApk.getAbsolutePath(), oldPkg, newPackageId);
        cloner.processApk();
        return new File(cloner.getOutApk());
    }

    private static ApkCloneReport toReport(ApkCoexistenceCloner.CloneReport r) {
        return new ApkCloneReport(r.originalPackage(), r.clonedPackage(), r.updatedAuthorities(),
                r.updatedPermissions(), r.expandedComponents(), r.validStructure(),
                r.validationWarnings() == null ? List.of() : new ArrayList<>(r.validationWarnings()));
    }
}
