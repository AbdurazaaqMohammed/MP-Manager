package io.github.abdurazaaqmohammed.feature.ftp;

import java.security.PrivateKey;
import java.security.cert.X509Certificate;

/**
 * Narrow seam for self-signed certificate generation. The implementation
 * isolates the internal Android cert-generation API away from FTPS logic.
 */
public interface CertificateGenPort {

    /**
     * Generates a self-signed RSA key and certificate pair.
     *
     * @param subjectDn the certificate subject DN, for example CN=...
     * @param keySizeBits the RSA key size in bits
     * @param validitySeconds the certificate validity period in seconds
     * @return the generated private key and self-signed certificate
     */
    GeneratedKey generateSelfSigned(String subjectDn, int keySizeBits, long validitySeconds)
            throws Exception;

    /** A generated private key with its self-signed certificate. */
    record GeneratedKey(PrivateKey privateKey, X509Certificate certificate) {
    }
}