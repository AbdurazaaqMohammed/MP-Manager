package io.github.abdurazaaqmohammed.feature.ftp;

import android.sun.security.provider.JavaKeyStoreProvider;
import android.sun.security.x509.CertAndKeyGen;
import android.sun.security.x509.X500Name;

import java.security.Security;
import java.util.Date;

/** CertificateGenPort backed by the internal Android CertAndKeyGen API. */
final class SunCertAndKeyGenPort implements CertificateGenPort {

    @Override
    public GeneratedKey generateSelfSigned(String subjectDn, int keySizeBits, long validitySeconds)
            throws Exception {
        Security.addProvider(new JavaKeyStoreProvider());
        CertAndKeyGen keyGen = new CertAndKeyGen("RSA", "SHA256withRSA");
        keyGen.generate(keySizeBits);
        X500Name subject = new X500Name(subjectDn);
        return new GeneratedKey(keyGen.getPrivateKey(),
                keyGen.getSelfCertificate(subject, new Date(), validitySeconds));
    }
}