package io.github.abdu.re.impl.apktools.optimize;

import java.io.File;
import java.util.List;

import io.github.abdu.domain.apk.optimize.ApkOptProtectionInfo;
import io.github.abdu.domain.apk.optimize.ApkOptProtectionInspectPort;
import io.github.abdu.re.apk.ApkProtectionDetector;

/** Bridges APK packer/protection inspection to the RE protection detector. */
public final class ApkOptProtectionInspectBridge implements ApkOptProtectionInspectPort {
    public ApkOptProtectionInspectBridge() {
    }

    @Override
    public ApkOptProtectionInfo inspect(File apk) {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detect(apk);
        return new ApkOptProtectionInfo(result.isProtected, result.protections, result.getSummary());
    }

    @Override
    public ApkOptProtectionInfo inspectAll(List<File> apks) {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detect(apks);
        return new ApkOptProtectionInfo(result.isProtected, result.protections, result.getSummary());
    }
}
