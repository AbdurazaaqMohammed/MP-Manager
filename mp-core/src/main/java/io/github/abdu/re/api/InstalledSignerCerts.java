package io.github.abdu.re.api;

import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.security.MessageDigest;

import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;

/** Extracts and hashes installed signer certificates. Compare them with an archive certificate hash. */
public final class InstalledSignerCerts {

    private InstalledSignerCerts() {
    }

    public static String installedSignerSha256(PackageInfo info) {
        try {
            Signature[] signatures = getInstalledSignatures(info);
            if (signatures == null || signatures.length == 0) return null;
            return CertUtil.formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(signatures[0].toByteArray()));
        } catch (Throwable t) {
            return null;
        }
    }

    public static Signature[] getInstalledSignatures(PackageInfo info) {
        if (info == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            SigningInfo si = info.signingInfo;
            if (si == null) return null;
            Signature[] signers = si.getApkContentsSigners();
            if (signers != null && signers.length > 0) return signers;
            return si.getSigningCertificateHistory();
        }
        return info.signatures;
    }

    public static boolean matchesAny(Signature[] signatures, String archiveCert) {
        if (signatures == null || signatures.length == 0) return false;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature sig : signatures) {
                if (sig == null) continue;
                String hex = CertUtil.formatHex(md.digest(sig.toByteArray()));
                md.reset();
                if (archiveCert.equalsIgnoreCase(hex)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
