package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSecurityInspection;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkSignatureDetails;
import io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector;
import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.re.apk.JiaguUnpackEngine;
import io.github.abdurazaaqmohammed.re.apk.SignatureStripUtil;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/** Bridge to signature analysis, packer detection, and signature removal. */
public final class ApkSecurityInspectionBridge implements ApkSecurityInspection {

    public ApkSecurityInspectionBridge() {
    }

    public ApkSecurityInspectionBridge(android.content.Context context) {
    }

    @Override
    public ApkSignatureDetails analyzeSignature(File apk) {
        if (apk == null) {
            return new ApkSignatureDetails("Unknown", "", false, List.of(), "", "", "", false);
        }
        ApkSignatureInfo info;
        try {
            info = ApkSignatureInfo.analyze(apk);
        } catch (Exception e) {
            info = null;
        }
        if (info == null) {
            return new ApkSignatureDetails("Unknown", "", false, List.of(), "", "", "", false);
        }
        String sha256 = "";
        String sha1 = "";
        String md5 = "";
        try {
            X509Certificate cert = info.getPrimaryCertificate();
            if (cert != null) {
                sha256 = ApkSignatureInfo.sha256Of(cert);
                sha1 = ApkSignatureInfo.sha1Of(cert);
                md5 = ApkSignatureInfo.md5Of(cert);
            }
        } catch (Exception ignored) {
        }
        List<String> errors = info.getErrors() != null ? new ArrayList<>(info.getErrors()) : List.<String>of();
        return new ApkSignatureDetails(info.getStatusLabel(), info.getSchemes(), info.isVerified(),
                errors, sha256, sha1, md5, info.hasSigningMaterial());
    }

    @Override
    public boolean hasV1Signature(File apk) {
        return apk != null && ApkSignatureInfo.hasV1Signature(apk);
    }

    @Override
    public boolean hasSignatureMaterial(File apk) {
        return apk != null && ApkSignatureInfo.hasSignatureMaterial(apk);
    }

    @Override
    public List<Boolean> detectSigningBlockSchemes(File apk) {
        boolean[] flags = apk != null ? ApkSignatureInfo.detectSigningBlockSchemes(apk) : new boolean[0];
        List<Boolean> out = new ArrayList<>();
        if (flags != null) {
            for (boolean flag : flags) out.add(flag);
        }
        return out;
    }

    @Override
    public boolean hasSignature(File apk) {
        return apk != null && SignatureStripUtil.hasSignature(apk);
    }

    @Override
    public boolean stripSignatureInPlace(File apk) {
        if (apk == null) return false;
        try {
            return SignatureStripUtil.strip(apk);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isProtected(File file) {
        return file != null && ApkProtectionDetector.detect(file).isProtected;
    }

    @Override
    public String protectionSummary(File file) {
        return file != null ? ApkProtectionDetector.detect(file).getSummary() : null;
    }

    @Override
    public List<String> protections(File file) {
        if (file == null) return List.of();
        List<String> list = ApkProtectionDetector.detect(file).protections;
        return list == null ? List.of() : List.copyOf(list);
    }

    @Override
    public List<String> protectionsFromEntryPaths(List<String> entryPaths) {
        if (entryPaths == null || entryPaths.isEmpty()) return List.of();
        List<String> list = ApkProtectionDetector.detectFromEntryPaths(entryPaths).protections;
        return list == null ? List.of() : List.copyOf(list);
    }

    @Override
    public boolean isJiaguProtected(File apk) {
        return apk != null && JiaguUnpackEngine.isJiagu(apk);
    }
}
