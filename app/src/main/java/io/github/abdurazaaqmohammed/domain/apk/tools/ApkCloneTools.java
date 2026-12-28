package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Package-name validation, authority rewriting, and APK coexistence cloning. */
public interface ApkCloneTools {

    boolean isValidPackageName(String pkg);

    String rewriteAuthorities(String authorities, String oldPkg, String newPkg);

    String suggestClonedPackageName(String packageName);

    ApkCloneReport cloneManifestForCoexistence(File inputApk, String newPackageId, File outputApk) throws IOException;

    List<String> validateClonedStructure(File inputApk, String oldPkg, String newPkg) throws IOException;

    /** Clones a full APK package name without signing and returns the output APK. */
    File cloneApk(File inputApk, String newPackageId) throws Exception;

    /** Clones with progress, message and cancellation callbacks. */
    default File cloneApk(File inputApk, String newPackageId, io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws Exception {
        return cloneApk(inputApk, newPackageId);
    }
}
