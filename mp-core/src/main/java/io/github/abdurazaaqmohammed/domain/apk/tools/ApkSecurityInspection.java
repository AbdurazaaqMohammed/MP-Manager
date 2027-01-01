package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.util.List;

/** APK signature verification, packer/protection detection, and signature stripping. */
public interface ApkSecurityInspection {

    ApkSignatureDetails analyzeSignature(File apk);

    boolean hasV1Signature(File apk);

    boolean hasSignatureMaterial(File apk);

    List<Boolean> detectSigningBlockSchemes(File apk);

    boolean hasSignature(File apk);

    boolean stripSignatureInPlace(File apk);

    boolean isProtected(File file);

    String protectionSummary(File file);

    List<String> protections(File file);

    List<String> protectionsFromEntryPaths(List<String> entryPaths);

    boolean isJiaguProtected(File apk);
}
