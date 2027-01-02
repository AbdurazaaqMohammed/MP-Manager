package io.github.abdu.re.api;

// Extracted from SignWrapper: signing key file lookup and key password verification.

import mt.signature.generate.BouncyCastleKeystoreGenerator;
import mt.signature.generate.Pk8KeyLoader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Locale;

import io.github.abdu.util.io.FileUtils;

final class SignKeyOps {

    private static final String PK8_EXT = ".pk8";
    private static final String PEM_EXT = ".pem";
    private static final String X509_PEM_EXT = ".x509.pem";

    /**
     * Returns the variant of {@code password} that actually unlocks the key,
     * or {@code null} when none does. Paste artifacts (trailing spaces or
     * newlines from a clipboard copy) are the common cause of a correctly
     * typed password being judged invalid, so after the exact value fails we
     * retry with edge whitespace stripped. Exact matches win first, so a
     * password that truly starts or ends with a space still works.
     */
    public static String resolveVerifiedPassword(File keyFile, String password) {
        if (password == null) return null;
        if (verifyKeystorePassword(keyFile, password)) return password;
        String stripped = password.trim();
        if (!stripped.equals(password) && !stripped.isEmpty()
                && verifyKeystorePassword(keyFile, stripped)) {
            return stripped;
        }
        return null;
    }

    private static boolean verifyKeystorePassword(File keyFile, String password) {
        return verifySigningKeyPassword(keyFile, password);
    }

    public static boolean requiresPassword(File keyFile) {
        if (keyFile == null) return false;
        String lower = keyFile.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith("debug.keystore")) return false;
        if (!isPk8OrPemPath(keyFile.getPath())) return true;
        File pkSource = resolvePrivateKeyFile(keyFile);
        if (pkSource == null || !pkSource.isFile()) return false;
        try {
            return Pk8KeyLoader.isEncrypted(readKeyBytesCapped(pkSource));
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean verifySigningKeyPassword(File keyFile, String password) {
        if (keyFile == null || password == null) return false;
        if (isPk8OrPemPath(keyFile.getPath())) {
            File pkSource = resolvePrivateKeyFile(keyFile);
            if (pkSource == null || !pkSource.isFile()) return false;
            try {
                Pk8KeyLoader.loadPrivateKey(readKeyBytesCapped(pkSource), password.toCharArray());
                return true;
            } catch (Exception ignored) {
                return false;
            }
        }
        return BouncyCastleKeystoreGenerator.verifyKeystorePassword(keyFile, password);
    }

    public static boolean isPk8OrPemPath(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(PK8_EXT) || lower.endsWith(PEM_EXT);
    }

    private static File resolvePrivateKeyFile(File keyFile) {
        File pk8 = findPk8File(keyFile);
        if (pk8 != null) return pk8;
        File pem = findPemFile(keyFile);
        if (pem != null) {
            try {
                if (Pk8KeyLoader.hasPrivateKey(readKeyBytesCapped(pem))) {
                    return pem;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    static File findPk8File(File target) {
        if (target == null) return null;
        String name = target.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(PK8_EXT)) {
            return target.exists() ? target : null;
        }
        if (lower.endsWith(PEM_EXT)) {
            File pk8 = resolveSiblingIgnoreCase(target, baseName(name) + PK8_EXT);
            return pk8 != null && pk8.exists() ? pk8 : null;
        }
        return null;
    }

    static File findPemFile(File target) {
        if (target == null) return null;
        String name = target.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(PEM_EXT)) {
            return target.exists() ? target : null;
        }
        if (lower.endsWith(PK8_EXT)) {
            String base = baseName(name);
            File pem = resolveSiblingIgnoreCase(target, base + PEM_EXT);
            if (pem != null && pem.exists()) return pem;
            pem = resolveSiblingIgnoreCase(target, base + X509_PEM_EXT);
            return pem != null && pem.exists() ? pem : null;
        }
        return null;
    }

    private static String baseName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(X509_PEM_EXT)) {
            return fileName.substring(0, fileName.length() - X509_PEM_EXT.length());
        }
        if (lower.endsWith(PEM_EXT)) {
            return fileName.substring(0, fileName.length() - PEM_EXT.length());
        }
        if (lower.endsWith(PK8_EXT)) {
            return fileName.substring(0, fileName.length() - PK8_EXT.length());
        }
        return fileName;
    }

    private static File resolveSiblingIgnoreCase(File file, String name) {
        File exact = SignWrapper.resolveSibling(file, name);
        if (exact.exists()) return exact;
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) {
                return child;
            }
        }
        return null;
    }

    public static byte[] readKeyBytesCapped(File file) throws IOException {
        try (InputStream in = FileUtils.getInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > Pk8KeyLoader.MAX_KEY_FILE_BYTES) {
                    throw new IOException("Key file exceeds maximum supported size: " + file.getName());
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    static byte[] readAllBytes(File file) throws IOException {
        try (InputStream in = FileUtils.getInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    static PrivateKey readPrivateKey(File file, char[] password) throws Exception {
        return Pk8KeyLoader.loadPrivateKey(readAllBytes(file), password);
    }

    static X509Certificate readCertificate(File file) throws Exception {
        byte[] bytes = readAllBytes(file);
        byte[] der = Pk8KeyLoader.extractCertificateDer(bytes);
        if (der == null || der.length == 0) {
            throw new CertificateException("No CERTIFICATE found in " + file.getPath());
        }
        try (InputStream in = new ByteArrayInputStream(der)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }
}