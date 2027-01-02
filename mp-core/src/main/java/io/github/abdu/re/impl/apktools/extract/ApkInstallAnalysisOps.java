package io.github.abdu.re.impl.apktools.extract;

import android.content.pm.PackageInfo;
import android.content.pm.Signature;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import io.github.abdu.re.api.InstalledSignerCerts;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.utils.CertUtil;

/** Static certificate parsing and formatting helpers for install analysis. */
final class ApkInstallAnalysisOps {

    private ApkInstallAnalysisOps() {
    }

    public static String subjectOf(X509Certificate cert) {
        if (cert == null) return null;
        try {
            String dn = CertUtil.formatPrincipal(cert.getSubjectX500Principal());
            if (dn != null && dn.length() > 120) dn = dn.substring(0, 120) + "…";
            return dn;
        } catch (Throwable t) {
            return null;
        }
    }

    public static X509Certificate installedSignerCert(PackageInfo info) {
        try {
            return toX509(InstalledSignerCerts.getInstalledSignatures(info));
        } catch (Throwable t) {
            return null;
        }
    }

    public static X509Certificate toX509(Signature[] signatures) {
        if (signatures == null || signatures.length == 0) return null;
        try (InputStream in = new ByteArrayInputStream(signatures[0].toByteArray())) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String certSha256(X509Certificate cert) {
        if (cert == null) return null;
        try {
            return CertUtil.getSha256(cert);
        } catch (Throwable t) {
            return null;
        }
    }
}