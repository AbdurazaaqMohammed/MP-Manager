package io.github.abdurazaaqmohammed.feature.ftp;

import java.io.File;
import java.io.FileOutputStream;
import java.security.KeyStore;
import java.security.cert.X509Certificate;

public class FtpsCertificateUtil {

    private static final String ALIAS = "mpmanager-ftps";
    private static final char[] DEFAULT_PASSWORD = "mpmanager-ftps".toCharArray();
    private static final String SUBJECT_DN =
            "CN=MP Manager FTP Server, O=MP Manager, L=Mobile, C=WW";
    private static final int KEY_SIZE_BITS = 2048;
    private static final long VALIDITY_SECONDS = 365L * 24 * 60 * 60;

    private static final CertificateGenPort CERT_GEN = new SunCertAndKeyGenPort();

    private FtpsCertificateUtil() {
    }

    /**
     * Generates a self-signed certificate and stores it in a JKS keystore file.
     * If the file already exists it is reused.
     *
     * @param keystoreFile the destination keystore file
     * @return the same keystore file
     */
    public static File ensureKeystore(File keystoreFile) throws Exception {
        if (keystoreFile.exists() && keystoreFile.length() > 0) {
            return keystoreFile;
        }
        File parent = keystoreFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        CertificateGenPort.GeneratedKey generated =
                CERT_GEN.generateSelfSigned(SUBJECT_DN, KEY_SIZE_BITS, VALIDITY_SECONDS);

        KeyStore keyStore = KeyStore.getInstance("JKS");
        keyStore.load(null, DEFAULT_PASSWORD);
        keyStore.setKeyEntry(ALIAS, generated.privateKey(), DEFAULT_PASSWORD,
                new X509Certificate[]{generated.certificate()});

        try (FileOutputStream fos = new FileOutputStream(keystoreFile)) {
            keyStore.store(fos, DEFAULT_PASSWORD);
        }
        return keystoreFile;
    }

    public static char[] getPassword() {
        return DEFAULT_PASSWORD;
    }

    public static String getPasswordString() {
        return new String(DEFAULT_PASSWORD);
    }
}